// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnouncementsTest {
    private val hand = Announcements(
        listOf("", "s", "sz", "szo").map { "announce:hearts:$it" } + listOf("", "o").map { "announce:null:$it" },
    )

    @Test
    fun onlyPossibleGamesAreOffered() = assertEquals(listOf(GameType.HEARTS, GameType.NULL), hand.games)

    @Test
    fun higherAnnouncementsIncludeTheLowerOnes() {
        assertEquals("s", hand.toggle(GameType.HEARTS, "", 's'))
        assertEquals("sz", hand.toggle(GameType.HEARTS, "", 'z'))
        assertEquals("szo", hand.toggle(GameType.HEARTS, "", 'o'))
        assertEquals("", hand.toggle(GameType.HEARTS, "szo", 's'))
        assertEquals("s", hand.toggle(GameType.HEARTS, "szo", 'z'))
        assertEquals("sz", hand.toggle(GameType.HEARTS, "szo", 'o'))
    }

    @Test
    fun nullHasOnlyOuvert() {
        assertEquals("o", hand.toggle(GameType.NULL, "", 'o'))
        assertNull(hand.toggle(GameType.NULL, "", 's'))
    }

    @Test
    fun aHighBidLeavesOnlyNullOuvert() {
        val high = Announcements(listOf("announce:null:o", "announce:grand:"))
        assertEquals("o", high.start(GameType.NULL))
        assertEquals("o", high.toggle(GameType.NULL, "o", 'o'))
        assertEquals("", high.start(GameType.GRAND))
    }
}
