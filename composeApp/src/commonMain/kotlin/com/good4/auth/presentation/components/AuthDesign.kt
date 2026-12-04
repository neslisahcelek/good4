package com.good4.auth.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import com.good4.community.DarkPageSystemBars
import com.good4.community.GlassCircle
import good4.composeapp.generated.resources.back
import good4.composeapp.generated.resources.auth_signing_in
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.app_name
import good4.composeapp.generated.resources.splash_logo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/*
 * Sign-in, sign-up and verification in the event pages' language: a plain page colour, grouped
 * surfaces with a hairline stroke, ink pill for the main action and a quiet pill for the rest.
 */

internal val AuthFieldShape = RoundedCornerShape(14.dp)
internal val AuthButtonHeight = 54.dp
private val AuthCardShape = RoundedCornerShape(22.dp)

/** Accent for links and small highlights; the main action itself is ink, not green. */
internal val AuthAccent: Color @Composable get() = GatePalette.success
internal val AuthOnAccent: Color @Composable get() = GatePalette.background

@Composable
internal fun authTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = GatePalette.textPrimary,
    unfocusedBorderColor = GatePalette.stroke,
    disabledBorderColor = GatePalette.stroke,
    focusedLabelColor = GatePalette.textPrimary,
    unfocusedLabelColor = GatePalette.textSecondary,
    cursorColor = GatePalette.textPrimary,
    focusedTextColor = GatePalette.textPrimary,
    unfocusedTextColor = GatePalette.textPrimary,
    focusedPlaceholderColor = GatePalette.textSecondary,
    unfocusedPlaceholderColor = GatePalette.textSecondary,
    focusedLeadingIconColor = GatePalette.textSecondary,
    unfocusedLeadingIconColor = GatePalette.textSecondary,
    focusedTrailingIconColor = GatePalette.textSecondary,
    unfocusedTrailingIconColor = GatePalette.textSecondary,
    focusedContainerColor = GatePalette.dock,
    unfocusedContainerColor = GatePalette.dock,
    disabledContainerColor = GatePalette.glass,
    errorContainerColor = GatePalette.dock,
)

/** Plain page colour behind the auth screens; also provides the Gate type family. */
@Composable
internal fun AuthBackdrop(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") belowTopBar: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    ProvideGateType {
        Box(modifier = modifier.fillMaxSize().background(GatePalette.background), content = content)
    }
}

@Composable
internal fun AuthLogoBadge(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        modifier.size(size).shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.16f))
            .clip(shape).background(Color.White).border(0.5.dp, GatePalette.stroke, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(Res.drawable.splash_logo),
            contentDescription = stringResource(Res.string.app_name),
            modifier = Modifier.padding(size * 0.14f)
        )
    }
}

@Composable
internal fun AuthCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.fillMaxWidth().clip(AuthCardShape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, AuthCardShape).padding(18.dp),
        content = content,
    )
}

@Composable
internal fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val active = enabled || loading
    Box(
        modifier.fillMaxWidth().height(AuthButtonHeight).clip(CircleShape)
            .background(if (active) GatePalette.textPrimary else GatePalette.glassStrong)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = GatePalette.background, strokeWidth = 2.dp)
        } else {
            Text(text, color = if (active) GatePalette.background else GatePalette.textSecondary, style = GateType.body)
        }
    }
}

@Composable
internal fun AuthSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leading: (@Composable () -> Unit)? = null
) {
    Box(
        modifier.fillMaxWidth().height(AuthButtonHeight).clip(CircleShape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, CircleShape)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), color = GatePalette.textPrimary, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            } else if (leading != null) {
                leading()
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = if (loading) AuthSigningInText else text,
                color = if (enabled || loading) GatePalette.textPrimary else GatePalette.textSecondary,
                style = GateType.body,
            )
        }
    }
}

/** Ink pill with the Apple mark, shared by the iOS sign-in button. */
@Composable
fun AppleButtonContent(text: String, enabled: Boolean, loading: Boolean, onClick: () -> Unit) {
    ProvideGateType {
        Box(
            Modifier.fillMaxWidth().padding(top = 10.dp).height(AuthButtonHeight).clip(CircleShape)
                .background(GatePalette.textPrimary.copy(alpha = if (enabled || loading) 1f else 0.5f))
                .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = GatePalette.background, strokeWidth = 2.dp)
                } else {
                    Text("\uF8FF", color = GatePalette.background, fontSize = 20.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Default)
                }
                Spacer(Modifier.width(10.dp))
                Text(if (loading) AuthSigningInText else text, color = GatePalette.background, style = GateType.body)
            }
        }
    }
}

/** Shown on a sign-in button while the account is being signed in after the provider sheet closes. */
internal val AuthSigningInText: String @Composable get() = stringResource(Res.string.auth_signing_in)

/** Shared look for the platform Google buttons; the platforms only own the sign-in call. */
@Composable
fun GoogleButtonContent(text: String, enabled: Boolean, loading: Boolean = false, onClick: () -> Unit) {
    ProvideGateType {
    AuthSecondaryButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        loading = loading,
        leading = { GoogleGMark(Modifier.size(20.dp)) }
    )
    }
}

/** Simplified four-colour Google "G" drawn with arcs, so no bitmap asset is needed. */
@Composable
internal fun GoogleGMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.22f
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        fun arc(color: Color, start: Float, sweep: Float) = drawArc(
            color = color,
            startAngle = start,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        arc(Color(0xFFEA4335), 200f, 118f)
        arc(Color(0xFFFBBC05), 140f, 60f)
        arc(Color(0xFF34A853), 45f, 95f)
        arc(Color(0xFF4285F4), 0f, 45f)
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(size.width / 2, size.height / 2 - stroke / 2),
            size = Size(size.width / 2 - inset + stroke / 2, stroke)
        )
    }
}

@Composable
internal fun AuthDivider(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(0.5.dp).background(GatePalette.stroke))
        Text(text, color = GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.padding(horizontal = 14.dp))
        Box(Modifier.weight(1f).height(0.5.dp).background(GatePalette.stroke))
    }
}

/** Title block used at the top of the registration forms. */
@Composable
internal fun AuthFormHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(GatePalette.success.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = GatePalette.success, modifier = Modifier.size(22.dp))
        }
        Text(title, color = GatePalette.textPrimary, style = GateType.display, modifier = Modifier.padding(top = 14.dp))
        Text(subtitle, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A labelled group of form fields on a card. */
@Composable
internal fun AuthSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Plain case on purpose: uppercase() is locale-invariant and would turn "i" into "I" in Turkish.
        Text(
            text = title, color = GatePalette.textSecondary, style = GateType.label,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        AuthCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** Large tappable option used on the "Kayıt Türü" screen. */
@Composable
internal fun AuthOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Row(
        modifier.fillMaxWidth().clip(AuthCardShape).background(GatePalette.dock)
            .border(if (highlighted) 1.dp else 0.5.dp, if (highlighted) GatePalette.textPrimary else GatePalette.stroke, AuthCardShape)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(GatePalette.success.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = GatePalette.success, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = GatePalette.textPrimary, style = GateType.headline)
            Text(description, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = GatePalette.textSecondary)
    }
}

@Composable
internal fun AuthFootnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text, color = GatePalette.textSecondary, style = GateType.caption.copy(lineHeight = 16.sp),
        textAlign = TextAlign.Center, modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun AuthErrorBanner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(GatePalette.error.copy(alpha = 0.10f)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = GatePalette.error, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = GatePalette.error, style = GateType.meta)
    }
}

/**
 * Solid Gate bar (round back button, centred title) over a plain page. [content] gets the bar's
 * height as top padding so it scrolls under it, as on the other redesigned pages.
 */
@Composable
internal fun AuthScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(modifier.fillMaxSize().background(GatePalette.background)) {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp
            content(PaddingValues(top = top))
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                if (onBack != null) GlassCircle(
                    Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBack,
                    Modifier.align(Alignment.CenterStart), size = 40.dp,
                )
                Text(title, color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

/**
 * Drop-in for the Material outlined field: label above, a quiet surface with a hairline that turns
 * ink on focus, and slots that take the same Text/Icon content the screens already pass.
 */
@Composable
internal fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    /** Applied to the editable node itself, e.g. autofill content type; [modifier] sizes the whole block. */
    fieldModifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") colors: TextFieldColors? = null,
    @Suppress("UNUSED_PARAMETER") shape: Shape? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor = when {
        isError -> GatePalette.error
        focused -> GatePalette.textPrimary
        else -> GatePalette.stroke
    }
    ProvideGateType {
        Column(modifier) {
            if (label != null) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isError) GatePalette.error else GatePalette.textSecondary,
                    LocalTextStyle provides GateType.label.copy(color = if (isError) GatePalette.error else GatePalette.textSecondary),
                ) { Box(Modifier.padding(start = 4.dp, bottom = 6.dp)) { label() } }
            }
            BasicTextField(
                value = value, onValueChange = onValueChange, enabled = enabled, readOnly = readOnly,
                singleLine = singleLine, minLines = minLines, maxLines = maxLines,
                visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
                interactionSource = interaction,
                textStyle = GateType.body.copy(color = GatePalette.textPrimary, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(GatePalette.textPrimary),
                modifier = Modifier.fillMaxWidth().then(fieldModifier),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(AuthFieldShape)
                            .background(if (enabled) GatePalette.dock else GatePalette.glass)
                            .border(if (focused || isError) 1.dp else 0.5.dp, borderColor, AuthFieldShape)
                            .padding(start = if (leadingIcon != null) 4.dp else 16.dp, end = if (trailingIcon != null) 4.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides GatePalette.textSecondary) {
                            if (leadingIcon != null) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { leadingIcon() }
                            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                                if (value.isEmpty() && placeholder != null) {
                                    CompositionLocalProvider(
                                        LocalTextStyle provides GateType.body.copy(color = GatePalette.textSecondary.copy(alpha = 0.6f), fontWeight = FontWeight.Normal),
                                    ) { placeholder() }
                                }
                                inner()
                            }
                            if (trailingIcon != null) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { trailingIcon() }
                        }
                    }
                },
            )
            if (supportingText != null) {
                CompositionLocalProvider(LocalTextStyle provides GateType.caption.copy(color = GatePalette.textSecondary, fontWeight = FontWeight.Normal)) {
                    Box(Modifier.padding(start = 4.dp, top = 6.dp)) { supportingText() }
                }
            }
        }
    }
}
