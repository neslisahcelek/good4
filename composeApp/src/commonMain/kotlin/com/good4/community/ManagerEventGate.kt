package com.good4.community

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.good4.core.util.shareText
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

/**
 * The real door page for one published (or past) event: wires [EventGatePage] and its sheets to the
 * ViewModel. Door helpers get the scan, manual entry and undo; editing, notes and the team stay with managers.
 */
@Composable
internal fun ManagerEventGate(
    entry: CommunityEntry,
    community: Community,
    now: LocalDateTime,
    state: CommunityState,
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    onPreviewStudent: () -> Unit,
) {
    val data = entry.data
    val canEdit = state.canEditEvents
    val registrations = state.registrationsByEntry[entry.id].orEmpty()
    val attendance = state.attendanceByEntry[entry.id].orEmpty()
    val ended = data.hasEnded(now)
    val cancelled = data.status == "cancelled"
    var menuOpen by remember(entry.id) { mutableStateOf(false) }
    var confirmCancel by remember(entry.id) { mutableStateOf(false) }
    var staffOpen by remember(entry.id) { mutableStateOf(false) }
    var announceOpen by remember(entry.id) { mutableStateOf(false) }
    var announcement by remember(entry.id) { mutableStateOf("") }
    var manualFor by remember(entry.id) { mutableStateOf<CommunityEventRegistrationDto?>(null) }
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(Res.string.event_staff_copied)
    val linkCopied = stringResource(Res.string.event_link_copied)
    val scanner = rememberEventScanLauncher(
        onScanned = { viewModel.admit(entry, scanned = it) },
        onError = viewModel::reportGateError,
    )
    LaunchedEffect(entry.id) { viewModel.clearGate() }
    CommunityBackHandler {
        when {
            manualFor != null -> manualFor = null
            menuOpen -> menuOpen = false
            staffOpen -> staffOpen = false
            announceOpen -> announceOpen = false
            confirmCancel -> confirmCancel = false
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        EventGatePage(
            entry = entry,
            hostName = community.data.name,
            now = now,
            registrations = registrations,
            attendance = attendance,
            result = state.gateResult,
            // Door answers first; a failed cancel or save on this page reports through the shared error.
            error = state.gateError ?: state.error,
            scanEnabled = !cancelled && !state.admissionBusy,
            scanning = scanner.scanning,
            onBack = onBack,
            onEdit = if (canEdit && !cancelled) ({ viewModel.openEventEditor(entry) }) else null,
            onMore = if (canEdit && !cancelled) ({ menuOpen = true }) else null,
            onScan = scanner.launch,
            onClearResult = viewModel::clearGate,
            onGuestClick = { guest ->
                if (!cancelled && attendance.none { it.userId == guest.userId }) manualFor = guest
            },
            onUndo = { viewModel.undoLastAdmission(entry) },
            notice = state.gateNotice,
        )
        val guest = manualFor
        ManualAdmitSheet(
            guestName = guest?.displayName,
            onAdmit = { reason -> if (guest != null) viewModel.admitManually(entry, guest, reason) },
            onDismiss = { manualFor = null },
        )
        val analytics: com.good4.analytics.AnalyticsTracker = org.koin.compose.koinInject()
        GateActionSheet(
            visible = menuOpen,
            title = data.title,
            actions = buildList {
                if (isEventShareable(community.data, data)) {
                    add(SheetAction(Icons.Rounded.IosShare, stringResource(Res.string.student_event_share)) {
                        analytics.click(com.good4.analytics.Interaction.EVENT_SHARE)
                        shareText(eventShareLink(entry.id))
                    })
                    add(SheetAction(Icons.Rounded.Link, stringResource(Res.string.event_action_copy_link)) {
                        analytics.click(com.good4.analytics.Interaction.EVENT_COPY_LINK)
                        clipboard.setText(AnnotatedString(eventShareLink(entry.id)))
                        viewModel.showGateNotice(linkCopied)
                    })
                }
                add(SheetAction(Icons.Rounded.Edit, stringResource(Res.string.event_action_edit)) { viewModel.openEventEditor(entry) })
                add(SheetAction(Icons.Rounded.Groups, stringResource(Res.string.event_action_staff)) { staffOpen = true; viewModel.loadStaff() })
                if (!ended) add(SheetAction(Icons.Rounded.Campaign, stringResource(Res.string.event_action_announce)) {
                    viewModel.startAnnouncement(); announcement = ""; announceOpen = true
                })
                add(SheetAction(Icons.Rounded.Visibility, stringResource(Res.string.event_action_preview)) { onPreviewStudent() })
                if (!ended) add(SheetAction(Icons.Rounded.EventBusy, stringResource(Res.string.event_action_cancel), destructive = true) { confirmCancel = true })
            },
            cancelLabel = stringResource(Res.string.event_manual_cancel),
            onDismiss = { menuOpen = false },
        )
        GateStaffSheet(
            visible = staffOpen,
            members = state.staffMembers,
            inviteLink = state.staffInviteCode,
            onCreateInvite = viewModel::createStaffInvite,
            onCopyInvite = {
                state.staffInviteCode?.let { clipboard.setText(AnnotatedString(it)); viewModel.showGateNotice(copied) }
            },
            onShareInvite = null,
            onRemove = viewModel::removeStaff,
            busy = state.staffLoading,
            onDismiss = { staffOpen = false },
        )
        AnnouncementSheet(
            visible = announceOpen,
            registeredCount = registrations.size,
            text = announcement,
            sending = state.announcementSending,
            onText = { announcement = it },
            onSend = { viewModel.sendAnnouncement(entry, announcement) { announceOpen = false; announcement = "" } },
            onDismiss = { if (!state.announcementSending) announceOpen = false },
        )
        GateConfirm(
            visible = confirmCancel,
            title = stringResource(Res.string.event_action_cancel),
            message = stringResource(Res.string.community_cancel_registered_message, registrations.size),
            confirmLabel = stringResource(Res.string.community_iptal_et),
            cancelLabel = stringResource(Res.string.event_manual_cancel),
            destructive = true,
            onConfirm = { confirmCancel = false; viewModel.cancel(entry.id) {} },
            onDismiss = { confirmCancel = false },
        )
    }
}
