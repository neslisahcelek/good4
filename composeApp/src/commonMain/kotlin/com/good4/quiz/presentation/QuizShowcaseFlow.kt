package com.good4.quiz.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.good4.community.Community
import com.good4.community.CommunityDto
import com.good4.community.CommunityEntry
import com.good4.community.CommunityEntryDto
import com.good4.community.StudentCommunityPage
import com.good4.community.eventNow
import com.good4.quiz.domain.QuizLastResult
import com.good4.quiz.domain.QuizPlayer
import com.good4.quiz.domain.QuizQuestion
import com.good4.quiz.domain.QuizReveal
import com.good4.quiz.domain.QuizSession
import com.good4.quiz.domain.QuizTopPlayer
import com.good4.quiz.presentation.join.LiveQuizCard
import com.good4.quiz.presentation.play.PlayerScreenPhase
import com.good4.quiz.presentation.play.QuizPlayerActions
import com.good4.quiz.presentation.play.QuizPlayerContent
import com.good4.quiz.presentation.play.QuizPlayerUiState
import com.good4.quiz.presentation.components.QuizAccessory
import com.good4.quiz.presentation.components.QuizAvatar
import com.good4.quiz.presentation.components.QuizCharacter
import kotlinx.coroutines.delay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.time.TimeSource

/**
 * Design-only walkthrough of a whole live quiz from one student's phone, with sample data, for the
 * feature video: the community page with the live quiz card, nickname and character, lobby, three
 * questions and the final podium. It plays itself on a fixed clock so it can be recorded and cut
 * against the presenter screen. Debug iOS builds open it with `-quizPreview flow`.
 */
object QuizShowcaseFlowData {
    const val TITLE = "Teknoloji Bilgi Yarışması"
    const val COMMUNITY = "Akdeniz Yazılım ve Teknoloji"
    const val NICKNAME = "Ece"

    val questions = listOf(
        QuizQuestion(0, "multiple_choice", "HTML'de en büyük başlık etiketi hangisidir?", listOf("<title>", "<h1>", "<head>", "<h6>"), 20),
        QuizQuestion(1, "true_false", "Git'te değişiklikleri kaydetmek için \"git commit\" kullanılır.", listOf("true", "false"), 10),
        QuizQuestion(2, "multiple_choice", "Python'da listeye eleman eklemek için hangi metot kullanılır?", listOf(".push()", ".add()", ".append()", ".insert_end()"), 20)
    )

    private val reveals = listOf(
        QuizReveal(0, 1, listOf(1, 9, 1, 1), 0, listOf(
            QuizTopPlayer("Mert", 905, 1), QuizTopPlayer("Ece", 872, 2), QuizTopPlayer("Zeynep", 851, 3),
            QuizTopPlayer("Bora", 820, 4), QuizTopPlayer("Selin", 796, 5)
        )),
        QuizReveal(1, 0, listOf(10, 2), 0, listOf(
            QuizTopPlayer("Ece", 1803, 1), QuizTopPlayer("Mert", 1712, 2), QuizTopPlayer("Zeynep", 1655, 3),
            QuizTopPlayer("Bora", 1590, 4), QuizTopPlayer("Selin", 1302, 5)
        )),
        QuizReveal(2, 2, listOf(1, 1, 9, 1), 0, listOf(
            QuizTopPlayer("Ece", 2560, 1), QuizTopPlayer("Mert", 2410, 2), QuizTopPlayer("Zeynep", 2190, 3),
            QuizTopPlayer("Bora", 1980, 4), QuizTopPlayer("Selin", 1755, 5)
        ))
    )
    private val myScores = listOf(872 to 2, 1803 to 1, 2560 to 1)
    private val myPoints = listOf(872, 931, 757)
    private val myAnswers = listOf(1, 0, 2)

    val avatarSteps = listOf(
        QuizAvatar(QuizCharacter.FOX),
        QuizAvatar(QuizCharacter.ROBOT, QuizAccessory.SUNGLASSES),
        QuizAvatar(QuizCharacter.CAT, QuizAccessory.PARTY_HAT),
        QuizAvatar(QuizCharacter.PANDA, QuizAccessory.HEADPHONES)
    )

    /** One step of the walkthrough; [build] gets the milliseconds spent inside the step. */
    class Step(val name: String, val durationMs: Long, val build: (Long) -> QuizPlayerUiState?)

    private fun session(status: String, index: Int, reveal: QuizReveal? = null, podium: List<QuizTopPlayer>? = null) = QuizSession(
        id = "showcase",
        title = TITLE,
        status = status,
        totalQuestions = questions.size,
        currentIndex = index,
        currentQuestion = questions.getOrNull(index),
        reveal = reveal,
        podium = podium
    )

    private fun me(score: Int, rank: Int, last: QuizLastResult?, streak: Int, correct: Int) = QuizPlayer(
        userId = "me", nickname = NICKNAME, score = score, rank = rank, streak = streak, correctCount = correct, lastResult = last
    )

    private fun countdown(total: Int, elapsedMs: Long) = (total - (elapsedMs / 1000).toInt()).coerceAtLeast(1)

    private fun questionSteps(i: Int, questionMs: Long, submittedMs: Long, revealMs: Long): List<Step> {
        val q = questions[i]
        val before = if (i == 0) (0 to 0) else myScores[i - 1]
        return listOf(
            Step("getready-${i + 1}", 3000) { t ->
                QuizPlayerUiState(PlayerScreenPhase.GET_READY, session("question", i), remainingSeconds = countdown(3, t), totalSeconds = 3)
            },
            Step("question-${i + 1}", questionMs) { t ->
                QuizPlayerUiState(
                    PlayerScreenPhase.QUESTION, session("question", i),
                    player = me(before.first, before.second, null, i, i),
                    remainingSeconds = countdown(q.timeLimitSec, t), totalSeconds = q.timeLimitSec
                )
            },
            Step("submitted-${i + 1}", submittedMs) { t ->
                QuizPlayerUiState(
                    PlayerScreenPhase.SUBMITTED, session("question", i),
                    player = me(before.first, before.second, null, i, i),
                    selectedOption = myAnswers[i],
                    remainingSeconds = countdown(q.timeLimitSec - (questionMs / 1000).toInt(), t), totalSeconds = q.timeLimitSec
                )
            },
            Step("reveal-${i + 1}", revealMs) { _ ->
                QuizPlayerUiState(
                    PlayerScreenPhase.REVEAL, session("reveal", i, reveals[i]),
                    player = me(myScores[i].first, myScores[i].second, QuizLastResult(i, true, myPoints[i], myAnswers[i]), i + 1, i + 1),
                    selectedOption = myAnswers[i]
                )
            }
        )
    }

    /** null state = the community page with the live quiz card. */
    val steps: List<Step> = buildList {
        add(Step("community", 4000) { null })
        add(Step("nickname", 6000) { t ->
            val typed = NICKNAME.take(((t - 600) / 220).toInt().coerceIn(0, NICKNAME.length))
            QuizPlayerUiState(PlayerScreenPhase.ENTER_NICKNAME, session("lobby", -1), nicknameInput = typed)
        })
        add(Step("joining", 900) { _ ->
            QuizPlayerUiState(PlayerScreenPhase.ENTER_NICKNAME, session("lobby", -1), nicknameInput = NICKNAME, isJoining = true)
        })
        add(Step("lobby", 6000) { _ ->
            QuizPlayerUiState(PlayerScreenPhase.LOBBY, session("lobby", -1), player = me(0, 0, null, 0, 0))
        })
        addAll(questionSteps(0, questionMs = 5000, submittedMs = 3000, revealMs = 6000))
        addAll(questionSteps(1, questionMs = 4000, submittedMs = 2000, revealMs = 5000))
        addAll(questionSteps(2, questionMs = 3000, submittedMs = 1500, revealMs = 4000))
        add(Step("finished", 12000) { _ ->
            QuizPlayerUiState(
                PlayerScreenPhase.FINISHED, session("finished", 2, podium = reveals[2].top5.take(3)),
                player = me(2560, 1, null, 3, 3)
            )
        })
    }

    fun avatarAt(stepName: String, elapsedInStep: Long): QuizAvatar = when (stepName) {
        "community" -> avatarSteps.first()
        // Characters change after the name is typed, landing on the panda with headphones.
        "nickname" -> avatarSteps[((elapsedInStep - 1700) / 1000).toInt().coerceIn(0, avatarSteps.lastIndex)]
        else -> avatarSteps.last()
    }
}

@Composable
fun QuizShowcaseFlow() {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = TimeSource.Monotonic.markNow()
        while (true) {
            delay(50)
            elapsed = start.elapsedNow().inWholeMilliseconds
        }
    }
    val steps = QuizShowcaseFlowData.steps
    var offset = 0L
    var current = steps.last()
    var inStep = current.durationMs
    for (step in steps) {
        if (elapsed < offset + step.durationMs) {
            current = step
            inStep = elapsed - offset
            break
        }
        offset += step.durationMs
    }
    val state = current.build(inStep)
    if (state == null) {
        ShowcaseCommunityPage()
    } else {
        QuizPlayerContent(
            state = state,
            actions = QuizPlayerActions(),
            onBack = {},
            avatar = QuizShowcaseFlowData.avatarAt(current.name, inStep),
            onAvatarChange = {}
        )
    }
}

@Composable
private fun ShowcaseCommunityPage() {
    val now = eventNow()
    fun day(offset: Int) = now.date.plus(offset, DateTimeUnit.DAY).toString()
    val community = Community(
        "yazilim",
        CommunityDto(
            name = QuizShowcaseFlowData.COMMUNITY,
            university = "Akdeniz Üniversitesi",
            description = "Kodlama akşamları, hackathonlar ve sektörden konuklarla söyleşiler. Her seviyeden öğrenciye açığız."
        )
    )
    fun ev(id: String, title: String, d: Int, time: String, end: String, place: String) =
        CommunityEntry(id, CommunityEntryDto(title = title, date = day(d), time = time, endDate = day(d), endTime = end, location = place, status = "published"))
    StudentCommunityPage(
        now = now, community = community, followed = true, followLoading = false, followerCount = 214,
        upcoming = listOf(
            ev("e1", "Kodlama Akşamı", 2, "19:00", "22:00", "Mühendislik Fakültesi B-204"),
            ev("e2", "Yapay Zeka Söyleşisi", 5, "18:30", "20:30", "Merkez Amfi")
        ),
        past = emptyList(), coupons = emptyList(), registeredEventIds = emptySet(), loading = false, error = null,
        onBack = {}, onToggleFollow = {}, onOpenEvent = {}, onOpenCoupon = {}, onOpenInstagram = {}, onRetry = {},
        liveQuiz = {
            LiveQuizCard(quizTitle = QuizShowcaseFlowData.TITLE, communityName = QuizShowcaseFlowData.COMMUNITY, onJoinClick = {})
        }
    )
}
