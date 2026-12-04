package com.good4.eduverification

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.good4.campuscloset.FormField
import com.good4.campuscloset.minutesAndSeconds
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.Good4Theme
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsPrimaryButton
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/** Shown on Askıda Yemek and the campus test settings until the student proves an @ogr.akdeniz.edu.tr address. */
@Composable
fun EduVerificationCard(
    state: EduVerificationState,
    title: String? = null,
    description: String? = null,
    optInLabel: String? = null,
    onOptInChange: (Boolean) -> Unit,
    onEmailChange: (String) -> Unit,
    onSendCode: () -> Unit,
    onCodeChange: (String) -> Unit,
    onConfirmCode: () -> Unit,
    onChangeEmail: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProvideGateType {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(GatePalette.success.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.School, contentDescription = null, tint = GatePalette.success, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (state.testAvailable) stringResource(Res.string.campus_test_title) else title ?: stringResource(Res.string.edu_verification_title),
                    color = GatePalette.textPrimary, style = GateType.headline
                )
            }
            Text(
                if (state.testAvailable) stringResource(Res.string.campus_test_description) else description ?: stringResource(Res.string.edu_verification_description),
                color = GatePalette.textSecondary, style = GateType.meta
            )

            Row(
                modifier = Modifier.fillMaxWidth().clip(CircleShape)
                    .toggleable(value = state.optedIn, enabled = state.codeSentTo == null, role = Role.Checkbox) { onOptInChange(it) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .background(if (state.optedIn) GatePalette.success else Color.Transparent)
                        .border(1.5.dp, if (state.optedIn) GatePalette.success else GatePalette.textSecondary.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { if (state.optedIn) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                Spacer(Modifier.width(10.dp))
                Text(optInLabel ?: stringResource(Res.string.edu_verification_opt_in), color = GatePalette.textPrimary, style = GateType.meta)
            }

            if (state.optedIn && state.codeSentTo == null) {
                SettingsGroup {
                    FormField(
                        label = stringResource(Res.string.campus_email_address_label), counter = "",
                        value = state.email, onValueChange = onEmailChange, enabled = !state.isSending && !state.testAvailable,
                        placeholder = stringResource(Res.string.campus_email_address_example), error = state.errorMessage != null, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSendCode() }),
                    )
                }
                SettingsPrimaryButton(
                    stringResource(Res.string.edu_verification_send_code),
                    enabled = !state.isSending && state.resendSeconds == 0 && state.email.isNotBlank(),
                    busy = state.isSending, onClick = onSendCode,
                )
            }

            state.codeSentTo?.let { sentTo ->
                Text(stringResource(Res.string.edu_verification_sent_to, sentTo), color = GatePalette.textSecondary, style = GateType.meta)
                SettingsGroup {
                    FormField(
                        label = stringResource(Res.string.edu_verification_code_label), counter = "${state.code.length}/6",
                        value = state.code, onValueChange = onCodeChange, enabled = !state.isConfirming,
                        placeholder = "••••••", error = state.errorMessage != null, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onConfirmCode() }),
                    )
                }
                SettingsPrimaryButton(
                    stringResource(Res.string.edu_verification_confirm),
                    enabled = !state.isConfirming && state.code.length == 6, busy = state.isConfirming, onClick = onConfirmCode,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    LinkText(stringResource(Res.string.campus_email_change_address), enabled = !state.isConfirming, onClick = onChangeEmail)
                    LinkText(
                        if (state.resendSeconds > 0) stringResource(Res.string.edu_verification_resend_in, minutesAndSeconds(state.resendSeconds))
                        else stringResource(Res.string.edu_verification_resend),
                        enabled = state.resendSeconds == 0 && !state.isSending, onClick = onSendCode,
                    )
                }
            }

            state.errorMessage?.let {
                Text(it.asString(), color = GatePalette.error, style = GateType.meta)
            }
        }
    }
}

@Composable
private fun LinkText(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (enabled) GatePalette.textPrimary else GatePalette.textSecondary, style = GateType.label,
        modifier = Modifier.clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 10.dp),
    )
}

@Composable
fun EduVerifiedBadge(email: String?, modifier: Modifier = Modifier, accessSource: String = "edu_email") {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Verified, contentDescription = null, tint = GatePalette.success, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            if (accessSource == "admin_test") stringResource(Res.string.campus_test_verified)
            else if (email.isNullOrBlank()) stringResource(Res.string.edu_verification_verified)
            else stringResource(Res.string.edu_verification_verified_email, email),
            color = GatePalette.textSecondary,
            style = GateType.caption
        )
    }
}

@Preview
@Composable
private fun EduVerificationCardPreview() {
    Good4Theme {
        EduVerificationCard(
            state = EduVerificationState(isLoading = false, optedIn = true),
            onOptInChange = {}, onEmailChange = {}, onSendCode = {},
            onCodeChange = {}, onConfirmCode = {}, onChangeEmail = {}
        )
    }
}
