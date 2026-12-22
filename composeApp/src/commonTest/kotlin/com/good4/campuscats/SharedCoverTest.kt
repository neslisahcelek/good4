package com.good4.campuscats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Cats other players found must show the shared photo, not only the drawing. */
class SharedCoverTest {
    @Test
    fun sharedCatKeepsItsCoverThumbnail() {
        val cat = CloudCat(id = "miskin", name = "Miskin", coverThumbUrl = "https://example.test/thumb.jpg", coverUrl = "https://example.test/full.jpg")
        assertEquals("https://example.test/thumb.jpg", cat.toCampusCat().coverThumbUrl)
    }

    @Test
    fun fallsBackToTheFullCoverWhenThereIsNoThumbnail() {
        val cat = CloudCat(id = "boncuk", name = "Boncuk", coverUrl = "https://example.test/full.jpg")
        assertEquals("https://example.test/full.jpg", cat.toCampusCat().coverThumbUrl)
    }

    @Test
    fun aCatWithoutPhotosHasNoCover() {
        assertNull(CloudCat(id = "gariban", name = "Gariban").toCampusCat().coverThumbUrl)
    }
}

/** Without a place the list must not stop at four arbitrary cats. */
class CandidatesWithoutPlaceTest {
    private fun cat(id: String, mine: Int, met: Int) = CampusCat(
        id = id, name = id, zone = "", coatType = null, metCount = met, firstFinder = "", coat = TabbyCoat, mySightings = mine
    )

    @Test
    fun offersEveryCatFamiliarOnesFirst() {
        val cats = listOf(cat("a", 0, 1), cat("b", 0, 9), cat("c", 2, 3), cat("d", 0, 4), cat("e", 0, 2), cat("f", 1, 1))
        assertEquals(listOf("c", "f", "b", "d", "e", "a"), candidatesNear(cats, null).map { it.id })
    }
}
