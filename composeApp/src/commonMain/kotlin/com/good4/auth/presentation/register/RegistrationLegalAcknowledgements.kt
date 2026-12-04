package com.good4.auth.presentation.register

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.good4.core.presentation.components.Good4LoadingState

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.auth.presentation.components.AuthAccent
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import config.LegalDocumentVersions
import config.LegalLinks
import good4.composeapp.generated.resources.Res
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.ExperimentalResourceApi

@Composable
fun RegistrationLegalAcknowledgements(
    userAgreementAccepted: Boolean,
    kvkkNoticeAcknowledged: Boolean,
    onUserAgreementToggle: () -> Unit,
    onKvkkNoticeToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNotice by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegalAcknowledgementRow(
            checked = userAgreementAccepted,
            onCheckedChange = onUserAgreementToggle,
            label = buildAnnotatedString {
                withLink(
                    LinkAnnotation.Url(
                        url = LegalLinks.TERMS,
                        styles = legalLinkStyles()
                    )
                ) {
                    append(stringResource(Res.string.legal_terms_link))
                }
                append(stringResource(Res.string.legal_terms_accept_suffix))
            }
        )

        LegalAcknowledgementRow(
            checked = kvkkNoticeAcknowledged,
            onCheckedChange = onKvkkNoticeToggle,
            label = buildAnnotatedString {
                append(stringResource(Res.string.legal_kvkk_prefix))
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "kvkk-notice",
                        styles = legalLinkStyles(),
                        linkInteractionListener = LinkInteractionListener { showNotice = true }
                    )
                ) {
                    append(stringResource(Res.string.legal_kvkk_link))
                }
                append(stringResource(Res.string.legal_kvkk_ack_suffix))
            }
        )
    }

    if (showNotice) {
        LegalDocumentSheet(
            title = stringResource(Res.string.legal_kvkk_title),
            version = LegalDocumentVersions.KVKK_NOTICE_VERSION,
            resourcePath = "files/kvkk-aydinlatma-metni-v1.md",
            onOpenWebVersion = { uriHandler.openUri(LegalLinks.PRIVACY) },
            onDismiss = { showNotice = false },
        )
    }
    Text(
        text = stringResource(Res.string.legal_privacy_link, LegalDocumentVersions.PRIVACY_POLICY_VERSION),
        color = GatePalette.textPrimary,
        style = GateType.label.copy(textDecoration = TextDecoration.Underline),
        modifier = Modifier.padding(start = 6.dp, top = 6.dp).clip(RoundedCornerShape(8.dp))
            .clickable { showPrivacyPolicy = true }.padding(horizontal = 6.dp, vertical = 8.dp)
    )
    if (showPrivacyPolicy) {
        LegalDocumentSheet(
            title = stringResource(Res.string.legal_privacy_title),
            version = LegalDocumentVersions.PRIVACY_POLICY_VERSION,
            resourcePath = "files/good4-gizlilik-politikasi-v1.3.md",
            onOpenWebVersion = { uriHandler.openUri(LegalLinks.PRIVACY_POLICY) },
            onDismiss = { showPrivacyPolicy = false },
        )
    }
}

@Composable
private fun LegalAcknowledgementRow(
    checked: Boolean,
    onCheckedChange: () -> Unit,
    label: androidx.compose.ui.text.AnnotatedString
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // 44dp touch target around a 22dp round check, as on the other redesigned pages.
        Box(
            Modifier.size(44.dp).clip(CircleShape)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onCheckedChange() }),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .background(if (checked) GatePalette.success else Color.Transparent)
                    .border(1.5.dp, if (checked) GatePalette.success else GatePalette.textSecondary.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        Text(
            text = label,
            style = GateType.meta.copy(color = GatePalette.textSecondary),
            modifier = Modifier.weight(1f).padding(start = 4.dp, end = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalResourceApi::class)
@Composable
private fun LegalDocumentSheet(
    title: String,
    version: String,
    resourcePath: String,
    onOpenWebVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    var noticeText by remember { mutableStateOf<String?>(null) }
    var readFailed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            noticeText = Res.readBytes(resourcePath)
                .decodeToString()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            readFailed = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GatePalette.background
    ) {
        ProvideGateType {
        Column(
            modifier = Modifier
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = GateType.title,
                    color = GatePalette.textPrimary
                )
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.legal_document_close), onDismiss, size = 36.dp)
            }
            Text(
                text = stringResource(Res.string.legal_document_version, version),
                style = GateType.caption,
                color = GatePalette.textSecondary
            )
            when {
                noticeText != null -> Text(
                    text = noticeText!!.toReadableLegalText(),
                    style = GateType.meta.copy(lineHeight = 22.sp),
                    color = GatePalette.textPrimary
                )

                readFailed -> {
                    Text(
                        text = stringResource(Res.string.legal_document_failed),
                        style = GateType.meta,
                        color = GatePalette.textSecondary
                    )
                    Text(
                        text = stringResource(Res.string.legal_document_open_web),
                        color = GatePalette.textPrimary,
                        style = GateType.label.copy(textDecoration = TextDecoration.Underline),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenWebVersion).padding(vertical = 8.dp)
                    )
                }

                else -> Good4LoadingState(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
        }
    }
}

private fun String.toReadableLegalText(): String = lines().joinToString("\n") { line ->
    val trimmed = line.trim()
    when {
        trimmed.startsWith("#") -> trimmed.trimStart('#').trim()
        trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ").removeMarkdownEmphasis()}"
        trimmed == "---" -> ""
        else -> line.removeMarkdownEmphasis()
    }
}

private fun String.removeMarkdownEmphasis(): String =
    Regex("\\*\\*(.*?)\\*\\*").replace(this) { it.groupValues[1] }

@Composable
private fun legalLinkStyles() = TextLinkStyles(
    style = SpanStyle(
        color = GatePalette.textPrimary,
        textDecoration = TextDecoration.Underline,
        fontWeight = FontWeight.Medium
    )
)
