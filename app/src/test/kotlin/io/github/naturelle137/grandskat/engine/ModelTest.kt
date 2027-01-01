// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.engine

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private val lines = checkNotNull(javaClass.getResource("/engine.txt")).readText().trim().lines()

    /** Written by `engine/tests/contract.rs`; the default parser rejects unknown and missing fields. */
    @Test
    fun readsEverythingTheEngineWrites() {
        val views = lines.filter { it.startsWith("view ") }.map { Json.decodeFromString<TableView>(it.removePrefix("view ")) }
        val events = lines.filter { it.startsWith("event ") }.map { Json.decodeFromString<TableEvent>(it.removePrefix("event ")) }
        assertEquals(lines.size, views.size + events.size)
        assertTrue(views.any { it.phase == Phase.FINISHED && it.result != null })
        assertTrue(views.any { it.config.mode == Mode.GOD && it.open.all { cards -> cards != null } })
        assertTrue(events.any { it.kind == EventKind.TRICK && it.cards.size == 3 })
    }

    @Test
    fun configSurvivesTheRoundTrip() {
        val config = Config(Mode.MEPHISTO, Level.STRONG, Scoring.PUB, kontra = false, bock = true, games = 36)
        assertEquals(config, EngineJson.decodeFromString<Config>(EngineJson.encodeToString(config)))
        // Defaults must be written out: the engine knows none.
        assertTrue("\"bock\":false" in EngineJson.encodeToString(Config()))
    }

    @Test
    fun handIsSortedByTheGame() {
        val jackClubs = Cards.of(0, Cards.JACK)
        val jackDiamonds = Cards.of(3, Cards.JACK)
        val tenHearts = Cards.of(2, Cards.TEN)
        val kingHearts = Cards.of(2, Cards.KING)
        val aceSpades = Cards.of(1, Cards.ACE)
        val sevenSpades = Cards.of(1, Cards.SEVEN)
        val hand = listOf(sevenSpades, kingHearts, jackDiamonds, aceSpades, tenHearts, jackClubs)
        assertEquals(
            listOf(jackClubs, jackDiamonds, aceSpades, sevenSpades, tenHearts, kingHearts),
            Cards.sorted(hand, GameType.SPADES),
        )
        assertEquals(
            listOf(jackClubs, jackDiamonds, aceSpades, sevenSpades, tenHearts, kingHearts),
            Cards.sorted(hand, GameType.GRAND),
        )
        // No trumps, and the ten is a low card.
        assertEquals(
            listOf(jackClubs, aceSpades, sevenSpades, kingHearts, tenHearts, jackDiamonds),
            Cards.sorted(hand, GameType.NULL),
        )
        // Clubs, spades, hearts, diamonds; only a trump suit moves to the front.
        val aces = List(4) { Cards.of(it, Cards.ACE) }
        for (game in listOf(null, GameType.NULL, GameType.GRAND, GameType.CLUBS)) assertEquals(aces, Cards.sorted(aces.reversed(), game))
        assertEquals(listOf(2, 0, 1, 3), Cards.sorted(aces, GameType.HEARTS).map(Cards::suit))
        assertEquals(listOf(3, 0, 1, 2), Cards.sorted(aces, GameType.DIAMONDS).map(Cards::suit))
    }
}
