package com.good4.student.presentation.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.community.avatarGradient
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.*
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** One label–value line of the profile's info list. */
data class ProfileFactUi(val label: String, val value: String)

/**
 * The student profile in the event pages' language: who you are on top, the two things students
 * come here for as tiles, the school facts in one grouped list, then account settings and sign-out.
 * Pure UI: the caller passes what to show and gets the taps back.
 */
@Composable
internal fun StudentProfilePage(
    loading: Boolean,
    name: String,
    email: String,
    communityManager: Boolean,
    facts: List<ProfileFactUi>,
    onBack: () -> Unit,
    onMyEvents: () -> Unit,
    onStaffCode: () -> Unit,
    onAccountSettings: () -> Unit,
    onWebPanel: (() -> Unit)?,
    onLogout: () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            if (loading) {
                CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.align(Alignment.Center).size(24.dp))
            } else Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .statusBarsPadding().padding(top = 64.dp, bottom = 32.dp).padding(horizontal = 20.dp),
            ) {
                Identity(name, email, communityManager)

                if (!communityManager) {
                    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionTile(Icons.Outlined.ConfirmationNumber, stringResource(Res.string.my_events_title), stringResource(Res.string.my_events_entry_sub), Modifier.weight(1f), onMyEvents)
                        ActionTile(Icons.Outlined.Badge, stringResource(Res.string.staff_code_entry), stringResource(Res.string.staff_code_entry_sub), Modifier.weight(1f), onStaffCode)
                    }
                }

                if (facts.isNotEmpty()) {
                    SettingsSectionLabel(stringResource(if (communityManager) Res.string.profile_section_community else Res.string.profile_section_education))
                    SettingsGroup {
                        facts.forEachIndexed { index, fact ->
                            SettingsFactRow(fact.label, fact.value)
                            if (index < facts.lastIndex) SettingsHairline()
                        }
                    }
                }

                SettingsSectionLabel(stringResource(Res.string.profile_section_account))
                SettingsGroup {
                    SettingsLinkRow(stringResource(Res.string.account_settings_title), onAccountSettings, Icons.Outlined.ManageAccounts)
                    if (onWebPanel != null) {
                        SettingsHairline()
                        SettingsLinkRow(stringResource(Res.string.community_manager_web_panel_action), onWebPanel, Icons.Outlined.OpenInBrowser)
                    }
                }

                SettingsGroup(Modifier.padding(top = 12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onLogout).padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = GatePalette.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.logout), color = GatePalette.error, style = GateType.body)
                    }
                }
            }
            // Solid bar so the page scrolls under it, as on the other redesigned pages.
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.profile_title_student), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun Identity(name: String, email: String, communityManager: Boolean) {
    val shown = name.ifBlank { stringResource(Res.string.profile_role_student) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(Brush.linearGradient(avatarGradient(shown))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                shown.trim().firstOrNull()?.uppercase() ?: stringResource(Res.string.unknown_initial),
                color = Color.White, style = GateType.figure(36.sp),
            )
        }
        Text(
            shown, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 26.sp, lineHeight = 31.sp),
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp),
        )
        if (email.isNotBlank()) Text(
            email, color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(
            Modifier.padding(top = 12.dp).clip(CircleShape).background(GatePalette.glass).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (communityManager) Icons.Outlined.Groups else Icons.Outlined.School, null, tint = GatePalette.success, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(if (communityManager) Res.string.profile_role_manager else Res.string.profile_role_student),
                color = GatePalette.textPrimary, style = GateType.label,
            )
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.heightIn(min = 124.dp).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .clickable(onClick = onClick).padding(14.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(GatePalette.success.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GatePalette.success, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        Text(title, color = GatePalette.textPrimary, style = GateType.body.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 12.sp, lineHeight = 15.sp), maxLines = 2, modifier = Modifier.padding(top = 2.dp))
    }
}
