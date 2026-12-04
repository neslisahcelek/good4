package com.good4.student.presentation.profile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.ErrorSnackbar
import com.good4.core.presentation.UiText
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun StudentProfileScreen(
    modifier: Modifier = Modifier,
    viewModel: StudentProfileViewModel = koinViewModel(),
    onBackClick: () -> Unit,
    onLogout: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onOpenMyEvents: () -> Unit = {},
    onOpenStaffCode: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val user = state.user
    val placeholder = stringResource(Res.string.placeholder_dash)
    val uriHandler = LocalUriHandler.current
    val facts = if (state.isCommunityManager) listOf(
        ProfileFactUi(
            stringResource(Res.string.profile_community_label),
            state.communityName.ifBlank { user?.fullName?.ifBlank { placeholder } ?: placeholder }
        ),
        ProfileFactUi(
            stringResource(Res.string.profile_university_label),
            state.communityUniversity.ifBlank { user?.university?.ifBlank { placeholder } ?: placeholder }
        ),
    ) else listOf(
        ProfileFactUi(stringResource(Res.string.profile_university_label), user?.university?.ifBlank { null } ?: placeholder),
        ProfileFactUi(stringResource(Res.string.profile_faculty_label), user?.faculty?.ifBlank { null } ?: placeholder),
        ProfileFactUi(stringResource(Res.string.profile_major_label), user?.major?.ifBlank { null } ?: placeholder),
        ProfileFactUi(stringResource(Res.string.profile_class_label), user?.classYear?.ifBlank { null } ?: placeholder),
    )

    Box(modifier.fillMaxSize()) {
        StudentProfilePage(
            loading = state.isLoading,
            name = user?.fullName.orEmpty(),
            email = user?.email.orEmpty(),
            communityManager = state.isCommunityManager,
            facts = facts,
            onBack = onBackClick,
            onMyEvents = onOpenMyEvents,
            onStaffCode = onOpenStaffCode,
            onAccountSettings = onOpenAccountSettings,
            onWebPanel = if (state.isCommunityManager) {
                { uriHandler.openUri(config.ReleaseFeatures.COMMUNITY_PANEL_URL) }
            } else null,
            onLogout = {
                viewModel.logout()
                onLogout()
            },
        )
        ErrorSnackbar(
            modifier = Modifier.align(Alignment.TopCenter),
            errorMessage = state.errorMessage?.let { UiText.DynamicString(it) },
            onDismiss = {}
        )
    }
}

@Preview
@Composable
fun StudentProfileScreenPreview() {
    MaterialTheme {
        StudentProfileScreen(
            onBackClick = {},
            onLogout = {},
            onOpenAccountSettings = {}
        )
    }
}
