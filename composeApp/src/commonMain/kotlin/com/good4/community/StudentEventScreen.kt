package com.good4.community

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.good4.core.util.shareText
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

/** Where the student stands with this event, from what the server sent. */
internal fun CommunityState.seatStatus(entry: CommunityEntry, now: LocalDateTime): EventSeatStatus {
    val data = entry.data
    return when {
        data.status == "cancelled" -> EventSeatStatus.CANCELLED
        data.hasEnded(now) -> EventSeatStatus.ENDED
        entry.id in registeredEventIds -> EventSeatStatus.REGISTERED
        entry.id in waitlistPositions -> EventSeatStatus.WAITLISTED
        data.capacity > 0 && data.registrationCount >= data.capacity -> EventSeatStatus.FULL
        else -> EventSeatStatus.OPEN
    }
}

/** The student's event page wired to the ViewModel: register, ticket, waitlist, notes, cancel and report. */
@Composable
internal fun StudentEventScreen(
    community: Community,
    entry: CommunityEntry,
    state: CommunityState,
    now: LocalDateTime,
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    onReport: () -> Unit,
) {
    val data = entry.data
    val status = state.seatStatus(entry, now)
    val registered = status == EventSeatStatus.REGISTERED
    var menuOpen by remember(entry.id) { mutableStateOf(false) }
    var confirmCancel by remember(entry.id) { mutableStateOf(false) }
    LaunchedEffect(entry.id) {
        viewModel.loadEventMessages(entry.id)
        viewModel.refreshWaitlist(entry)
    }
    val sticker = data.runSticker(community.data)
    val earned = state.runs.orEmpty().any { it.eventId == entry.id }
    // From the opening of the door until the entry is recorded; the sticker then shows up on its own.
    val waitingForSticker = sticker != null && !earned && entry.id in state.registeredEventIds && data.isDoorOpen(now)
    var cardOpen by rememberSaveable(entry.id) { mutableStateOf(false) }
    LifecycleResumeEffect(entry.id, waitingForSticker) {
        if (waitingForSticker) viewModel.startRunCardUpdates()
        onPauseOrDispose { viewModel.stopRunCardUpdates() }
    }
    LaunchedEffect(entry.id, registered) { if (registered) viewModel.loadTicketToken(entry) }
    CommunityBackHandler {
        when {
            confirmCancel -> confirmCancel = false
            menuOpen -> menuOpen = false
            else -> onBack()
        }
    }
    val registeredMessage = stringResource(Res.string.community_kaydin_tamamlandi_giriste_qr_biletini_gosterebilirsin)
    val message = state.error ?: registeredMessage.takeIf { state.justRegisteredEntryId == entry.id }

    val analytics: com.good4.analytics.AnalyticsTracker = org.koin.compose.koinInject()
    Box(Modifier.fillMaxSize()) {
        StudentEventPage(
            communityId = community.id,
            entry = entry,
            hostName = community.data.name,
            now = now,
            status = status,
            goingCount = data.registrationCount,
            spotsLeft = data.capacity.takeIf { it > 0 }?.let { (it - data.registrationCount).coerceAtLeast(0) },
            waitlistPosition = state.waitlistPositions[entry.id],
            ticketToken = state.ticketTokens[entry.id],
            announcements = state.eventMessages[entry.id].orEmpty(),
            busy = entry.id in state.registrationLoadingIds || entry.id in state.waitlistLoadingIds,
            onBack = onBack,
            onMore = { menuOpen = true },
            onShare = if (isEventShareable(community.data, data)) ({
                analytics.click(com.good4.analytics.Interaction.EVENT_SHARE)
                shareText(eventShareLink(entry.id))
            }) else null,
            onOpenHost = onBack,
            onRegister = { viewModel.toggleRegistration(entry) },
            onShowTicket = { viewModel.showTicket(entry) },
            onJoinWaitlist = { viewModel.setWaitlist(entry, true) },
            onLeaveWaitlist = { viewModel.setWaitlist(entry, false) },
            message = message,
            messageIsError = state.error != null,
            onDismissMessage = { viewModel.clearError(); viewModel.clearRegistrationFeedback() },
            // A past event the student missed has nothing left to win.
            reward = sticker?.takeIf { earned || !data.hasEnded(now) }?.let { { RunStickerReward(it, data, earned) } },
        )
        GateActionSheet(
            visible = menuOpen,
            title = data.title,
            actions = buildList {
                if (registered) add(SheetAction(Icons.Rounded.EventBusy, stringResource(Res.string.community_kaydimi_iptal_et), destructive = true) { confirmCancel = true })
                add(SheetAction(Icons.Rounded.Flag, stringResource(Res.string.community_sikayet_et), destructive = true) { onReport() })
            },
            cancelLabel = stringResource(Res.string.event_manual_cancel),
            onDismiss = { menuOpen = false },
        )
        GateConfirm(
            visible = confirmCancel,
            title = stringResource(Res.string.community_kaydimi_iptal_et),
            message = stringResource(Res.string.community_cancel_my_registration, data.title),
            confirmLabel = stringResource(Res.string.community_iptal_et),
            cancelLabel = stringResource(Res.string.event_manual_cancel),
            destructive = true,
            onConfirm = { confirmCancel = false; viewModel.toggleRegistration(entry) },
            onDismiss = { confirmCancel = false },
        )
        if (community.data.runCardEnabled) RunCardLayer(
            community, state.runs.orEmpty(), state.newRun, cardOpen, { cardOpen = it }, viewModel::markRunsSeen,
        )
    }
}
