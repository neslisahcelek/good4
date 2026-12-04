package com.good4.campuscloset

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsPrimaryButton
import com.good4.core.util.openCampusOutlook
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * School e-mail check in the event pages' language: one step at a time (address, code, done),
 * an ink main action and quiet pills for the side actions. Sits inside a Gate-coloured sheet.
 */
@Composable
fun CampusEmailVerificationCard(
    state: CampusEmailVerificationState,
    onEmailChange: (String) -> Unit,
    onSendCode: () -> Unit,
    onChangeEmail: () -> Unit,
    onCodeChange: (String) -> Unit,
    onConfirmCode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val busy = state.isLoading || state.isSending || state.isConfirming
    ProvideGateType {
        Column(modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp, end = 4.dp)) {
            when {
                state.verifiedEmail != null -> {
                    StepHeader(
                        Icons.Rounded.Check,
                        stringResource(if (state.testAvailable) Res.string.campus_test_verified else Res.string.campus_closet_e_postan_onaylandi),
                        stringResource(Res.string.campus_email_verified_ready),
                        done = true,
                    )
                    Text(state.verifiedEmail, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 10.dp))
                }
                state.sentTo == null -> {
                    StepHeader(
                        Icons.Outlined.School,
                        stringResource(if (state.testAvailable) Res.string.campus_test_title else Res.string.campus_email_title),
                        stringResource(if (state.testAvailable) Res.string.campus_test_description else Res.string.campus_email_code_intro),
                    )
                    SettingsGroup(Modifier.padding(top = 18.dp)) {
                        FormField(
                            label = stringResource(Res.string.campus_email_address_label), counter = "",
                            value = state.email, onValueChange = onEmailChange, enabled = !busy && !state.testAvailable,
                            placeholder = stringResource(Res.string.campus_email_address_example), error = state.error != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                        )
                    }
                    if (!state.testAvailable) Text(
                        stringResource(Res.string.campus_email_code_hint), color = GatePalette.textSecondary, style = GateType.caption.copy(lineHeight = 16.sp),
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                    )
                    SettingsPrimaryButton(
                        text = when {
                            state.isSending -> stringResource(Res.string.campus_closet_gonderiliyor)
                            state.resendSeconds > 0 -> stringResource(Res.string.campus_email_code_resend_in, minutesAndSeconds(state.resendSeconds))
                            else -> stringResource(Res.string.campus_email_code_send)
                        },
                        enabled = !busy && state.resendSeconds == 0 && state.email.isNotBlank(),
                        busy = state.isSending, onClick = onSendCode, modifier = Modifier.padding(top = 16.dp),
                    )
                }
                else -> {
                    StepHeader(
                        Icons.Outlined.MarkEmailUnread,
                        stringResource(Res.string.campus_email_code_title),
                        stringResource(Res.string.campus_email_code_sent_to, state.sentTo),
                    )
                    CodeBoxes(
                        code = state.code, onCodeChange = onCodeChange, enabled = !busy && !state.codeBlocked,
                        error = state.error != null, modifier = Modifier.padding(top = 20.dp),
                    )
                    Text(
                        stringResource(if (state.isConfirming) Res.string.campus_closet_e_postan_dogrulaniyor else Res.string.campus_email_code_auto_confirm),
                        color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                    if (!state.isConfirming && state.code.length == 6 && !state.codeBlocked) {
                        SettingsPrimaryButton(
                            stringResource(Res.string.campus_email_code_confirm), enabled = !busy, busy = false,
                            onClick = onConfirmCode, modifier = Modifier.padding(top = 14.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        if (!state.testAvailable) QuietPill(stringResource(Res.string.campus_email_open_outlook), enabled = true) { openCampusOutlook() }
                        QuietPill(
                            if (state.resendSeconds > 0) stringResource(Res.string.campus_email_code_resend_in, minutesAndSeconds(state.resendSeconds))
                            else stringResource(Res.string.campus_closet_tekrar_gonder),
                            enabled = !busy && state.resendSeconds == 0, onClick = onSendCode,
                        )
                    }
                    Text(
                        stringResource(Res.string.campus_email_change_address), color = GatePalette.textSecondary,
                        style = GateType.label, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape)
                            .clickable(enabled = !busy, onClick = onChangeEmail).padding(vertical = 10.dp),
                    )
                }
            }
            state.error?.let {
                Text(it.asString(), color = GatePalette.error, style = GateType.meta, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            }
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, subtitle: String, done: Boolean = false) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
            .background(if (done) GatePalette.success else GatePalette.success.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (done) GatePalette.background else GatePalette.success, modifier = Modifier.size(24.dp)) }
    Text(title, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 26.sp, lineHeight = 31.sp), modifier = Modifier.padding(top = 14.dp))
    Text(subtitle, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 6.dp))
}

/** Six boxes over one hidden field, so paste and the one-time-code keyboard suggestion still work. */
@Composable
private fun CodeBoxes(code: String, onCodeChange: (String) -> Unit, enabled: Boolean, error: Boolean, modifier: Modifier = Modifier) {
    BasicTextField(
        value = code, onValueChange = onCodeChange, enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        cursorBrush = SolidColor(androidx.compose.ui.graphics.Color.Transparent),
        textStyle = GateType.body.copy(color = androidx.compose.ui.graphics.Color.Transparent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box {
                // The real field stays measurable but invisible under the boxes.
                Box(Modifier.matchParentSize()) { inner() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(6) { index ->
                        val digit = code.getOrNull(index)?.toString().orEmpty()
                        val current = index == code.length.coerceAtMost(5) && enabled
                        val shape = RoundedCornerShape(14.dp)
                        Box(
                            Modifier.weight(1f).height(58.dp).clip(shape).background(GatePalette.dock)
                                .border(
                                    if (current || error) 1.dp else 0.5.dp,
                                    when { error -> GatePalette.error; current -> GatePalette.textPrimary; else -> GatePalette.stroke },
                                    shape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) { Text(digit, color = GatePalette.textPrimary, style = GateType.figure(24.sp)) }
                    }
                }
            }
        },
    )
}

@Composable
private fun QuietPill(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(CircleShape).background(GatePalette.glassStrong)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) GatePalette.textPrimary else GatePalette.textSecondary, style = GateType.label) }
}

/** 300 → "5:00", 59 → "0:59". */
internal fun minutesAndSeconds(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"


@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun CampusEmailCodePreview() {
    com.good4.core.presentation.Good4Theme {
        CampusEmailVerificationCard(
            state = CampusEmailVerificationState(email = "123@ogr.akdeniz.edu.tr", sentTo = "123@ogr.akdeniz.edu.tr", resendSeconds = 60),
            onEmailChange = {}, onSendCode = {}, onChangeEmail = {}, onCodeChange = {}, onConfirmCode = {}
        )
    }
}
