package com.good4.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateActionSheet
import com.good4.community.GateConfirm
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.community.SheetAction
import com.good4.community.eventDayHeading
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.*
import good4.composeapp.generated.resources.*
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

private val NotificationZone = TimeZone.of("Europe/Istanbul")

private fun NotificationDto.localTime(): LocalDateTime = Instant.fromEpochSeconds(createdAt).toLocalDateTime(NotificationZone)

/** What the row's leading mark shows for each kind the server sends. */
private fun NotificationDto.icon(): ImageVector = when (kind) {
    "event" -> Icons.Rounded.Event
    "eventReminder" -> Icons.Rounded.Alarm
    "eventCancelled" -> Icons.Rounded.EventBusy
    "eventSeatOpened" -> Icons.Rounded.EventAvailable
    "eventMessage" -> Icons.Rounded.Forum
    "announcement" -> Icons.Rounded.Campaign
    "coupon" -> Icons.Rounded.LocalOffer
    "community", "social" -> Icons.Rounded.Groups
    "sport" -> Icons.Rounded.SportsSoccer
    "party" -> Icons.Rounded.Celebration
    else -> Icons.Rounded.Notifications
}

/** Whether a notification leads somewhere the app can open. */
internal fun NotificationDto.opensEvent(): Boolean = eventId.isNotBlank() && kind != "eventCancelled"

/**
 * The inbox in the event pages' language: a quiet top bar with one "more" button, a banner when the
 * phone blocks notifications, then the notifications grouped by day as plain rows with a kind mark and
 * an unread dot. Tapping a row opens it in a sheet. Pure UI: state in, taps out.
 */
@Composable
internal fun NotificationsPage(
    supported: Boolean,
    loading: Boolean,
    permission: Boolean,
    notifications: List<StudentNotification>,
    error: String?,
    pageError: String?,
    loadingMore: Boolean,
    hasMore: Boolean,
    onBack: () -> Unit,
    onSelect: (StudentNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteAll: () -> Unit,
    onPreferences: () -> Unit,
    onSystemSettings: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val unread = notifications.count { it.data.readAt == 0L }
    val today = remember { Clock.System.now().toLocalDateTime(NotificationZone).date }
    // Days in the order the list already has (newest first).
    val days = remember(notifications) { notifications.groupBy { it.data.localTime().date } }

    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            when {
                loading && notifications.isEmpty() -> CircularProgressIndicator(
                    color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.align(Alignment.Center).size(24.dp),
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp, top = 0.dp),
                ) {
                    item(key = "top") { Spacer(Modifier.statusBarsPadding().height(64.dp)) }
                    item(key = "title") {
                        Column(Modifier.padding(bottom = 4.dp)) {
                            Text(stringResource(Res.string.notification_title), color = GatePalette.textPrimary, style = GateType.display)
                            if (unread > 0) Text(
                                stringResource(Res.string.notification_unread_count, unread),
                                color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    if (supported && !permission) item(key = "permission") { PermissionBanner(onSystemSettings) }
                    if (error != null) item(key = "error") { InlineError(error, onRetry) }
                    if (!loading && notifications.isEmpty() && error == null) item(key = "empty") { EmptyInbox(supported) }

                    days.forEach { (date, items) ->
                        item(key = "day-$date") {
                            val heading = eventDayHeading(date.toString(), today)
                            Row(Modifier.padding(start = 4.dp, top = 28.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                                Text(heading?.first ?: date.toString(), color = GatePalette.textPrimary, style = GateType.label)
                                if (heading != null) Text(
                                    "  ${heading.second}", color = GatePalette.textSecondary, style = GateType.label.copy(fontWeight = FontWeight.Normal),
                                )
                            }
                        }
                        item(key = "group-$date") {
                            SettingsGroup {
                                items.forEachIndexed { index, notification ->
                                    NotificationRow(notification, onClick = { onSelect(notification) })
                                    if (index < items.lastIndex) SettingsHairline(inset = 64.dp)
                                }
                            }
                        }
                    }

                    if (hasMore || loadingMore || pageError != null) item(key = "next-page") {
                        if (!loading && pageError == null) LaunchedEffect(notifications.size) { onLoadMore() }
                        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                            if (pageError != null) InlineError(pageError, onLoadMore)
                            else CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Solid bar so the list scrolls under it, as on the other redesigned pages.
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.notification_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                if (supported) Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassCircle(Icons.Outlined.Tune, stringResource(Res.string.notification_preferences), onPreferences, size = 40.dp)
                    GlassCircle(Icons.Rounded.MoreHoriz, stringResource(Res.string.notification_more), { menuOpen = true }, size = 40.dp)
                }
            }

            GateActionSheet(
                visible = menuOpen,
                title = stringResource(Res.string.notification_title),
                actions = buildList {
                    if (unread > 0) add(SheetAction(Icons.Outlined.DoneAll, stringResource(Res.string.notification_mark_all_read), onClick = onMarkAllRead))
                    add(SheetAction(Icons.Outlined.Tune, stringResource(Res.string.notification_preferences), onClick = onPreferences))
                    if (notifications.isNotEmpty()) add(
                        SheetAction(Icons.Outlined.DeleteOutline, stringResource(Res.string.notification_delete_all), destructive = true) { confirmDeleteAll = true }
                    )
                },
                cancelLabel = stringResource(Res.string.notification_cancel),
                onDismiss = { menuOpen = false },
            )
            GateConfirm(
                visible = confirmDeleteAll,
                title = stringResource(Res.string.notification_delete_confirm_title),
                message = stringResource(Res.string.notification_delete_confirm_message),
                confirmLabel = stringResource(Res.string.notification_delete_all),
                cancelLabel = stringResource(Res.string.notification_cancel),
                destructive = true, onConfirm = onDeleteAll, onDismiss = { confirmDeleteAll = false },
            )
        }
    }
}

@Composable
private fun NotificationRow(notification: StudentNotification, onClick: () -> Unit) {
    val data = notification.data
    val unread = data.readAt == 0L
    val cancelled = data.kind == "eventCancelled"
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp)) {
        KindMark(data.icon(), if (cancelled) GatePalette.error else GatePalette.success)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    data.title, color = GatePalette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = GateType.body.copy(fontSize = 15.sp, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                val time = data.localTime().time
                Text(
                    "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}",
                    color = GatePalette.textSecondary, style = GateType.caption,
                )
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Top) {
                Text(
                    data.body, color = GatePalette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = GateType.meta.copy(fontSize = 13.5.sp, lineHeight = 18.sp), modifier = Modifier.weight(1f),
                )
                if (unread) Box(Modifier.padding(start = 10.dp, top = 6.dp).size(8.dp).clip(CircleShape).background(GatePalette.success))
            }
        }
    }
}

@Composable
private fun KindMark(icon: ImageVector, tint: Color, size: androidx.compose.ui.unit.Dp = 38.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.53f))
    }
}

@Composable
private fun PermissionBanner(onSystemSettings: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.padding(top = 20.dp).fillMaxWidth().clip(shape).background(GatePalette.warning.copy(alpha = 0.12f))
            .border(0.5.dp, GatePalette.warning.copy(alpha = 0.3f), shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.NotificationsOff, null, tint = GatePalette.warning, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.notification_permission_off_title), color = GatePalette.textPrimary, style = GateType.body.copy(fontSize = 15.sp))
            Text(stringResource(Res.string.notification_permission_off), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 12.5.sp, lineHeight = 16.sp))
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onSystemSettings).padding(horizontal = 14.dp, vertical = 8.dp),
        ) { Text(stringResource(Res.string.notification_turn_on), color = GatePalette.background, style = GateType.label) }
    }
}

@Composable
private fun InlineError(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = GatePalette.error, style = GateType.meta, textAlign = TextAlign.Center)
        Box(
            Modifier.padding(top = 10.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onRetry)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) { Text(stringResource(Res.string.notification_retry), color = GatePalette.textPrimary, style = GateType.label) }
    }
}

@Composable
private fun EmptyInbox(supported: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 96.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(GatePalette.glass), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Campaign, null, tint = GatePalette.textSecondary, modifier = Modifier.size(30.dp))
        }
        Text(
            stringResource(if (supported) Res.string.notification_empty_title else Res.string.notification_staging_unavailable),
            color = GatePalette.textPrimary, style = GateType.headline, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp),
        )
        if (supported) Text(
            stringResource(Res.string.notification_empty_body), color = GatePalette.textSecondary, style = GateType.meta,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** One notification in full: what it is, when it came, the whole text, and what you can do with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationDetailSheet(
    notification: StudentNotification?,
    onOpenEvent: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (notification == null) return
    val data = notification.data
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GatePalette.background, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        ProvideGateType {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KindMark(data.icon(), if (data.kind == "eventCancelled") GatePalette.error else GatePalette.success, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    val local = data.localTime()
                    val heading = eventDayHeading(local.date.toString(), Clock.System.now().toLocalDateTime(NotificationZone).date)
                    Text(
                        "${heading?.first ?: local.date} · ${local.time.hour.toString().padStart(2, '0')}:${local.time.minute.toString().padStart(2, '0')}",
                        color = GatePalette.textSecondary, style = GateType.meta,
                    )
                }
                Text(data.title, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(top = 16.dp))
                Text(data.body, color = GatePalette.textPrimary.copy(alpha = 0.85f), style = GateType.body.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 8.dp))
                if (data.opensEvent()) SettingsPrimaryButton(
                    stringResource(if (data.kind == "eventReminder") Res.string.notification_open_ticket else Res.string.notification_open_event),
                    enabled = true, busy = false, onClick = onOpenEvent, modifier = Modifier.padding(top = 24.dp),
                )
                Box(
                    Modifier.padding(top = if (data.opensEvent()) 10.dp else 24.dp).fillMaxWidth().height(48.dp).clip(CircleShape)
                        .background(GatePalette.error.copy(alpha = 0.1f)).clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = GatePalette.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.notification_delete), color = GatePalette.error, style = GateType.label.copy(fontSize = 15.sp))
                    }
                }
            }
        }
    }
}

/** Which kinds reach the phone, plus a way to the system switch when the phone blocks them all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationPreferencesSheet(
    visible: Boolean,
    preferences: NotificationPreferencesDto,
    enabled: Boolean,
    permission: Boolean,
    error: String?,
    onChange: (NotificationPreferencesDto) -> Unit,
    onSystemSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GatePalette.background, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        ProvideGateType {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(stringResource(Res.string.notification_preferences), color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(horizontal = 4.dp))
                Text(
                    stringResource(Res.string.notification_preferences_description), color = GatePalette.textSecondary, style = GateType.meta,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
                )
                SettingsGroup {
                    SettingsToggleRow(
                        stringResource(Res.string.notification_event_updates), preferences.eventUpdates, { onChange(preferences.copy(eventUpdates = it)) },
                        Icons.Rounded.Event, stringResource(Res.string.notification_event_updates_description), enabled,
                    )
                    SettingsHairline(inset = 48.dp)
                    SettingsToggleRow(
                        stringResource(Res.string.notification_reminders), preferences.reminders, { onChange(preferences.copy(reminders = it)) },
                        Icons.Rounded.Alarm, stringResource(Res.string.notification_reminders_description), enabled,
                    )
                    SettingsHairline(inset = 48.dp)
                    SettingsToggleRow(
                        stringResource(Res.string.notification_announcements), preferences.announcements, { onChange(preferences.copy(announcements = it)) },
                        Icons.Rounded.Campaign, stringResource(Res.string.notification_announcements_description), enabled,
                    )
                }
                error?.let { Text(it, color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
                SettingsGroup(Modifier.padding(top = 16.dp)) {
                    SettingsLinkRow(
                        stringResource(Res.string.notification_system_settings), onSystemSettings, Icons.Outlined.Settings,
                        subtitle = if (!permission) stringResource(Res.string.notification_permission_off) else null,
                    )
                }
            }
        }
    }
}
