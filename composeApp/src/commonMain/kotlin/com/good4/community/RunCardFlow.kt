package com.good4.community

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil3.compose.rememberAsyncImagePainter
import com.good4.core.util.isReduceMotionEnabled
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.hours

/** An older run is already on the card; only a recent one is worth a celebration. */
private const val CELEBRATION_DAYS = 3

/** The run to celebrate: the latest one, when it is recent and was not shown before. */
internal fun newlyEarnedRun(runs: List<EarnedRun>, seen: Set<String>, today: LocalDate): EarnedRun? =
    runs.lastOrNull()?.takeIf { run ->
        run.eventId !in seen &&
            runCatching { LocalDate.parse(run.date) }.getOrNull()?.let { it.daysUntil(today) in 0..CELEBRATION_DAYS } == true
    }

/** The server lets people in from two hours before the start until two hours after the end. */
internal fun CommunityEntryDto.isDoorOpen(now: LocalDateTime): Boolean {
    val start = eventDateTime(date, time)?.toInstant(EventTimeZone) ?: return false
    val end = eventDateTime(endDate, endTime)?.toInstant(EventTimeZone) ?: (start + 2.hours)
    return now.toInstant(EventTimeZone) in (start - 2.hours)..(end + 2.hours)
}

/** The sticker of an event, when its community has the run card. */
internal fun CommunityEntryDto.runSticker(community: CommunityDto): RunSticker? =
    if (community.runCardEnabled) RunSticker.fromId(runStickerId) else null

/** The card, the winning moment and the story, over the student page that hosts them. */
@Composable
internal fun RunCardLayer(
    community: Community,
    runs: List<EarnedRun>,
    newRun: EarnedRun?,
    cardOpen: Boolean,
    onCardOpen: (Boolean) -> Unit,
    onSeen: () -> Unit,
) {
    var story by remember(community.id) { mutableStateOf<RunStory?>(null) }
    if (cardOpen) RunCardPage(community.data.name, runs, onBack = { onCardOpen(false) }, onShare = { story = it })
    if (newRun != null) {
        CommunityBackHandler(onSeen)
        StickerEarnedPage(
            newRun, count = runs.indexOfFirst { it.eventId == newRun.eventId } + 1,
            onStick = { onCardOpen(true); onSeen() }, onShare = { story = it }, reduceMotion = ::isReduceMotionEnabled,
        )
    }
    story?.let { shown ->
        val logo = community.data.logoUrl.takeIf { it.isNotBlank() }?.let { rememberAsyncImagePainter(it) }
        RunStoryPage(shown, community.data.name, logo, onClose = { story = null })
    }
}
