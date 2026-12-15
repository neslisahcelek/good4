package com.good4.community

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EventLinksTest {
    @Test
    fun readsEventIdFromShareLink() {
        assertEquals("QQ8wzmCG7qqO3HcwKJQ9", parseEventShareLink("https://good4tr.com/e/QQ8wzmCG7qqO3HcwKJQ9"))
        assertEquals("abc_1-2", parseEventShareLink("https://www.good4tr.com/e/abc_1-2/?utm_source=whatsapp#top"))
        assertEquals("abc", parseEventShareLink("  HTTPS://Good4tr.com/e/abc  "))
    }

    @Test
    fun rejectsOtherLinks() {
        assertNull(parseEventShareLink("http://good4tr.com/e/abc"))
        assertNull(parseEventShareLink("https://evil.com/e/abc"))
        assertNull(parseEventShareLink("https://good4tr.com.evil.com/e/abc"))
        assertNull(parseEventShareLink("https://good4tr.com/indir"))
        assertNull(parseEventShareLink("https://good4tr.com/e/"))
        assertNull(parseEventShareLink("https://good4tr.com/e/abc/def"))
        assertNull(parseEventShareLink("https://good4tr.com/e/a%2Fb"))
        assertNull(parseEventShareLink("good4://quiz?session=abc"))
    }

    @Test
    fun sharedLinkOpensTheSameEvent() {
        assertEquals("QQ8wzmCG7qqO3HcwKJQ9", parseEventShareLink(eventShareLink("QQ8wzmCG7qqO3HcwKJQ9")))
    }

    @Test
    fun onlyEventsWithAPublicPageAreShared() {
        val event = CommunityEntryDto(kind = "event", status = "published")
        assertTrue(isEventShareable(CommunityDto(), event))
        assertFalse(isEventShareable(CommunityDto(listed = false), event))
        assertFalse(isEventShareable(CommunityDto(), event.copy(status = "draft")))
        assertFalse(isEventShareable(CommunityDto(), event.copy(status = "cancelled")))
        assertFalse(isEventShareable(CommunityDto(), event.copy(kind = "coupon")))
    }
}
