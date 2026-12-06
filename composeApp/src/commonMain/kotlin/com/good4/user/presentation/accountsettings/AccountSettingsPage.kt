package com.good4.user.presentation.accountsettings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.ThemeMode
import com.good4.core.presentation.components.*
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** A value picked from a fixed list (university, faculty, department, year). */
data class SettingsChoiceUi(
    val label: String,
    val value: String,
    val placeholder: String,
    val options: List<String>,
    val onSelect: (String) -> Unit,
    val emptyText: String? = null,
)

data class SettingsFieldUi(val label: String, val value: String, val onChange: (String) -> Unit, val phone: Boolean = false)

data class PasswordResetUi(val enabled: Boolean, val sending: Boolean, val cooldownSeconds: Int, val onClick: () -> Unit)

data class AnalyticsSettingUi(val enabled: Boolean, val onChange: (Boolean) -> Unit, val error: String?)

/**
 * Account settings in the event pages' language: one grouped list per topic (look, profile, security,
 * privacy, legal, account), quiet rows instead of cards with headers, and one ink save button.
 * Pure UI: the caller passes what to show and gets the taps back.
 */
@Composable
internal fun AccountSettingsPage(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    profileTitle: String,
    nameField: SettingsFieldUi,
    choices: List<SettingsChoiceUi>,
    academicHint: String?,
    phoneField: SettingsFieldUi?,
    editable: Boolean,
    saving: Boolean,
    onSave: () -> Unit,
    campusTest: (@Composable () -> Unit)?,
    passwordReset: PasswordResetUi?,
    analytics: AnalyticsSettingUi?,
    onTerms: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onKvkk: () -> Unit,
    onDeleteAccount: () -> Unit,
    onBack: () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val focusManager = LocalFocusManager.current
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(
                Modifier.fillMaxSize()
                    // Tapping outside a field closes the keyboard, as on the register screen.
                    .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus(force = true) }) }
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding().imePadding().padding(top = 56.dp, bottom = 40.dp).padding(horizontal = 20.dp),
            ) {
                SettingsSectionLabel(stringResource(Res.string.settings_section_appearance))
                SettingsGroup {
                    SettingsSegmentedRow(
                        title = stringResource(Res.string.settings_theme_title),
                        subtitle = stringResource(
                            when (themeMode) {
                                ThemeMode.AUTO -> Res.string.settings_theme_auto_sub
                                ThemeMode.LIGHT -> Res.string.settings_theme_light_sub
                                ThemeMode.DARK -> Res.string.settings_theme_dark_sub
                            }
                        ),
                        icon = Icons.Outlined.DarkMode,
                        options = listOf(
                            ThemeMode.AUTO to stringResource(Res.string.settings_theme_auto),
                            ThemeMode.LIGHT to stringResource(Res.string.settings_theme_light),
                            ThemeMode.DARK to stringResource(Res.string.settings_theme_dark),
                        ),
                        selected = themeMode,
                        onSelect = onThemeMode,
                    )
                }

                SettingsSectionLabel(profileTitle)
                if (academicHint != null) {
                    Text(
                        academicHint, color = GatePalette.textPrimary, style = GateType.meta,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp))
                            .background(GatePalette.success.copy(alpha = 0.12f)).padding(12.dp),
                    )
                }
                SettingsGroup {
                    SettingsFieldRow(nameField.label, nameField.value, nameField.onChange, editable)
                    choices.forEach { choice ->
                        SettingsHairline()
                        SettingsChoiceRow(choice.label, choice.value, choice.placeholder, choice.options, editable, choice.onSelect, choice.emptyText)
                    }
                    if (phoneField != null) {
                        SettingsHairline()
                        SettingsFieldRow(phoneField.label, phoneField.value, phoneField.onChange, editable, keyboardType = KeyboardType.Phone)
                    }
                }
                SettingsPrimaryButton(
                    stringResource(Res.string.account_settings_save_button), enabled = editable, busy = saving, onClick = onSave,
                    modifier = Modifier.padding(top = 12.dp),
                )

                if (campusTest != null) {
                    SettingsSectionLabel(stringResource(Res.string.campus_test_title))
                    SettingsGroup { Box(Modifier.padding(16.dp)) { campusTest() } }
                }

                if (passwordReset != null) {
                    SettingsSectionLabel(stringResource(Res.string.account_settings_security_section_title))
                    SettingsGroup {
                        val label = stringResource(Res.string.account_settings_reset_password_button)
                        val secondSuffix = stringResource(Res.string.time_second_suffix)
                        SettingsLinkRow(
                            if (passwordReset.cooldownSeconds > 0) "$label (${passwordReset.cooldownSeconds} $secondSuffix)" else label,
                            passwordReset.onClick, Icons.Outlined.MailOutline,
                            subtitle = stringResource(Res.string.settings_password_reset_sub),
                            chevron = !passwordReset.sending, enabled = passwordReset.enabled && !passwordReset.sending,
                            trailing = if (passwordReset.sending) ({
                                androidx.compose.material3.CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            }) else null,
                        )
                    }
                }

                if (analytics != null) {
                    SettingsSectionLabel(stringResource(Res.string.settings_section_privacy))
                    SettingsGroup {
                        SettingsToggleRow(
                            stringResource(Res.string.analytics_settings_title), analytics.enabled, analytics.onChange, Icons.Outlined.Insights,
                            subtitle = stringResource(Res.string.analytics_settings_description),
                        )
                    }
                    analytics.error?.let { Text(it, color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(start = 4.dp, top = 6.dp)) }
                }

                SettingsSectionLabel(stringResource(Res.string.settings_section_legal))
                SettingsGroup {
                    SettingsLinkRow(stringResource(Res.string.legal_terms), onTerms, Icons.Outlined.Description)
                    SettingsHairline()
                    SettingsLinkRow(stringResource(Res.string.legal_privacy_policy), onPrivacyPolicy, Icons.Outlined.Lock)
                    SettingsHairline()
                    SettingsLinkRow(stringResource(Res.string.legal_kvkk), onKvkk, Icons.Outlined.Policy)
                }

                SettingsSectionLabel(stringResource(Res.string.account_settings_account_management_title))
                SettingsGroup {
                    SettingsLinkRow(
                        stringResource(Res.string.delete_account), onDeleteAccount, Icons.Outlined.DeleteOutline,
                        subtitle = stringResource(Res.string.account_settings_danger_section_description), tint = GatePalette.error, chevron = false,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.account_settings_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}
