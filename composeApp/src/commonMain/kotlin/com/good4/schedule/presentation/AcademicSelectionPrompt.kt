package com.good4.schedule.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.Good4Theme
import com.good4.core.presentation.components.SettingsPrimaryButton
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AcademicSelectionBottomSheet(
    missingFields: List<AcademicProfileField>,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GatePalette.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        AcademicSelectionPromptContent(
            missingFields = missingFields,
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss,
            modifier = Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 24.dp)
        )
    }
}

/** Asks for the missing school details in the event pages' language: icon, title, one ink action. */
@Composable
internal fun AcademicSelectionPromptContent(
    missingFields: List<AcademicProfileField>,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProvideGateType {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(GatePalette.success.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.School, contentDescription = null, tint = GatePalette.success, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.weight(1f))
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.schedule_close_selection), onDismiss, size = 36.dp)
            }
            Text(
                text = stringResource(Res.string.schedule_selection_title),
                color = GatePalette.textPrimary,
                style = GateType.display.copy(fontSize = 26.sp, lineHeight = 31.sp),
                modifier = Modifier.padding(top = 14.dp).semantics { heading() }
            )
            Text(
                text = stringResource(academicSelectionMessageResource(missingFields)),
                color = GatePalette.textSecondary, style = GateType.meta,
                modifier = Modifier.padding(top = 6.dp)
            )
            SettingsPrimaryButton(
                stringResource(Res.string.schedule_go_to_settings), enabled = true, busy = false,
                onClick = onOpenSettings, modifier = Modifier.padding(top = 22.dp)
            )
            Text(
                text = stringResource(Res.string.schedule_selection_return_hint),
                color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
        }
    }
}

@Composable
internal fun AcademicProfileSelectionButton(onSelect: () -> Unit, modifier: Modifier = Modifier) {
    ProvideGateType {
        SettingsPrimaryButton(stringResource(Res.string.schedule_select_action), enabled = true, busy = false, onClick = onSelect, modifier = modifier)
    }
}

internal fun academicSelectionMessageResource(missingFields: List<AcademicProfileField>) =
    when (missingFields.toSet()) {
        setOf(AcademicProfileField.FACULTY) -> Res.string.schedule_missing_faculty
        setOf(AcademicProfileField.DEPARTMENT) -> Res.string.schedule_missing_department
        setOf(AcademicProfileField.CLASS_YEAR) -> Res.string.schedule_missing_class
        setOf(AcademicProfileField.FACULTY, AcademicProfileField.DEPARTMENT) -> Res.string.schedule_missing_faculty_department
        setOf(AcademicProfileField.FACULTY, AcademicProfileField.CLASS_YEAR) -> Res.string.schedule_missing_faculty_class
        setOf(AcademicProfileField.DEPARTMENT, AcademicProfileField.CLASS_YEAR) -> Res.string.schedule_missing_department_class
        else -> Res.string.schedule_missing_all
    }

@Preview
@Composable
private fun AcademicSelectionPromptPreview() {
    Good4Theme {
        AcademicSelectionPromptContent(
            missingFields = AcademicProfileField.entries,
            onOpenSettings = {},
            onDismiss = {},
            modifier = Modifier.padding(24.dp)
        )
    }
}

@Preview
@Composable
private fun AcademicSelectionPromptDarkPreview() {
    Good4Theme(darkTheme = true) {
        Box(Modifier.background(GatePalette.background)) {
            AcademicSelectionPromptContent(
                missingFields = listOf(AcademicProfileField.CLASS_YEAR),
                onOpenSettings = {},
                onDismiss = {},
                modifier = Modifier.padding(24.dp)
            )
        }
    }
}
