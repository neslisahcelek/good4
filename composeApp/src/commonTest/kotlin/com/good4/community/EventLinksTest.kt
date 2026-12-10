package com.good4.community

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
}
