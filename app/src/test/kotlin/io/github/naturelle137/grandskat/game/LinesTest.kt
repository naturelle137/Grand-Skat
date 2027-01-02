// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.engine.Contract
import io.github.naturelle137.grandskat.engine.EventKind
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.TableEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LinesTest {
    private val folder = File("src/main/assets/voices")
    private val lines = Lines(folder.resolve("lines.json").readText())

    private fun event(kind: EventKind, value: Int = 0) = TableEvent(kind, LEFT, value, emptyList())

    /** Every value a game can have: with or without 1 to 11, and up to 7 more stages. */
    private val bids = ((9..12).flatMap { suit -> (2..18).map { suit * it } } + (2..11).map { 24 * it } + listOf(23, 35, 46, 59)).distinct()

    private val contracts = GameType.entries.flatMap { game ->
        val open = listOf(false, true).map { Contract(game, hand = it, schneider = false, schwarz = false, ouvert = true) }
        val plain = listOf(false, true).map { Contract(game, hand = it, schneider = false, schwarz = false, ouvert = false) }
        if (game == GameType.NULL) return@flatMap plain + open
        // ISkO 2.2: Schneider and Schwarz are announced from the hand, Ouvert includes both.
        plain + Contract(game, hand = true, schneider = true, schwarz = false, ouvert = false) +
            Contract(game, hand = true, schneider = true, schwarz = true, ouvert = false) +
            Contract(game, hand = true, schneider = true, schwarz = true, ouvert = true)
    }

    /** Only the computer players are asked and offer; only the human gives up. */
    private val answers = setOf(EventKind.OFFER, EventKind.AGREE, EventKind.REFUSE)

    private fun keys(human: Boolean) = buildSet {
        for (bid in bids) add(Lines.key(event(EventKind.BID, bid), null, null, Deck.TOURNAMENT))
        for (deck in Deck.entries) for (contract in contracts) add(Lines.key(event(EventKind.ANNOUNCE), contract, LEFT, deck))
        for (kind in EventKind.entries) for (declarer in HUMAN..LEFT) {
            if (kind == EventKind.BID || kind == EventKind.ANNOUNCE) continue
            if (if (human) kind !in answers else kind != EventKind.CONCEDE) add(Lines.key(event(kind), null, declarer, Deck.TOURNAMENT))
        }
    }.filterNotNull()

    private fun keys(voice: Voice) = keys(human = voice == Voice.MAN || voice == Voice.WOMAN)

    @Test
    fun everybodyHasWordsForEverything() {
        for (voice in Voice.entries) for (key in keys(voice)) {
            val line = lines.next(voice, key)
            assertNotNull("${voice.folder} has no words for $key", line)
            assertTrue(line!!.file, folder.resolve(line.file).isFile)
            assertTrue("${line.file} lasts ${line.millis} ms", line.millis in 150..2600)
        }
    }

    @Test
    fun noFileIsForgotten() {
        val spoken = Voice.entries.flatMap { voice -> keys(voice).flatMap { key -> List(9) { lines.next(voice, key)?.file } } }.toSet()
        val there = folder.walk().filter { it.extension == "ogg" }.map { it.relativeTo(folder).path }.toSet()
        assertEquals(spoken, there)
    }

    @Test
    fun hinnerkHoldsInOtherWordsEachTime() {
        val said = List(4) { lines.next(Voice.HINNERK, "hold")!!.text }
        said.zipWithNext { a, b -> assertNotEquals(a, b) }
    }

    @Test
    fun suitsAreCalledAsOnTheDeck() {
        val clubs = Contract(GameType.CLUBS, hand = true, schneider = true, schwarz = false, ouvert = false)
        val key = { deck: Deck -> Lines.key(event(EventKind.ANNOUNCE), clubs, LEFT, deck) }
        assertEquals("clubs-hand-schneider", key(Deck.FRENCH))
        assertEquals("acorns-hand-schneider", key(Deck.GERMAN))
    }
}
