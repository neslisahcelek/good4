package com.good4.user.presentation.accountsettings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.PistachioGreen
import com.good4.core.presentation.LocalThemeController
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.components.DeleteAccountConfirmDialog
import com.good4.core.presentation.components.Good4NestedScaffold
import com.good4.core.presentation.components.Good4TopBar
import com.good4.core.presentation.components.ProfileDeleteAccountButton
import com.good4.core.presentation.components.ProfileSectionCard
import com.good4.core.presentation.components.StandardButtonHeight
import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import config.LegalLinks
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.account_settings_account_management_title
import good4.composeapp.generated.resources.account_settings_business_name_label
import good4.composeapp.generated.resources.account_settings_name_label
import good4.composeapp.generated.resources.account_settings_phone_label
import good4.composeapp.generated.resources.account_settings_profile_section_title
import good4.composeapp.generated.resources.account_settings_reset_password_button
import good4.composeapp.generated.resources.account_settings_save_button
import good4.composeapp.generated.resources.account_settings_security_section_title
import good4.composeapp.generated.resources.account_settings_title
import good4.composeapp.generated.resources.profile_major_label
import good4.composeapp.generated.resources.profile_university_label
import good4.composeapp.generated.resources.schedule_settings_selection_hint
import good4.composeapp.generated.resources.university_dropdown_empty
import good4.composeapp.generated.resources.university_placeholder
import good4.composeapp.generated.resources.campus_test_title
import good4.composeapp.generated.resources.campus_test_disconnected
import good4.composeapp.generated.resources.campus_test_disconnecting
import good4.composeapp.generated.resources.campus_test_disconnect
import good4.composeapp.generated.resources.*
import androidx.compose.foundation.layout.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    mode: AccountSettingsMode,
    modifier: Modifier = Modifier,
    viewModel: AccountSettingsViewModel = koinViewModel(),
    eduViewModel: com.good4.eduverification.EduVerificationViewModel = koinViewModel(),
    analyticsViewModel: com.good4.analytics.AnalyticsConsentViewModel = koinViewModel(),
    academicSelectionPrompt: Boolean = false,
    onAcademicSelectionSaved: () -> Unit = {},
    onBackClick: () -> Unit,
    onLogout: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val eduState by eduViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = state.errorMessage?.asString()
    val infoText = state.infoMessage?.asString()
    val themeController = LocalThemeController.current
    val uriHandler = LocalUriHandler.current

    val universityOptions = listOf("Akdeniz Üniversitesi")
    val facultyOptions = listOf(
        "İktisadi ve İdari Bilimler Fakültesi",
        "Mühendislik Fakültesi",
        "Mimarlık Fakültesi",
        "Uygulamalı Bilimler Fakültesi",
        "Eğitim Fakültesi",
        "Edebiyat Fakültesi",
        "Fen Fakültesi",
        "Ziraat Fakültesi",
        "Hemşirelik Fakültesi",
        "Sağlık Bilimleri Fakültesi",
        "Turizm Fakültesi",
        "İletişim Fakültesi",
        "Hukuk Fakültesi",
        "Spor Bilimleri Fakültesi",
        "Güzel Sanatlar Fakültesi",
        "Su Ürünleri Fakültesi",
        "Kemer Denizcilik Fakültesi",
        "İlahiyat Fakültesi",
        "Diş Hekimliği Fakültesi"
    )
    val iibfDepartmentOptions = listOf(
        "İşletme",
        "İktisat",
        "Ekonometri",
        "Maliye",
        "Çalışma Ekonomisi ve Endüstri İlişkileri",
        "Siyaset Bilimi ve Kamu Yönetimi",
        "Uluslararası İlişkiler"
    )
    val departmentOptions = when (state.faculty) {
        "Mühendislik Fakültesi" -> listOf(
            "Bilgisayar Mühendisliği",
            "Yapay Zeka ve Veri Mühendisliği",
            "Elektrik-Elektronik Mühendisliği",
            "Çevre Mühendisliği",
            "Gıda Mühendisliği",
            "İnşaat Mühendisliği",
            "Jeoloji Mühendisliği",
            "Makine Mühendisliği"
        )
        "Mimarlık Fakültesi" -> listOf("Mimarlık", "İç Mimarlık")
        "Fen Fakültesi" -> listOf(
            "Biyoloji",
            "Fizik",
            "Kimya",
            "Matematik",
            "Uzay Bilimleri ve Teknolojileri"
        )
        "Ziraat Fakültesi" -> listOf(
            "Bahçe Bitkileri",
            "Bitki Koruma",
            "Tarım Ekonomisi",
            "Tarım Makinaları ve Teknolojileri Mühendisliği",
            "Tarımsal Biyoteknoloji",
            "Tarımsal Yapılar ve Sulama",
            "Tarla Bitkileri",
            "Toprak Bilimi ve Bitki Besleme",
            "Zootekni"
        )
        "Uygulamalı Bilimler Fakültesi" -> listOf(
            "Finans ve Bankacılık",
            "Pazarlama",
            "Sigortacılık",
            "Uluslararası Ticaret ve Lojistik",
            "Yönetim Bilişim Sistemleri"
        )
        "Eğitim Fakültesi" -> listOf(
            "Fen Bilgisi Eğitimi",
            "İngilizce Öğretmenliği",
            "İlköğretim Matematik Eğitimi",
            "Okul Öncesi Eğitimi",
            "Özel Eğitim Öğretmenliği",
            "Rehberlik ve Psikolojik Danışmanlık",
            "Sınıf Öğretmenliği",
            "Sosyal Bilgiler Öğretmenliği",
            "Türkçe Öğretmenliği"
        )
        "Edebiyat Fakültesi" -> listOf(
            "Alman Dili ve Edebiyatı",
            "Arkeoloji",
            "Coğrafya",
            "Eski Yunan Dili ve Edebiyatı",
            "Latin Dili ve Edebiyatı",
            "Felsefe",
            "İngiliz Dili ve Edebiyatı (Örgün)",
            "İngiliz Dili ve Edebiyatı (İkinci Öğretim)",
            "Rus Dili ve Edebiyatı",
            "Psikoloji",
            "Sanat Tarihi",
            "Sosyoloji",
            "Tarih",
            "Türk Dili ve Edebiyatı (Örgün)",
            "Türk Dili ve Edebiyatı (İkinci Öğretim)"
        )
        "Hemşirelik Fakültesi" -> listOf("Hemşirelik")
        "Sağlık Bilimleri Fakültesi" -> listOf("Beslenme ve Diyetetik")
        "Turizm Fakültesi" -> listOf(
            "Turizm İşletmeciliği",
            "Tourism Management",
            "Gastronomi ve Mutfak Sanatları",
            "Turizm Rehberliği",
            "Rekreasyon Yönetimi",
            "Turizm ve Gastronomi Yönetimi Programları"
        )
        "İletişim Fakültesi" -> listOf(
            "Gazetecilik",
            "Halkla İlişkiler ve Tanıtım",
            "Radyo Televizyon ve Sinema",
            "Reklamcılık"
        )
        "Hukuk Fakültesi" -> listOf("Hukuk")
        "Su Ürünleri Fakültesi" -> listOf("Su Ürünleri Mühendisliği")
        "Kemer Denizcilik Fakültesi" -> listOf("Denizcilik İşletmeleri Yönetimi")
        "İlahiyat Fakültesi" -> listOf("İlahiyat")
        "Diş Hekimliği Fakültesi" -> listOf("Diş Hekimliği")
        "Spor Bilimleri Fakültesi" -> listOf(
            "Beden Eğitimi ve Spor",
            "Spor Yöneticiliği",
            "Rekreasyon",
            "Antrenörlük Eğitimi"
        )
        "Güzel Sanatlar Fakültesi" -> listOf(
            "Resim",
            "Heykel",
            "Grafik",
            "Seramik",
            "Müzik",
            "Fotoğraf",
            "Sinema-TV",
            "Geleneksel Türk Sanatları",
            "Tekstil ve Moda Tasarımı"
        )
        else -> iibfDepartmentOptions
    }
    val classYearOptions = if (state.faculty == "Diş Hekimliği Fakültesi") {
        listOf("1. Sınıf", "2. Sınıf", "3. Sınıf", "4. Sınıf", "5. Sınıf")
    } else {
        listOf("1. Sınıf", "2. Sınıf", "3. Sınıf", "4. Sınıf")
    }

    androidx.lifecycle.compose.LifecycleResumeEffect(mode) {
        if (com.good4.core.util.AppEnvironment.firebaseBackend == com.good4.core.util.FirebaseBackend.V2) eduViewModel.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(mode) {
        viewModel.refresh(mode)
    }

    LaunchedEffect(state.profileSaveCount) {
        val hasAcademicSelection = listOf(state.faculty, state.major, state.classYear).all(String::isNotBlank)
        if (academicSelectionPrompt && state.profileSaveCount > 0 && hasAcademicSelection) {
            onAcademicSelectionSaved()
        }
    }

    LaunchedEffect(errorText, infoText) {
        val message = errorText ?: infoText
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    LaunchedEffect(state.isLoggedOut, state.isAccountDeleted) {
        if (state.isLoggedOut || state.isAccountDeleted) {
            onLogout()
        }
    }

    if (state.isDeleteDialogVisible) {
        DeleteAccountConfirmDialog(
            isDeleting = state.isDeleting,
            onConfirm = viewModel::deleteAccount,
            onDismiss = viewModel::hideDeleteAccountDialog
        )
    }

    val editable = !state.isSaving && !state.isLoading
    val business = mode == AccountSettingsMode.BUSINESS
    val nameField = when {
        state.isCommunityManager -> SettingsFieldUi(stringResource(Res.string.settings_community_name_label), state.communityName, viewModel::onCommunityNameChange)
        business -> SettingsFieldUi(stringResource(Res.string.account_settings_business_name_label), state.businessName, viewModel::onBusinessNameChange)
        else -> SettingsFieldUi(stringResource(Res.string.account_settings_name_label), state.fullName, viewModel::onFullNameChange)
    }
    val choices = if (mode != AccountSettingsMode.STUDENT) emptyList() else buildList {
        add(SettingsChoiceUi(
            stringResource(Res.string.profile_university_label), state.university, stringResource(Res.string.university_placeholder),
            universityOptions, viewModel::onUniversityChange, stringResource(Res.string.university_dropdown_empty)
        ))
        if (!state.isCommunityManager) {
            add(SettingsChoiceUi(stringResource(Res.string.profile_faculty_label), state.faculty, stringResource(Res.string.settings_faculty_placeholder), facultyOptions, viewModel::onFacultyChange))
            add(SettingsChoiceUi(stringResource(Res.string.profile_major_label), state.major, stringResource(Res.string.settings_major_placeholder), departmentOptions, viewModel::onMajorChange))
            add(SettingsChoiceUi(stringResource(Res.string.profile_class_label), state.classYear, stringResource(Res.string.settings_class_placeholder), classYearOptions, viewModel::onClassYearChange))
        }
    }
    val consent by analyticsViewModel.consent.collectAsStateWithLifecycle()
    val analyticsError by analyticsViewModel.error.collectAsStateWithLifecycle()

    Box(modifier.fillMaxSize()) {
        AccountSettingsPage(
            themeMode = themeController.mode,
            onThemeMode = themeController.setMode,
            profileTitle = stringResource(if (state.isCommunityManager) Res.string.settings_community_section else Res.string.account_settings_profile_section_title),
            nameField = nameField,
            choices = choices,
            academicHint = if (academicSelectionPrompt && mode == AccountSettingsMode.STUDENT && !state.isCommunityManager) {
                stringResource(Res.string.schedule_settings_selection_hint)
            } else null,
            phoneField = if (state.showPhoneField && !state.isCommunityManager) SettingsFieldUi(
                stringResource(Res.string.account_settings_phone_label),
                if (business) state.businessPhone else state.phoneNumber,
                if (business) viewModel::onBusinessPhoneChange else viewModel::onPhoneNumberChange,
                phone = true,
            ) else null,
            editable = editable,
            saving = state.isSaving,
            onSave = { viewModel.saveChanges(mode) },
            campusTest = if (eduState.testAvailable) ({ CampusTestSettings(eduState, eduViewModel) }) else null,
            // Google and Apple accounts have no password to reset.
            passwordReset = if (state.hasPasswordSignIn) PasswordResetUi(
                enabled = state.canResendPasswordReset && state.email.isNotBlank() && !state.isLoading,
                sending = state.isSendingPasswordReset,
                cooldownSeconds = state.passwordResetCooldownSeconds,
                onClick = viewModel::sendPasswordResetEmail,
            ) else null,
            analytics = if (mode == AccountSettingsMode.STUDENT) AnalyticsSettingUi(
                enabled = consent == com.good4.analytics.AnalyticsConsent.GRANTED,
                onChange = analyticsViewModel::choose,
                error = analyticsError?.asString(),
            ) else null,
            onTerms = { uriHandler.openUri(LegalLinks.TERMS) },
            onPrivacyPolicy = { uriHandler.openUri(LegalLinks.PRIVACY_POLICY) },
            onKvkk = { uriHandler.openUri(LegalLinks.PRIVACY) },
            onDeleteAccount = viewModel::showDeleteAccountDialog,
            onBack = onBackClick,
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Preview
@Composable
private fun AccountSettingsScreenPreview() {
    MaterialTheme {
        AccountSettingsScreen(
            mode = AccountSettingsMode.STUDENT,
            onBackClick = {},
            onLogout = {}
        )
    }
}


@Composable
private fun CampusTestSettings(
    state: com.good4.eduverification.EduVerificationState,
    viewModel: com.good4.eduverification.EduVerificationViewModel
) {
    CampusTestSettingsContent(state, viewModel::onOptInChange, viewModel::onEmailChange,
        viewModel::sendCode, viewModel::onCodeChange, viewModel::confirmCode,
        viewModel::changeEmail, viewModel::disconnectTest)
}

@Composable
private fun CampusTestSettingsContent(
    state: com.good4.eduverification.EduVerificationState,
    onOptInChange: (Boolean) -> Unit, onEmailChange: (String) -> Unit,
    onSendCode: () -> Unit, onCodeChange: (String) -> Unit, onConfirmCode: () -> Unit,
    onChangeEmail: () -> Unit, onDisconnect: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(state.email, color = com.good4.core.presentation.GatePalette.textSecondary)
        if (state.campusAccessAllowed) {
            com.good4.eduverification.EduVerifiedBadge(state.verifiedEmail, accessSource = state.accessSource)
        } else {
            Text(stringResource(good4.composeapp.generated.resources.Res.string.campus_test_disconnected), color = TextSecondary)
            com.good4.eduverification.EduVerificationCard(state, onOptInChange = onOptInChange,
                onEmailChange = onEmailChange, onSendCode = onSendCode, onCodeChange = onCodeChange,
                onConfirmCode = onConfirmCode, onChangeEmail = onChangeEmail)
        }
        if (state.campusAccessAllowed || state.codeSentTo != null) {
            TextButton(onClick = onDisconnect, enabled = !state.isDisconnecting && !state.isSending && !state.isConfirming) {
                Text(stringResource(if (state.isDisconnecting) good4.composeapp.generated.resources.Res.string.campus_test_disconnecting
                    else good4.composeapp.generated.resources.Res.string.campus_test_disconnect))
            }
        }
        state.loadError?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
        if (state.campusAccessAllowed) state.errorMessage?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
    }
}

@Preview
@Composable
private fun CampusTestSettingsPreview() {
    com.good4.core.presentation.Good4Theme {
        CampusTestSettingsContent(com.good4.eduverification.EduVerificationState(isLoading = false,
            testAvailable = true, email = "admin@example.com", campusAccessAllowed = true,
            accessSource = "admin_test"), {}, {}, {}, {}, {}, {}, {})
    }
}
