package com.good4.community

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RunCardTest {
    private val today = LocalDate(2026, 12, 16)
    private fun run(id: String, date: String) = EarnedRun(id, RunSticker.NIGHT, "Run and Coffee", date)
    private val club = Community("club", CommunityDto(name = "Koşu", runCardEnabled = true))

    @Test
    fun onlyTheLatestRecentUnseenRunIsCelebrated() {
        val runs = listOf(run("old", "2026-12-12"), run("new", "2026-12-16"))
        assertEquals("new", newlyEarnedRun(runs, emptySet(), today)?.eventId)
        assertNull(newlyEarnedRun(runs, setOf("new"), today))
        assertNull(newlyEarnedRun(listOf(run("past", "2026-12-12")), emptySet(), today))
        assertEquals("edge", newlyEarnedRun(listOf(run("edge", "2026-12-13")), emptySet(), today)?.eventId)
        assertNull(newlyEarnedRun(emptyList(), emptySet(), today))
        assertNull(newlyEarnedRun(listOf(run("broken", "")), emptySet(), today))
    }

    @Test
    fun theDoorWindowMatchesTheServer() {
        val event = CommunityEntryDto(date = "2026-12-16", time = "19:00", endDate = "2026-12-16", endTime = "21:00")
        assertFalse(event.isDoorOpen(LocalDateTime(2026, 12, 16, 16, 59)))
        assertTrue(event.isDoorOpen(LocalDateTime(2026, 12, 16, 17, 0)))
        assertTrue(event.isDoorOpen(LocalDateTime(2026, 12, 16, 23, 0)))
        assertFalse(event.isDoorOpen(LocalDateTime(2026, 12, 16, 23, 1)))
        assertFalse(CommunityEntryDto().isDoorOpen(LocalDateTime(2026, 12, 16, 19, 0)))
    }

    @Test
    fun stickersShowOnlyInCommunitiesWithTheRunCard() {
        val event = CommunityEntryDto(runStickerId = "coast")
        assertEquals(RunSticker.COAST, event.runSticker(club.data))
        assertNull(event.runSticker(CommunityDto()))
        assertNull(CommunityEntryDto(runStickerId = "made-up").runSticker(club.data))
    }

    @Test
    fun publishingNeedsAStickerButDraftsAndOlderLiveEventsDoNot() {
        fun editor(id: String?, initial: CommunityEntryDto) = EventEditorState(id, initial, initial)
        val state = CommunityState(selected = club)
        assertTrue(state.needsSticker(editor(null, CommunityEntryDto()), "published"))
        assertFalse(state.needsSticker(editor(null, CommunityEntryDto()), "draft"))
        assertTrue(state.needsSticker(editor("e", CommunityEntryDto(status = "draft")), "published"))
        assertFalse(state.needsSticker(editor("e", CommunityEntryDto(status = "published")), "published"))
        assertFalse(CommunityState(selected = Community("x", CommunityDto())).needsSticker(editor(null, CommunityEntryDto()), "published"))
    }

    @Test
    fun badgesComeAtTheirCounts() {
        assertEquals(listOf(1, 5, 10, 25), (0..30).filter { RunMilestone.at(it) != null })
        assertEquals(RunMilestone.FIFTH, RunMilestone.after(1))
        assertNull(RunMilestone.after(25))
    }
}
