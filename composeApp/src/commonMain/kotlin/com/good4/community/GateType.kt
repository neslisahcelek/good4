package com.good4.community

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.geist_medium
import good4.composeapp.generated.resources.geist_regular
import good4.composeapp.generated.resources.geist_semibold
import org.jetbrains.compose.resources.Font

/** Geist (SIL OFL 1.1): the typeface of the event pages. */
@Composable
internal fun geistFamily() = FontFamily(
    Font(Res.font.geist_regular, FontWeight.Normal),
    Font(Res.font.geist_medium, FontWeight.Medium),
    Font(Res.font.geist_semibold, FontWeight.SemiBold),
    Font(Res.font.geist_semibold, FontWeight.Bold),
)

/** Every Text inside picks up Geist without naming it. */
@Composable
internal fun ProvideGateType(content: @Composable () -> Unit) {
    val family = geistFamily()
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = family), content = content)
}

/**
 * One type scale for the event pages, so sizes relate to each other instead of being picked per screen.
 * Large sizes are tracked in slightly, as Geist is drawn for.
 */
internal object GateType {
    private val Display = TextStyle(fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp)
    private val Title = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.35).sp)
    private val Headline = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    private val Body = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp)
    private val Meta = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    private val Label = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
    private val Caption = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)

    // Merged onto LocalTextStyle so the provided family carries through.
    val display: TextStyle @Composable get() = LocalTextStyle.current.merge(Display)
    val title: TextStyle @Composable get() = LocalTextStyle.current.merge(Title)
    val headline: TextStyle @Composable get() = LocalTextStyle.current.merge(Headline)
    val body: TextStyle @Composable get() = LocalTextStyle.current.merge(Body)
    val meta: TextStyle @Composable get() = LocalTextStyle.current.merge(Meta)
    val label: TextStyle @Composable get() = LocalTextStyle.current.merge(Label)
    val caption: TextStyle @Composable get() = LocalTextStyle.current.merge(Caption)
    @Composable
    fun figure(size: TextUnit): TextStyle =
        LocalTextStyle.current.merge(TextStyle(fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp))
}
