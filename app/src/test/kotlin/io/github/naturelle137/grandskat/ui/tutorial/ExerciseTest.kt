// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.tutorial

import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.engine.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of the lessons against the ISkO, then every exercise against the rules. */
class ExerciseTest {
    /** E.g. "♥10"; the suits in the order of [Cards.suit]. */
    private fun card(name: String) =
        Cards.of("♣♠♥♦".indexOf(name[0]), listOf("7", "8", "9", "10", "B", "D", "K", "A").indexOf(name.drop(1)))

    private fun cards(names: String) = names.split(' ').map(::card)

    private val cardExercises = Exercises.run {
        listOf(
            follow, winner, trumps, followWithJack, ruff, grandWinner, grandFollow, nullWinner, nullFollow, feed,
        )
    }

    @Test
    fun `trumps of each game`() {
        assertEquals(cards("♣B ♠B ♥B ♦B ♥A ♥10 ♥K ♥D ♥9 ♥8 ♥7"), Rules.trumps(GameType.HEARTS))
        assertEquals(cards("♣B ♠B ♥B ♦B"), Rules.trumps(GameType.GRAND))
        assertEquals(emptyList<Int>(), Rules.trumps(GameType.NULL))
        for (game in GameType.entries) {
            assertEquals(Rules.trumps(game).toSet(), (0 until 32).filter { Rules.isTrump(it, game) }.toSet())
        }
    }

    @Test
    fun `following suit`() {
        val hand = cards("♣B ♣K ♥7 ♠8")
        assertEquals(cards("♣K"), Rules.legal(hand, card("♣9"), GameType.HEARTS))
        assertEquals(cards("♣B ♥7"), Rules.legal(hand, card("♥A"), GameType.HEARTS))
        assertEquals(cards("♣B"), Rules.legal(hand, card("♦B"), GameType.GRAND))
        assertEquals(cards("♣B ♣K"), Rules.legal(hand, card("♣9"), GameType.NULL))
        assertEquals(hand, Rules.legal(hand, card("♦9"), GameType.GRAND))
        assertEquals(hand, Rules.legal(hand, null, GameType.HEARTS))
    }

    @Test
    fun `winning a trick`() {
        assertEquals(card("♠10"), Rules.winner(cards("♠K ♠10 ♣A"), GameType.GRAND))
        assertEquals(card("♠K"), Rules.winner(cards("♠K ♠10 ♣A"), GameType.NULL))
        assertEquals(card("♦7"), Rules.winner(cards("♠A ♦7 ♠10"), GameType.DIAMONDS))
        assertEquals(card("♠B"), Rules.winner(cards("♦A ♥B ♠B"), GameType.DIAMONDS))
        assertEquals(card("♦A"), Rules.winner(cards("♦A ♠B ♥A"), GameType.NULL))
        assertEquals(card("♦7"), Rules.winner(cards("♦7 ♥A ♠A"), GameType.GRAND))
    }

    @Test
    fun `values of games`() {
        assertEquals(true to 2, Rules.matadors(cards("♣B ♠B ♦B ♥A"), GameType.HEARTS))
        assertEquals(false to 3, Rules.matadors(cards("♦B ♥A"), GameType.HEARTS))
        assertEquals(false to 4, Rules.matadors(cards("♠A ♥A"), GameType.GRAND))
        assertEquals(true to 11, Rules.matadors(Rules.trumps(GameType.CLUBS), GameType.CLUBS))
        assertEquals(48, Rules.value(GameType.GRAND, 1))
        // Clubs Ouvert with two, ISkO 2.5.8: Hand, Schneider and Schwarz, both announced, open.
        assertEquals(108, Rules.value(GameType.CLUBS, 2, 6))
        assertEquals(listOf(9, 10, 11, 12, 24), listOf(3, 2, 1, 0, 4).map { Rules.base(GameType.entries[it]) })
    }

    @Test
    fun `bids are the possible values of games`() {
        val values = (GameType.entries - GameType.NULL).flatMap { game ->
            val matadors = 1..Rules.trumps(game).size
            matadors.flatMap { count -> (0..6).map { Rules.value(game, count, it) } }
        } + listOf(23, 35, 46, 59)
        assertEquals(values.distinct().sorted().filter { it <= Rules.BIDS.last() }, Rules.BIDS)
    }

    @Test
    fun `exercises hold real cards and a solution`() {
        for (exercise in cardExercises) {
            val all = exercise.cards + exercise.table
            assertEquals(all.size, all.toSet().size)
            assertTrue(exercise.cards.containsAll(exercise.solution))
            assertTrue(exercise.solution.size < exercise.cards.size)
        }
        val hands = Exercises.run { listOf(points, valueWith, valueWithout).map { it.cards } + listOf(discard.cards) }
        assertEquals(listOf(3, 10, 10, 12), hands.map { it.toSet().size })
        assertEquals(listOf(3, 10, 10, 12), hands.map { it.size })
    }

    @Test
    fun `solutions of the card exercises`() {
        for (exercise in cardExercises) exercise.run {
            val expected = when (goal) {
                Goal.LEGAL -> Rules.legal(cards, table.first(), game)
                Goal.WINNER -> listOf(Rules.winner(cards, game))
                Goal.TRUMPS -> cards.filter { Rules.isTrump(it, game) }
                Goal.MOST_POINTS -> Rules.legal(cards, table.first(), game).let { legal ->
                    legal.filter { card -> Cards.augen(card) == legal.maxOf(Cards::augen) }
                }
            }
            assertEquals(expected.toSet(), solution)
        }
    }

    @Test
    fun `the partner takes the trick that gets the points`() {
        val partner = Exercises.feed.table.first()
        for (card in Rules.legal(Exercises.feed.cards, partner, Exercises.feed.game)) {
            assertEquals(partner, Rules.winner(Exercises.feed.table + card, Exercises.feed.game))
        }
    }

    @Test
    fun `explanations fit the card`() {
        val right = setOf(Reason.FOLLOWS, Reason.IS_TRUMP, Reason.JACK_IS_TRUMP, Reason.SOLVED)
        for (exercise in cardExercises) {
            for (card in exercise.cards) assertEquals(card in exercise.solution, exercise.reason(card) in right)
        }
        fun reasons(exercise: CardExercise) = exercise.cards.map(exercise::reason)
        assertEquals(
            listOf(Reason.LOWER, Reason.SOLVED, Reason.OTHER_SUIT),
            reasons(Exercises.winner),
        )
        assertEquals(Reason.JACK_DOES_NOT_FOLLOW, Exercises.followWithJack.reason(card("♣B")))
        assertEquals(Reason.MUST_FOLLOW, Exercises.followWithJack.reason(card("♥A")))
        assertEquals(Reason.MUST_FOLLOW_TRUMP, Exercises.grandFollow.reason(card("♦A")))
        assertEquals(Reason.BEATEN_BY_TRUMP, Exercises.grandWinner.reason(card("♥A")))
        assertEquals(List(2) { Reason.LOWER_IN_NULL }, reasons(Exercises.nullWinner) - Reason.SOLVED)
        assertEquals(Reason.MUST_FOLLOW, Exercises.nullFollow.reason(card("♣B")))
        assertEquals(Reason.FEWER_POINTS, Exercises.feed.reason(card("♠K")))
        assertEquals(Reason.MUST_FOLLOW, Exercises.feed.reason(card("♥A")))
    }

    @Test
    fun `solutions of the questions`() {
        fun check(exercise: ChoiceExercise<*>, expected: Any) {
            assertEquals(expected, exercise.solution)
            assertEquals(3, exercise.options.toSet().size)
            assertTrue(exercise.solution in exercise.options)
        }
        Exercises.run {
            check(points, points.cards.sumOf(Cards::augen))
            val (with, two) = Rules.matadors(valueWith.cards, GameType.HEARTS)
            assertTrue(with)
            assertEquals(2, two)
            check(valueWith, Rules.value(GameType.HEARTS, two))
            val (none, missing) = Rules.matadors(valueWithout.cards, GameType.SPADES)
            assertFalse(none)
            assertEquals(2, missing)
            check(valueWithout, Rules.value(GameType.SPADES, missing))
            check(level, if (checkNotNull(level.points) >= Rules.SCHNEIDER) Win.SCHNEIDER else Win.SIMPLE)
            val steps = if (checkNotNull(levelValue.points) >= Rules.SCHNEIDER) 1 else 0
            check(levelValue, Rules.value(GameType.HEARTS, 1, steps))
            check(split, if (checkNotNull(split.points) >= Rules.DECLARER_WINS) Party.DECLARER else Party.DEFENDERS)
            check(pubScore, Rules.score(LOST_VALUE, won = false, seegerFabian = false))
            check(leagueScore, Rules.score(LOST_VALUE, won = false, seegerFabian = true))
        }
        assertEquals(Seat.MIDDLEHAND to Seat.FOREHAND, Rules.bidders(emptySet()))
        val next = Rules.bidders(setOf(Seat.FOREHAND))
        assertEquals(Seat.REARHAND to Seat.MIDDLEHAND, next)
        check(Exercises.bidding, checkNotNull(next).first)
        assertNull(Rules.bidders(setOf(Seat.FOREHAND, Seat.REARHAND)))
    }

    @Test
    fun `120 card points in the deck`() {
        assertEquals(120, (0 until 32).sumOf(Cards::augen))
        assertEquals(30, 120 - Rules.SCHNEIDER)
    }
}
