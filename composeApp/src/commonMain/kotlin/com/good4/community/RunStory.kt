package com.good4.community

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import com.good4.core.presentation.SocialSportLine
import com.good4.core.presentation.CommunityAccent
import com.good4.core.presentation.SocialSportPoster
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.util.saveImageToPhotos
import com.good4.core.util.shareImage
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val STORY_WIDTH = 1080
private const val STORY_HEIGHT = 1920

/** What the story shows: one earned sticker, one badge, or the whole card. */
internal sealed interface RunStory {
    data class Sticker(val run: EarnedRun, val count: Int) : RunStory
    data class Badge(val milestone: RunMilestone) : RunStory
    data class Card(val runs: List<EarnedRun>) : RunStory
}

/** Preview of a 1080x1920 story, to save to photos or share. What is seen is what is exported. */
@Composable
internal fun RunStoryPage(story: RunStory, clubName: String, clubLogo: Painter?, onClose: () -> Unit) = ProvideGateType {
    DarkPageSystemBars()
    CommunityBackHandler(onClose)
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val savedText = stringResource(Res.string.run_story_saved)
    val failedText = stringResource(Res.string.run_story_save_failed)
    fun export(action: (androidx.compose.ui.graphics.ImageBitmap) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action(layer.toImageBitmap()) } finally { busy = false }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0D0E0D)).pointerInput(Unit) {}.statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(50.dp)) {
            Text(stringResource(Res.string.run_story_title), color = Color(0xFFF7F6F2), style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            DarkCircle(Icons.Rounded.Close, stringResource(Res.string.notification_close), Modifier.align(Alignment.CenterEnd), onClose)
        }
        Box(Modifier.weight(1f).padding(vertical = 12.dp).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(24.dp))) {
            Box(
                Modifier.layout { measurable, constraints ->
                    // Laid out at the export size whatever the phone, then scaled down to fit the preview.
                    val placeable = measurable.measure(Constraints.fixed(STORY_WIDTH, STORY_HEIGHT))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeWithLayer(0, 0) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = constraints.maxWidth / STORY_WIDTH.toFloat()
                            scaleY = scaleX
                        }
                    }
                }.drawWithContent {
                    layer.record(size = IntSize(STORY_WIDTH, STORY_HEIGHT)) { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            ) {
                CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) { StoryArt(story, clubName, clubLogo) }
            }
        }
        if (message != null) Text(message.orEmpty(), color = Color(0xFFBDBCB6), style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CapsuleButton(stringResource(Res.string.run_story_save), Color(0xFF242523), Color(0xFFF7F6F2), Modifier.weight(1f), Icons.Rounded.Download) {
                export { saveImageToPhotos(it, STORY_FILE) { saved -> message = if (saved) savedText else failedText } }
            }
            CapsuleButton(stringResource(Res.string.student_event_share), SocialSportLine, CardGreen, Modifier.weight(1f), Icons.Rounded.IosShare) {
                export { shareImage(it, STORY_FILE) }
            }
        }
    }
}

private const val STORY_FILE = "good4-kosu"

/** Fixed print layout at 3 px/dp. Leave 88 dp clear at each end for the story controls. */
@Composable
private fun StoryArt(story: RunStory, clubName: String, clubLogo: Painter?) {
    val (label, headline) = when (story) {
        is RunStory.Sticker -> Res.string.run_story_title_sticker to stringResource(Res.string.run_story_count, story.count)
        is RunStory.Badge -> Res.string.run_story_title_badge to stringResource(Res.string.run_story_badge, story.milestone.count)
        is RunStory.Card -> Res.string.run_story_title_card to stringResource(Res.string.run_story_card, story.runs.size)
    }
    Box(Modifier.fillMaxSize().background(CardGreen)) {
        TrackLines(Modifier.matchParentSize(), SocialSportPoster)
        Canvas(Modifier.matchParentSize()) {
            repeat(5) { i ->
                val x = (i * 32 - 60).dp.toPx()
                drawLine(CommunityAccent.copy(alpha = .18f), Offset(x, 0f), Offset(x - 120.dp.toPx(), 240.dp.toPx()), 12.dp.toPx())
            }
            listOf(35 to 179, 325 to 460, 319 to 169, 45 to 464).forEachIndexed { i, (x, y) ->
                val cx = x.dp.toPx()
                val cy = y.dp.toPx()
                val r = (if (i < 2) 11 else 6).dp.toPx()
                val glint = Path().apply {
                    moveTo(cx, cy - r)
                    quadraticTo(cx, cy, cx + r, cy)
                    quadraticTo(cx, cy, cx, cy + r)
                    quadraticTo(cx, cy, cx - r, cy)
                    quadraticTo(cx, cy, cx, cy - r)
                    close()
                }
                drawPath(glint, if (i < 2) SocialSportLine else Color.White)
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(label), color = Color.White, style = GateType.headline)
            Text(headline, color = SocialSportLine, style = GateType.display.copy(
                fontSize = if (story is RunStory.Badge) 37.sp else 52.sp, lineHeight = 60.sp,
                letterSpacing = (-1.6).sp, textGeometricTransform = TextGeometricTransform(skewX = -.15f)),
                maxLines = 1, modifier = Modifier.padding(horizontal = 5.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (story) {
                    is RunStory.Sticker -> RunStickerArt(story.run.sticker, story.run.title, stickerDate(story.run.date), Modifier.size(267.dp).rotate(-7f))
                    is RunStory.Badge -> RunMilestoneArt(story.milestone, Modifier.size(267.dp).rotate(5f))
                    is RunStory.Card -> StoryGrid(story.runs)
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (clubLogo != null) {
                    Image(clubLogo, null, Modifier.size(54.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    Text(stringResource(Res.string.run_story_mark), color = CommunityAccent,
                        style = GateType.title, modifier = Modifier.padding(horizontal = 12.dp))
                }
                Image(painterResource(Res.drawable.good4_logo_tile), null, Modifier.size(50.dp).clip(RoundedCornerShape(13.dp)))
            }
            Text(clubName, color = Color.White, style = GateType.meta.copy(fontWeight = FontWeight.Medium),
                textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 9.dp))
        }
    }
}

@Composable
private fun StoryGrid(runs: List<EarnedRun>) {
    val badge = RunMilestone.entries.lastOrNull { it.count <= runs.size }
    if (runs.size == 1 && badge != null) {
        Box(Modifier.size(276.dp)) {
            val run = runs.first()
            RunStickerArt(run.sticker, run.title, stickerDate(run.date), Modifier.align(Alignment.CenterStart).size(227.dp).rotate(-7f))
            RunMilestoneArt(badge, Modifier.align(Alignment.BottomEnd).size(108.dp).rotate(9f))
        }
        return
    }
    val cells: List<EarnedRun?> = runs.takeLast(8) + listOf(null)
    val columns = if (cells.size <= 4) 2 else 3
    val side = when { columns == 2 -> 128.dp; cells.size > 6 -> 86.dp; else -> 99.dp }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        cells.chunked(columns).forEachIndexed { row, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                line.forEachIndexed { column, run ->
                    val art = Modifier.size(side).rotate(if ((row + column) % 2 == 0) -6f else 5f)
                    if (run != null) RunStickerArt(run.sticker, run.title, stickerDate(run.date), art)
                    else if (badge != null) RunMilestoneArt(badge, art)
                }
            }
        }
    }
}
