package com.good4.community

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CommunityAvatarGradientTest {

    private fun community(id: String, name: String, logoUrl: String = "") = Community(
        id = id,
        data = CommunityDto(name = name, logoUrl = logoUrl)
    )

    @Test
    fun collidingCommunityNamesStillGetDistinctGradients() {
        val communities = listOf(
            community("c1", "Aynı İsim"),
            community("c2", "Aynı İsim"),
            community("c3", "Aynı İsim"),
        )

        val assigned = assignCommunityAvatarGradients(communities)

        assertEquals(3, assigned.values.toSet().size)
    }

    @Test
    fun upToPaletteSizeCommunitiesAllGetUniqueGradients() {
        val communities = List(AvatarGradients.size) { index ->
            community("club-$index", "Topluluk $index")
        }

        val assigned = assignCommunityAvatarGradients(communities)

        assertEquals(AvatarGradients.size, assigned.values.toSet().size)
    }

    @Test
    fun assignmentIsStableRegardlessOfInputOrder() {
        val a = community("alpha", "Finans360 Öğrenci Topluluğu")
        val b = community("beta", "Kadın Girişimciler Topluluğu")
        val c = community("gamma", "Yazılım Topluluğu")

        val forward = assignCommunityAvatarGradients(listOf(a, b, c))
        val reversed = assignCommunityAvatarGradients(listOf(c, b, a))

        assertEquals(forward, reversed)
        assertNotEquals(forward[a.id], forward[b.id])
    }
}
