package com.good4.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// ---------------------------------------------------------------- Etkinliklerim

data class MyEventsState(val events: List<MyEvent> = emptyList(), val loading: Boolean = true, val error: String? = null)

class MyEventsViewModel(private val repository: CommunityRepository) : ViewModel() {
    private val mutable = MutableStateFlow(MyEventsState())
    val state = mutable.asStateFlow()

    fun refresh() {
        val uid = repository.currentUserId
        viewModelScope.launch {
            mutable.update { it.copy(loading = true, error = null) }
            try {
                val events = repository.myEvents()
                if (uid == repository.currentUserId) mutable.update { it.copy(events = events, loading = false) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = communityErrorText(e)
                mutable.update { it.copy(loading = false, error = message) }
            }
        }
    }
}

/** "Etkinliklerim" with real data; opening an event goes through the event deep link. */
@Composable
fun MyEventsScreen(
    onBack: () -> Unit,
    onOpenEvent: (communityId: String, eventId: String, showTicket: Boolean) -> Unit,
    onBrowse: () -> Unit,
    viewModel: MyEventsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    CommunityBackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        when {
            state.error != null && state.events.isEmpty() -> MessagePage(
                text = state.error.orEmpty(), action = stringResource(Res.string.campus_closet_retry),
                onBack = onBack, onAction = viewModel::refresh,
            )
            state.loading && state.events.isEmpty() -> MessagePage(
                text = stringResource(Res.string.community_etkinlikler_yukleniyor), action = null, onBack = onBack, onAction = {},
            )
            else -> MyEventsPage(
                now = eventNow(), events = state.events, onBack = onBack,
                onOpen = { item -> if (item.status != EventSeatStatus.CANCELLED) onOpenEvent(item.communityId, item.entry.id, false) },
                onShowTicket = { item -> onOpenEvent(item.communityId, item.entry.id, true) },
                onBrowse = onBrowse,
            )
        }
    }
}

@Composable
private fun MessagePage(text: String, action: String?, onBack: () -> Unit, onAction: () -> Unit) {
    ProvideGateType {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            Box(Modifier.height(TopBarHeight), contentAlignment = Alignment.CenterStart) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack)
            }
            Text(stringResource(Res.string.my_events_title), color = GatePalette.textPrimary, style = GateType.display)
            Spacer(Modifier.height(24.dp))
            Text(text, color = GatePalette.textSecondary, style = GateType.meta)
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                PrimaryPill(action, null, onClick = onAction)
            }
        }
    }
}

// ---------------------------------------------------------------- Görevli kodu

data class StaffCodeState(val code: String = "", val sending: Boolean = false, val error: String? = null, val joinedCommunity: String? = null)

class StaffCodeViewModel(private val repository: CommunityRepository) : ViewModel() {
    private val mutable = MutableStateFlow(StaffCodeState())
    val state = mutable.asStateFlow()

    /** Keeps only code characters and adds the dashes as the student types. */
    fun setCode(value: String) {
        val raw = value.uppercase().filter { it.isLetterOrDigit() }.take(12)
        mutable.update { it.copy(code = raw.chunked(4).joinToString("-"), error = null) }
    }

    fun submit() {
        val snapshot = mutable.value
        if (snapshot.sending || snapshot.code.count { it != '-' } != 12) return
        viewModelScope.launch {
            mutable.update { it.copy(sending = true, error = null) }
            try {
                val name = repository.acceptStaffInvite(snapshot.code)
                mutable.update { it.copy(sending = false, joinedCommunity = name) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = communityErrorText(e)
                mutable.update { it.copy(sending = false, error = message) }
            }
        }
    }
}

/** Where an invited student types the door-team code a community gave them. */
@Composable
fun StaffCodeScreen(onBack: () -> Unit, viewModel: StaffCodeViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CommunityBackHandler(onBack = onBack)
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Column(
            Modifier.fillMaxSize().background(GatePalette.background).statusBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Box(Modifier.height(TopBarHeight), contentAlignment = Alignment.CenterStart) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack)
            }
            val joined = state.joinedCommunity
            if (joined != null) {
                Spacer(Modifier.height(32.dp))
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = GatePalette.success, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text(stringResource(Res.string.staff_code_done_title, joined.ifBlank { "Topluluk" }), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 26.sp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(Res.string.staff_code_done_body), color = GatePalette.textSecondary, style = GateType.meta)
                Spacer(Modifier.height(28.dp))
                PrimaryPill(stringResource(Res.string.staff_code_done_button), null, onClick = onBack)
            } else {
            Text(stringResource(Res.string.staff_code_title), color = GatePalette.textPrimary, style = GateType.display, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(Res.string.staff_code_body), color = GatePalette.textSecondary, style = GateType.meta)
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass)
                    .border(0.5.dp, if (state.error != null) GatePalette.error else GatePalette.stroke, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                if (state.code.isEmpty()) Text(
                    stringResource(Res.string.staff_code_hint), color = GatePalette.textSecondary.copy(alpha = 0.6f),
                    style = GateType.figure(24.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                BasicTextField(
                    value = state.code, onValueChange = viewModel::setCode, singleLine = true, enabled = !state.sending,
                    textStyle = GateType.figure(24.sp).copy(color = GatePalette.textPrimary, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(GatePalette.textPrimary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.error?.let { Text(it, color = GatePalette.error, style = GateType.meta, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(20.dp))
            PrimaryPill(
                stringResource(Res.string.staff_code_submit), Icons.Rounded.Badge,
                enabled = !state.sending && state.code.count { it != '-' } == 12, onClick = viewModel::submit,
            )
            Spacer(Modifier.height(24.dp))
            }
        }
    }
}

