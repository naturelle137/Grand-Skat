// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.Contract
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Phase
import io.github.naturelle137.grandskat.engine.RIGHT
import io.github.naturelle137.grandskat.engine.TableView
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RemarksTest {
    /** Games as the engine finishes them. */
    private val finished = checkNotNull(javaClass.getResource("/engine.txt")).readText().lines()
        .filter { it.startsWith("view ") }
        .map { Json.decodeFromString<TableView>(it.removePrefix("view ")) }
        .filter { it.phase.isOver }

    /** A finished game: the [declarer] took [tricks] and has [augen]. */
    private fun game(
        declarer: Int,
        won: Boolean,
        augen: Int,
        tricks: Int = 5,
        type: GameType = GameType.CLUBS,
        kontraBy: Int? = null,
        overbid: Boolean = false,
        conceded: Boolean = false,
        announced: Boolean = false,
    ): TableView {
        val view = finished.first { it.result != null }
        // The others share the rest, the one after the declarer gets more.
        val left = if (type == GameType.NULL && !won) 0 else 10 - tricks
        val all = MutableList(3) { 0 }
        all[declarer] = tricks
        all[(declarer + 1) % 3] = left - left / 2
        all[(declarer + 2) % 3] = left / 2
        return view.copy(
            declarer = declarer,
            contract = Contract(type, hand = announced, schneider = announced, schwarz = false, ouvert = false),
            kontraBy = kontraBy,
            tricks = all,
            result = checkNotNull(view.result).copy(
                won = won, overbid = overbid, conceded = conceded, augen = augen,
                // As the engine counts them.
                schneider = type != GameType.NULL && (announced || augen >= 90 || augen <= 30),
                schwarz = type != GameType.NULL && (tricks == 0 || tricks == 10),
            ),
        )
    }

    private fun TableView.topics(player: Int) = Remarks.possible(this).filter { it.player == player }.map { it.topic }.toSet()

    private fun check(view: TableView, gerda: Set<Topic>, hinnerk: Set<Topic>) {
        assertEquals(gerda, view.topics(LEFT))
        assertEquals(hinnerk, view.topics(RIGHT))
    }

    @Test
    fun anOrdinaryGameIsNotWorthAWord() {
        for (declarer in HUMAN..RIGHT) for (type in listOf(GameType.HEARTS, GameType.GRAND)) {
            assertEquals(emptyList<Remark>(), Remarks.possible(game(declarer, won = true, augen = 75, type = type)))
        }
        assertEquals(emptyList<Remark>(), Remarks.possible(game(HUMAN, won = false, augen = 50)))
        assertEquals(emptyList<Remark>(), Remarks.possible(game(HUMAN, won = true, augen = 0, tricks = 0, type = GameType.NULL)))
    }

    @Test
    fun aLostGrandIsMockedOrMourned() {
        check(game(HUMAN, won = false, augen = 50, type = GameType.GRAND), setOf(Topic.GRAND_LOST), setOf(Topic.GRAND_LOST))
        check(game(LEFT, won = false, augen = 50, type = GameType.GRAND), setOf(Topic.MY_GRAND_LOST), setOf(Topic.GRAND_LOST))
    }

    @Test
    fun aLostNullIsNoSchneider() {
        check(game(RIGHT, won = false, augen = 4, tricks = 1, type = GameType.NULL), setOf(Topic.NULL_LOST), setOf(Topic.MY_NULL_LOST))
    }

    @Test
    fun schneiderGoesToTheSideWithThirtyOrLess() {
        check(game(LEFT, won = true, augen = 90, tricks = 8), setOf(Topic.SCHNEIDER), setOf(Topic.IN_SCHNEIDER))
        check(game(HUMAN, won = true, augen = 90, tricks = 8), setOf(Topic.IN_SCHNEIDER), setOf(Topic.IN_SCHNEIDER))
        check(game(HUMAN, won = false, augen = 30, tricks = 3), setOf(Topic.SCHNEIDER), setOf(Topic.SCHNEIDER))
        check(game(RIGHT, won = false, augen = 30, tricks = 3), setOf(Topic.SCHNEIDER), setOf(Topic.IN_SCHNEIDER))
        check(game(LEFT, won = true, augen = 89, tricks = 8), emptySet(), emptySet())
        check(game(HUMAN, won = false, augen = 31, tricks = 3), emptySet(), emptySet())
    }

    @Test
    fun schwarzIsMoreThanSchneider() {
        check(game(LEFT, won = true, augen = 120, tricks = 10), setOf(Topic.SCHWARZ), setOf(Topic.IN_SCHWARZ))
        check(game(HUMAN, won = false, augen = 10, tricks = 0), setOf(Topic.SCHWARZ), setOf(Topic.SCHWARZ))
        // Tricks without any points are tricks.
        check(game(HUMAN, won = true, augen = 120, tricks = 9), setOf(Topic.IN_SCHNEIDER), setOf(Topic.IN_SCHNEIDER))
    }

    @Test
    fun anAnnouncedSchneiderThatFailedIsNone() {
        check(game(HUMAN, won = false, augen = 85, tricks = 8, announced = true), emptySet(), emptySet())
        // Sixty would not have been one short.
        check(game(HUMAN, won = false, augen = 60, announced = true), emptySet(), emptySet())
    }

    @Test
    fun sixtyIsOneShort() {
        check(game(RIGHT, won = false, augen = 60), setOf(Topic.SPLIT), setOf(Topic.MY_SPLIT))
    }

    @Test
    fun whoOverbidIsNotInSchneiderWithNinety() {
        check(game(LEFT, won = false, augen = 95, tricks = 8, overbid = true), setOf(Topic.MY_OVERBID), setOf(Topic.OVERBID))
        check(game(HUMAN, won = false, augen = 60, overbid = true), setOf(Topic.OVERBID), setOf(Topic.OVERBID))
    }

    @Test
    fun kontraHasAnAuthor() {
        check(game(HUMAN, won = false, augen = 50, kontraBy = LEFT), setOf(Topic.KONTRA_WON), emptySet())
        check(game(HUMAN, won = true, augen = 70, kontraBy = RIGHT), emptySet(), setOf(Topic.KONTRA_LOST))
        check(game(LEFT, won = false, augen = 50, kontraBy = HUMAN), setOf(Topic.KONTRA_HIT), setOf(Topic.KONTRA_PRAISE))
        // The partner keeps quiet about a Kontra of the human that went wrong.
        check(game(LEFT, won = true, augen = 70, kontraBy = HUMAN), setOf(Topic.KONTRA_MOCKED), emptySet())
        check(game(LEFT, won = false, augen = 50, kontraBy = RIGHT), setOf(Topic.KONTRA_HIT), setOf(Topic.KONTRA_WON))
    }

    @Test
    fun nothingIsSaidAboutAGameThatWasNotPlayedOut() {
        assertEquals(emptyList<Remark>(), Remarks.possible(game(HUMAN, won = false, augen = 31, type = GameType.GRAND, conceded = true)))
        // The human stopped with enough points: won, not conceded, but there are cards left.
        val stopped = game(HUMAN, won = true, augen = 92, tricks = 6).copy(tricks = listOf(6, 0, 0))
        assertEquals(emptyList<Remark>(), Remarks.possible(stopped))
    }

    @Test
    fun everybodyPassed() {
        val view = finished.first().copy(phase = Phase.PASSED_OUT, over = false, result = null, contract = null, declarer = null)
        assertEquals(listOf(LEFT, RIGHT).map { Remark(it, Topic.PASSED_OUT) }, Remarks.possible(view))
        // They speak of the next deal; after the last game there is none.
        assertEquals(emptyList<Remark>(), Remarks.possible(view.copy(over = true)))
    }

    private fun said(view: TableView) = Random(1).let { random -> List(2000) { Remarks(random).about(view) } }

    @Test
    fun remarksComeNowAndThen() {
        val said = said(game(HUMAN, won = false, augen = 50, type = GameType.GRAND))
        assertTrue(said.count { it.isEmpty() } in 400..600)
        // Both get a word in, and nobody answers for the human.
        assertEquals(setOf(LEFT, RIGHT), said.flatten().map { it.player }.toSet())
        assertTrue(said.all { it.size <= 1 })
    }

    @Test
    fun aLostGrandIsMoreInterestingThanSchneider() {
        val said = said(game(HUMAN, won = false, augen = 20, tricks = 2, type = GameType.GRAND))
        assertEquals(setOf(Topic.GRAND_LOST), said.flatten().map { it.topic }.toSet())
    }

    @Test
    fun onlyAMockedLoserHitsBack() {
        val lost = said(game(LEFT, won = false, augen = 50, type = GameType.GRAND)).filter { it.isNotEmpty() }
        val answered = lost.filter { it.size == 2 }
        assertTrue(answered.isNotEmpty() && lost.any { it == listOf(Remark(RIGHT, Topic.GRAND_LOST)) })
        for (remarks in answered) assertEquals(listOf(Remark(RIGHT, Topic.GRAND_LOST), Remark(LEFT, Topic.RETORT)), remarks)

        val praised = said(game(LEFT, won = false, augen = 50, kontraBy = HUMAN))
        assertTrue(praised.any { it == listOf(Remark(RIGHT, Topic.KONTRA_PRAISE)) } && praised.all { it.size <= 1 })
        assertTrue(said(game(LEFT, won = true, augen = 95, tricks = 8)).all { it.size <= 1 })
    }
}
