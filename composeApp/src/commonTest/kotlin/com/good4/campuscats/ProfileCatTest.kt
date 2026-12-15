package com.good4.campuscats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProfileCatTest {
    private fun cat(id: String, localId: String? = null) = CampusCat(
        id = id, name = id, zone = "", coatType = null, metCount = 1, firstFinder = "", coat = TabbyCoat, localId = localId
    )

    @Test
    fun noPageIsOpenWithoutAnId() {
        assertNull(profileCatFor(listOf(cat("not-met"), cat("mine", localId = "mine-1")), null))
    }

    @Test
    fun findsACatByItsSharedOrAlbumId() {
        val cats = listOf(cat("not-met"), cat("mine", localId = "mine-1"))
        assertEquals("not-met", profileCatFor(cats, "not-met")?.id)
        assertEquals("mine", profileCatFor(cats, "mine-1")?.id)
        assertNull(profileCatFor(cats, "unknown"))
    }
}
