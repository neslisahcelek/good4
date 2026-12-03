package com.good4.community

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InstagramHandleTest {
    @Test
    fun keepsOnlyTheUsername() {
        assertEquals("sinemakulubu", InstagramHandle.normalize("sinemakulubu"))
        assertEquals("sinemakulubu", InstagramHandle.normalize("  @SinemaKulubu "))
        assertEquals("akdeniz.sinema_", InstagramHandle.normalize("https://www.instagram.com/akdeniz.sinema_/?hl=tr"))
        assertEquals("kulup", InstagramHandle.normalize("instagram.com/kulup"))
    }

    @Test
    fun blankMeansNoInstagram() {
        assertEquals("", InstagramHandle.normalize("   "))
    }

    @Test
    fun rejectsWhatCannotBeAUsername() {
        assertNull(InstagramHandle.normalize("sinema kulübü"))
        assertNull(InstagramHandle.normalize("@.kulup"))
        assertNull(InstagramHandle.normalize("kulup..film"))
        assertNull(InstagramHandle.normalize("https://instagram.com/p/abc123"))
        assertNull(InstagramHandle.normalize("https://example.com/kulup"))
        assertNull(InstagramHandle.normalize("a".repeat(31)))
    }
}
