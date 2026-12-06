package com.good4.quiz.presentation.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.good4.analytics.AnalyticsTracker
import com.good4.analytics.Interaction
import com.good4.analytics.NoOpAnalyticsTracker
import com.good4.auth.data.repository.AuthRepository
import com.good4.core.domain.Result
import com.good4.core.presentation.UiText
import com.good4.quiz.data.NativeQuizGateway
import com.good4.quiz.data.QuizGateway
import com.good4.quiz.data.QuizRepository
import com.good4.quiz.data.local.ActiveQuizStore
import com.good4.quiz.data.mapQuizErrorToUiText
import com.good4.quiz.domain.QuizPlayer
import com.good4.quiz.domain.QuizSession
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

enum class PlayerScreenPhase {
    ENTER_NICKNAME,
    LOBBY,
    GET_READY,
    QUESTION,
    SUBMITTED,
    REVEAL,
    FINISHED,
    CANCELLED,
    KICKED
}

data class QuizPlayerUiState(
    val phase: PlayerScreenPhase = PlayerScreenPhase.ENTER_NICKNAME,
    val session: QuizSession? = null,
    val player: QuizPlayer? = null,
    val nicknameInput: String = "",
    val nicknameError: UiText? = null,
    val isJoining: Boolean = false,
    val isSubmittingAnswer: Boolean = false,
    val selectedOption: Int? = null,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val canBackupReveal: Boolean = false,
    /** True only while the current question accepts answers (started and not past its deadline). */
    val answerWindowOpen: Boolean = false,
    val uiMessage: UiText? = null
)

class QuizPlayerViewModel(
    private val sessionId: String,
    private val repository: QuizRepository,
    private val gateway: QuizGateway = NativeQuizGateway,
    private val authRepository: AuthRepository,
    private val activeQuizStore: ActiveQuizStore? = null,
    private val analytics: AnalyticsTracker = NoOpAnalyticsTracker
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuizPlayerUiState())
    val uiState: StateFlow<QuizPlayerUiState> = _uiState.asStateFlow()

    private var clockOffsetMs: Long = 0L
    /** Set once the offset came from the server; a resumed player never calls [joinSession]. */
    private var clockSynced = false
    private var clockSyncJob: Job? = null
    private var countdownJob: Job? = null
    private var playerJob: Job? = null
    private var sessionJob: Job? = null
    private var lastObservedQuestionIndex: Int = -1

    init {
        observeSession()
        observeCurrentUserPlayer()
    }

    private fun serverNow(): Long = Clock.System.now().toEpochMilliseconds() + clockOffsetMs

    private fun observeSession() {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            gateway.observeSession(sessionId)
                .catch { e ->
                    _uiState.update { it.copy(uiMessage = mapQuizErrorToUiText(e.message)) }
                }
                .collect { session ->
                    _uiState.update { it.copy(session = session) }
                    syncPhaseWithSession(session)
                }
        }
    }

    private fun observeCurrentUserPlayer() {
        val uid = authRepository.currentUser?.uid ?: return
        playerJob?.cancel()
        playerJob = viewModelScope.launch {
            gateway.observePlayer(sessionId, uid)
                .catch { e ->
                    _uiState.update { it.copy(uiMessage = mapQuizErrorToUiText(e.message)) }
                }
                .collect { player ->
                    if (player != null && player.status != "kicked") syncClockForResumedPlayer(player.nickname)
                    _uiState.update { current ->
                        if (player?.status == "kicked") {
                            activeQuizStore?.clearActiveSession()
                            current.copy(player = player, phase = PlayerScreenPhase.KICKED)
                        } else {
                            val newPhase = if (player != null && current.phase == PlayerScreenPhase.ENTER_NICKNAME) {
                                PlayerScreenPhase.LOBBY
                            } else current.phase
                            current.copy(player = player, phase = newPhase)
                        }
                    }
                }
        }
    }

    /**
     * The answer window is judged on server time. A player who reopens an active session skips
     * [joinSession], so fetch the server clock once through the side-effect-free reconnect path.
     */
    private fun syncClockForResumedPlayer(nickname: String) {
        // A join in flight sets the offset itself; don't send a second call alongside it.
        val status = _uiState.value.session?.status
        if (clockSynced || clockSyncJob?.isActive == true || _uiState.value.isJoining || nickname.isBlank() || status == "finished" || status == "cancelled") return
        clockSyncJob = viewModelScope.launch {
            val sentAt = Clock.System.now().toEpochMilliseconds()
            val result = repository.joinQuizSession(sessionId, nickname)
            if (result is Result.Success && result.data.serverTimeMs > 0L && !clockSynced) {
                applyServerTime(result.data.serverTimeMs, sentAt)
            }
        }
    }

    private fun applyServerTime(serverTimeMs: Long, sentAtMs: Long) {
        val receivedAt = Clock.System.now().toEpochMilliseconds()
        clockOffsetMs = serverTimeMs - (sentAtMs + receivedAt) / 2
        clockSynced = true
    }

    private fun syncPhaseWithSession(session: QuizSession?) {
        if (session == null) {
            stopCountdown()
            activeQuizStore?.clearActiveSession()
            _uiState.update { current ->
                if (current.phase != PlayerScreenPhase.ENTER_NICKNAME && current.phase != PlayerScreenPhase.FINISHED) {
                    current.copy(phase = PlayerScreenPhase.CANCELLED)
                } else current
            }
            return
        }

        when (session.status) {
            "lobby" -> {
                stopCountdown()
                _uiState.update {
                    if (it.player != null) {
                        if (it.player.status == "kicked") it.copy(phase = PlayerScreenPhase.KICKED)
                        else it.copy(phase = PlayerScreenPhase.LOBBY)
                    } else it.copy(phase = PlayerScreenPhase.ENTER_NICKNAME)
                }
            }
            "question" -> {
                if (session.currentIndex != lastObservedQuestionIndex) {
                    lastObservedQuestionIndex = session.currentIndex
                    _uiState.update { it.copy(selectedOption = null, isSubmittingAnswer = false) }
                }
                startQuestionCountdown(session)
            }
            "reveal" -> {
                stopCountdown()
                _uiState.update {
                    it.copy(
                        phase = PlayerScreenPhase.REVEAL,
                        canBackupReveal = false,
                        answerWindowOpen = false
                    )
                }
            }
            "finished" -> {
                stopCountdown()
                activeQuizStore?.clearActiveSession()
                _uiState.update { it.copy(phase = PlayerScreenPhase.FINISHED) }
            }
            "cancelled" -> {
                stopCountdown()
                activeQuizStore?.clearActiveSession()
                _uiState.update { it.copy(phase = PlayerScreenPhase.CANCELLED) }
            }
        }
    }

    private fun startQuestionCountdown(session: QuizSession) {
        countdownJob?.cancel()
        val startsAt = session.questionStartsAt ?: (serverNow() + 3000L)
        val endsAt = session.questionEndsAt ?: (startsAt + 20_000L)
        val totalSec = ((endsAt - startsAt) / 1000L).toInt().coerceAtLeast(1)

        countdownJob = viewModelScope.launch {
            while (isActive) {
                val now = serverNow()
                if (now < startsAt) {
                    val prepRemaining = ((startsAt - now) / 1000L).toInt().coerceAtLeast(1)
                    _uiState.update {
                        it.copy(
                            phase = PlayerScreenPhase.GET_READY,
                            remainingSeconds = prepRemaining,
                            totalSeconds = 3,
                            answerWindowOpen = false
                        )
                    }
                } else if (now <= endsAt) {
                    val remaining = ((endsAt - now) / 1000L).toInt().coerceAtLeast(0)
                    _uiState.update { current ->
                        val phase = if (current.selectedOption != null) PlayerScreenPhase.SUBMITTED else PlayerScreenPhase.QUESTION
                        current.copy(
                            phase = phase,
                            remainingSeconds = remaining,
                            totalSeconds = totalSec,
                            canBackupReveal = false,
                            answerWindowOpen = true
                        )
                    }
                } else {
                    // Time up! Player can backup reveal 2 seconds after deadline
                    val canReveal = now >= endsAt + 2000L
                    _uiState.update { current ->
                        val phase = if (current.selectedOption != null) PlayerScreenPhase.SUBMITTED else PlayerScreenPhase.QUESTION
                        current.copy(
                            phase = phase,
                            remainingSeconds = 0,
                            totalSeconds = totalSec,
                            canBackupReveal = canReveal,
                            answerWindowOpen = false
                        )
                    }
                }
                delay(200)
            }
        }
    }

    private fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
    }

    fun onNicknameChange(value: String) {
        _uiState.update { it.copy(nicknameInput = value, nicknameError = null) }
    }

    fun joinSession() {
        val nickname = _uiState.value.nicknameInput.trim()
        if (nickname.length < 2 || nickname.length > 16) {
            _uiState.update { it.copy(nicknameError = UiText.StringResourceId(Res.string.quiz_error_nickname_invalid)) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isJoining = true, nicknameError = null) }
            analytics.click(Interaction.QUIZ_JOIN)
            val sentAt = Clock.System.now().toEpochMilliseconds()
            when (val result = repository.joinQuizSession(sessionId, nickname)) {
                is Result.Success -> {
                    if (result.data.serverTimeMs > 0L) applyServerTime(result.data.serverTimeMs, sentAt)
                    activeQuizStore?.saveActiveSession(
                        sessionId = sessionId,
                        role = "player",
                        title = _uiState.value.session?.title.orEmpty()
                    )
                    _uiState.update {
                        it.copy(
                            isJoining = false,
                            phase = PlayerScreenPhase.LOBBY
                        )
                    }
                    observeCurrentUserPlayer()
                }
                is Result.Error -> {
                    val errorUiText = mapQuizErrorToUiText(result.error.message)
                    _uiState.update { it.copy(isJoining = false, nicknameError = errorUiText) }
                }
            }
        }
    }

    fun submitAnswer(optionIndex: Int) {
        val currentSession = _uiState.value.session ?: return
        if (_uiState.value.selectedOption != null || _uiState.value.isSubmittingAnswer) return
        // A tap after the deadline would only be rejected by the server; ignore it here.
        if (!_uiState.value.answerWindowOpen || currentSession.status != "question") return
        val questionIndex = currentSession.currentIndex
        if (questionIndex < 0) return

        _uiState.update {
            it.copy(
                selectedOption = optionIndex,
                isSubmittingAnswer = true,
                phase = PlayerScreenPhase.SUBMITTED
            )
        }

        viewModelScope.launch {
            analytics.click(Interaction.QUIZ_SUBMIT_ANSWER)
            when (val result = repository.submitQuizAnswer(sessionId, questionIndex, optionIndex)) {
                is Result.Success -> {
                    _uiState.update { current ->
                        if (current.session?.currentIndex == questionIndex) current.copy(isSubmittingAnswer = false) else current
                    }
                }
                is Result.Error -> {
                    val isAlreadyAnswered = result.error.message.contains("QUIZ_ALREADY_ANSWERED", ignoreCase = true)
                    _uiState.update { current ->
                        val session = current.session
                        val stillThisQuestion = session?.status == "question" && session.currentIndex == questionIndex
                        when {
                            // The session already moved on (reveal, next question, finished): the session
                            // observer owns the phase now, so a late error must not pull the player back.
                            !stillThisQuestion -> current
                            isAlreadyAnswered -> current.copy(
                                isSubmittingAnswer = false,
                                selectedOption = current.selectedOption ?: optionIndex,
                                phase = PlayerScreenPhase.SUBMITTED
                            )
                            else -> current.copy(
                                isSubmittingAnswer = false,
                                selectedOption = null,
                                phase = PlayerScreenPhase.QUESTION,
                                uiMessage = mapQuizErrorToUiText(result.error.message)
                            )
                        }
                    }
                }
            }
        }
    }

    fun triggerBackupReveal() {
        val session = _uiState.value.session ?: return
        if (!_uiState.value.canBackupReveal) return

        viewModelScope.launch {
            repository.revealQuizQuestion(sessionId, session.currentIndex)
        }
    }

    fun clearUiMessage() {
        _uiState.update { it.copy(uiMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        stopCountdown()
        clockSyncJob?.cancel()
        playerJob?.cancel()
        sessionJob?.cancel()
    }
}
