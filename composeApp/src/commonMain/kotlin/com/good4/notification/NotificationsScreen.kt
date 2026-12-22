package com.good4.notification

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.Good4Theme
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun NotificationsScreen(onBack: () -> Unit, viewModel: NotificationsViewModel, onOpenEvent: (StudentNotification) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberNotificationPermissionLauncher()
    var showPreferences by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshPermission()
        onPauseOrDispose { }
    }

    NotificationsPage(
        supported = state.supported,
        loading = state.loading,
        permission = state.permission,
        notifications = state.notifications,
        error = state.error?.asString(),
        pageError = state.pageError?.asString(),
        loadingMore = state.loadingMore,
        hasMore = state.nextCursor != null,
        onBack = onBack,
        onSelect = viewModel::select,
        onMarkAllRead = { viewModel.read() },
        onDeleteAll = viewModel::deleteAll,
        onPreferences = { showPreferences = true },
        onSystemSettings = { launcher.openSettings() },
        onRetry = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
    )
    NotificationPreferencesSheet(
        visible = showPreferences && state.supported,
        preferences = state.preferences,
        enabled = !state.saving && !state.loading && state.preferencesLoaded,
        permission = state.permission,
        error = state.error?.asString(),
        onChange = viewModel::savePreferences,
        onSystemSettings = { launcher.openSettings() },
        onDismiss = { showPreferences = false },
    )
    NotificationDetailSheet(
        notification = state.selected,
        onOpenEvent = { state.selected?.let(onOpenEvent) },
        onDelete = { state.selected?.let { viewModel.delete(it.id) } },
        onDismiss = viewModel::closeDetail,
    )
}

@Preview
@Composable
private fun NotificationsPreview() {
    Good4Theme {
        NotificationsPage(
            supported = true, loading = false, permission = false,
            notifications = listOf(StudentNotification("preview", NotificationDto(kind = "event", title = "Yeni etkinlik", body = "Yazılım Topluluğu bu akşam buluşuyor.", createdAt = 1790000000))),
            error = null, pageError = null, loadingMore = false, hasMore = false,
            onBack = {}, onSelect = {}, onMarkAllRead = {}, onDeleteAll = {}, onPreferences = {},
            onSystemSettings = {}, onRetry = {}, onLoadMore = {},
        )
    }
}
