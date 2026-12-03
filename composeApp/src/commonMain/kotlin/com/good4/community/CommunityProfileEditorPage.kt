package com.good4.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The community's own profile, as managers edit it: cover and logo shaped like the student page,
 * then the description and the Instagram username. Pure UI: values and validation come from the caller.
 */
@Composable
internal fun CommunityProfileEditorPage(
    community: Community,
    /** A newly picked image (bytes or URL) or null to keep the current one. */
    coverModel: Any?,
    logoModel: Any?,
    description: String,
    instagram: String,
    instagramError: String?,
    saving: Boolean,
    canSave: Boolean,
    message: String?,
    onPickCover: () -> Unit,
    onPickLogo: () -> Unit,
    onDescription: (String) -> Unit,
    onInstagram: (String) -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .statusBarsPadding().padding(top = 60.dp, bottom = 120.dp).padding(horizontal = 20.dp),
            ) {
                CoverAndLogo(community, coverModel ?: community.data.coverUrl.ifBlank { null }, logoModel, !saving, onPickCover, onPickLogo)
                Text(
                    community.data.name, color = GatePalette.textPrimary, style = GateType.title,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    stringResource(Res.string.community_profile_name_note), color = GatePalette.textSecondary, style = GateType.meta,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(22.dp))
                EditorCard {
                    InputRow(Icons.Outlined.Notes, description, stringResource(Res.string.community_profile_description_hint), null, !saving, singleLine = false, onChange = onDescription)
                }
                Spacer(Modifier.height(12.dp))
                EditorCard {
                    InputRow(InstagramGlyph, instagram, stringResource(Res.string.community_profile_instagram_hint), instagramError, !saving, onChange = onInstagram)
                }
                Text(
                    stringResource(Res.string.community_profile_instagram_note), color = GatePalette.textSecondary, style = GateType.meta,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
            // Solid bar: the form scrolls under it when the keyboard pushes the fields up.
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(60.dp).padding(horizontal = 16.dp)) {
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.notification_close), onClose, Modifier.align(Alignment.CenterStart))
                Text(
                    stringResource(Res.string.community_profile_edit_title), color = GatePalette.textPrimary,
                    style = GateType.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.align(Alignment.Center),
                )
            }
            SaveDock(canSave && !saving, saving, message, Modifier.align(Alignment.BottomCenter), onSave)
        }
    }
}

/** The same cover-and-avatar pair students see, each with its own change control. */
@Composable
private fun CoverAndLogo(community: Community, cover: Any?, logo: Any?, enabled: Boolean, onPickCover: () -> Unit, onPickLogo: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val logoSize = 92.dp
    Box(Modifier.fillMaxWidth().padding(bottom = logoSize / 2)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).border(0.5.dp, GatePalette.stroke, shape)
                .clickable(enabled = enabled, onClick = onPickCover),
        ) {
            if (cover != null) AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().background(GatePalette.glassStrong))
            else Box(Modifier.matchParentSize().background(Brush.linearGradient(avatarGradient(community.data.name))))
            Row(
                Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AddPhotoAlternate, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(if (cover != null) Res.string.event_editor_cover_change else Res.string.event_editor_cover_add),
                    color = Color.White, style = GateType.label,
                )
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = 16.dp, y = logoSize / 2).size(logoSize)
                .clickable(enabled = enabled, onClick = onPickLogo),
        ) {
            Box(Modifier.matchParentSize().clip(CircleShape).background(GatePalette.background).padding(4.dp)) {
                if (logo != null) AsyncImage(logo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                else CommunityAvatar(community, logoSize - 8.dp, (logoSize - 8.dp) / 2)
            }
            Box(
                Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(GatePalette.background).padding(3.dp)
                    .clip(CircleShape).background(GatePalette.textPrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PhotoCamera, stringResource(Res.string.community_profile_logo_change), tint = GatePalette.background, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun SaveDock(enabled: Boolean, saving: Boolean, message: String?, modifier: Modifier, onSave: () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to GatePalette.background))
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp),
    ) {
        message?.let { FieldNote(it) }
        Box(
            Modifier.padding(top = 8.dp).fillMaxWidth().height(52.dp).clip(CircleShape)
                .background(if (enabled || saving) GatePalette.textPrimary else GatePalette.glassStrong)
                .clickable(enabled = enabled, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (saving) {
                    CircularProgressIndicator(color = GatePalette.background, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(if (saving) Res.string.community_profile_saving else Res.string.save),
                    color = if (enabled || saving) GatePalette.background else GatePalette.textSecondary,
                    style = GateType.label.copy(fontSize = 15.sp),
                )
            }
        }
    }
}
