// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.tutorial

import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.engine.GameType

/** The few rules the lessons need (International Skat Order, ISkO). */
internal object Rules {
    const val DECLARER_WINS = 61
    const val SCHNEIDER = 90

    /** Ranks from the highest to the lowest outside Null, jacks apart. */
    val ORDER = listOf(Cards.ACE, Cards.TEN, Cards.KING, Cards.QUEEN, Cards.NINE, Cards.EIGHT, Cards.SEVEN)

    /** The same in a Null game, where jacks are cards of their suit. */
    val NULL_ORDER = (Cards.ACE downTo Cards.JACK) + (Cards.TEN downTo Cards.SEVEN)

    /** Bids up to the value of a plain Grand with one. */
    val BIDS = listOf(18, 20, 22, 23, 24, 27, 30, 33, 35, 36, 40, 44, 45, 46, 48)

    fun isTrump(card: Int, game: GameType) =
        game != GameType.NULL && (Cards.rank(card) == Cards.JACK || Cards.suit(card) == game.suit)

    /** All trumps, the highest first. */
    fun trumps(game: GameType): List<Int> {
        if (game == GameType.NULL) return emptyList()
        val suit = game.suit
        val jacks = (0 until 4).map { Cards.of(it, Cards.JACK) }
        return if (suit == null) jacks else jacks + ORDER.map { Cards.of(suit, it) }
    }

    /** Whether [card] answers the led card as the rules demand. */
    fun follows(card: Int, led: Int, game: GameType) =
        if (isTrump(led, game)) isTrump(card, game)
        else !isTrump(card, game) && Cards.suit(card) == Cards.suit(led)

    fun legal(hand: List<Int>, led: Int?, game: GameType): List<Int> {
        if (led == null) return hand
        return hand.filter { follows(it, led, game) }.ifEmpty { hand }
    }

    /** The winning card of a trick whose first card was led. */
    fun winner(trick: List<Int>, game: GameType): Int = trick.reduce { best, card ->
        val beats = when {
            isTrump(card, game) && isTrump(best, game) -> trumps(game).run { indexOf(card) < indexOf(best) }
            isTrump(card, game) -> true
            isTrump(best, game) || Cards.suit(card) != Cards.suit(best) -> false
            else -> (if (game == GameType.NULL) NULL_ORDER else ORDER).run {
                indexOf(Cards.rank(card)) < indexOf(Cards.rank(best))
            }
        }
        if (beats) card else best
    }

    fun base(game: GameType) = when (game) {
        GameType.DIAMONDS -> 9
        GameType.HEARTS -> 10
        GameType.SPADES -> 11
        GameType.CLUBS -> 12
        GameType.GRAND -> 24
        GameType.NULL -> 23
    }

    /** Number of matadors among the declarer's [cards], and whether the declarer plays "with" them. */
    fun matadors(cards: Collection<Int>, game: GameType): Pair<Boolean, Int> {
        val held = trumps(game).map { it in cards }
        return held.first() to held.takeWhile { it == held.first() }.size
    }

    /** Value of a suit game or Grand; [steps] counts Hand, Schneider and so on. */
    fun value(game: GameType, matadors: Int, steps: Int = 0) = base(game) * (matadors + 1 + steps)

    /** What the declarer gets on the score sheet. */
    fun score(value: Int, won: Boolean, seegerFabian: Boolean): Int {
        val points = if (won) value else -2 * value
        val bonus = if (won) 50 else -50
        return if (seegerFabian) points + bonus else points
    }

    /** Who names the next number to whom; `null` once the bidding is over. */
    fun bidders(passed: Set<Seat>): Pair<Seat, Seat>? = when {
        passed.size >= 2 -> null
        Seat.FOREHAND in passed -> Seat.REARHAND to Seat.MIDDLEHAND
        Seat.MIDDLEHAND in passed -> Seat.REARHAND to Seat.FOREHAND
        Seat.REARHAND in passed -> null
        else -> Seat.MIDDLEHAND to Seat.FOREHAND
    }
}

/** Seats from the dealer's left. */
internal enum class Seat { FOREHAND, MIDDLEHAND, REARHAND }

internal enum class Party { DECLARER, DEFENDERS, NOBODY }

internal enum class Win { SIMPLE, SCHNEIDER, SCHWARZ }

/** What to tap in a [CardExercise]. */
internal enum class Goal { LEGAL, WINNER, TRUMPS, MOST_POINTS }

/** Why a tapped card is right or wrong. */
internal enum class Reason {
    /** Right; [SOLVED] where one card is the whole solution. */
    FOLLOWS, IS_TRUMP, JACK_IS_TRUMP, SOLVED,

    /** Wrong. */
    MUST_FOLLOW, MUST_FOLLOW_TRUMP, JACK_DOES_NOT_FOLLOW, LOWER, LOWER_IN_NULL, OTHER_SUIT, BEATEN_BY_TRUMP, NO_TRUMP,
    FEWER_POINTS,
}

internal sealed interface Exercise

/**
 * Tap every card of [solution] among [cards]. [table] is the trick so far;
 * for [Goal.WINNER] the trick is [cards] itself.
 */
internal class CardExercise(
    val goal: Goal,
    val game: GameType,
    val cards: List<Int>,
    val solution: Set<Int>,
    val table: List<Int> = emptyList(),
) : Exercise {
    fun reason(card: Int): Reason {
        val right = card in solution
        val jack = Cards.rank(card) == Cards.JACK
        return when (goal) {
            Goal.LEGAL -> if (right) Reason.FOLLOWS else mustFollow(card)
            Goal.MOST_POINTS -> when {
                right -> Reason.SOLVED
                card in Rules.legal(cards, table.first(), game) -> Reason.FEWER_POINTS
                else -> mustFollow(card)
            }
            Goal.TRUMPS -> when {
                !right -> Reason.NO_TRUMP
                jack -> Reason.JACK_IS_TRUMP
                else -> Reason.IS_TRUMP
            }
            Goal.WINNER -> {
                val trumped = Rules.isTrump(solution.single(), game) && !Rules.isTrump(cards.first(), game)
                when {
                    right -> Reason.SOLVED
                    trumped -> Reason.BEATEN_BY_TRUMP
                    !Rules.follows(card, cards.first(), game) -> Reason.OTHER_SUIT
                    game == GameType.NULL -> Reason.LOWER_IN_NULL
                    else -> Reason.LOWER
                }
            }
        }
    }

    private fun mustFollow(card: Int) = when {
        Rules.isTrump(table.first(), game) -> Reason.MUST_FOLLOW_TRUMP
        Rules.isTrump(card, game) && Cards.suit(card) == Cards.suit(table.first()) -> Reason.JACK_DOES_NOT_FOLLOW
        else -> Reason.MUST_FOLLOW
    }
}

/** One of three answers; [cards] and the declarer's card [points] are only shown. */
internal class ChoiceExercise<T>(
    val options: List<T>,
    val solution: T,
    val cards: List<Int> = emptyList(),
    val points: Int? = null,
) : Exercise

/** Put any two of [cards] away. */
internal class DiscardExercise(val cards: List<Int>) : Exercise

internal object Exercises {
    private const val CLUBS = 0
    private const val SPADES = 1
    private const val HEARTS = 2
    private const val DIAMONDS = 3

    private fun cards(suit: Int, vararg ranks: Int) = ranks.map { Cards.of(suit, it) }
    private fun jacks(vararg suits: Int) = suits.map { Cards.of(it, Cards.JACK) }

    val points = ChoiceExercise(listOf(21, 24, 25), 24, cards(HEARTS, Cards.ACE, Cards.TEN, Cards.QUEEN))

    val follow = CardExercise(
        Goal.LEGAL,
        GameType.GRAND,
        cards(HEARTS, Cards.TEN, Cards.EIGHT) + cards(CLUBS, Cards.ACE) + cards(SPADES, Cards.QUEEN) +
            cards(DIAMONDS, Cards.TEN, Cards.SEVEN),
        cards(HEARTS, Cards.TEN, Cards.EIGHT).toSet(),
        cards(HEARTS, Cards.KING),
    )

    val winner = CardExercise(
        Goal.WINNER,
        GameType.GRAND,
        cards(SPADES, Cards.KING, Cards.TEN) + cards(CLUBS, Cards.ACE),
        cards(SPADES, Cards.TEN).toSet(),
    )

    val trumps = CardExercise(
        Goal.TRUMPS,
        GameType.HEARTS,
        jacks(CLUBS) + cards(SPADES, Cards.ACE) + cards(HEARTS, Cards.ACE) + cards(CLUBS, Cards.TEN) +
            jacks(DIAMONDS) + cards(HEARTS, Cards.NINE) + cards(DIAMONDS, Cards.KING),
        (jacks(CLUBS, DIAMONDS) + cards(HEARTS, Cards.ACE, Cards.NINE)).toSet(),
    )

    val followWithJack = CardExercise(
        Goal.LEGAL,
        GameType.HEARTS,
        jacks(CLUBS) + cards(HEARTS, Cards.ACE) + cards(CLUBS, Cards.KING, Cards.SEVEN) + cards(SPADES, Cards.TEN) +
            cards(DIAMONDS, Cards.EIGHT),
        cards(CLUBS, Cards.KING, Cards.SEVEN).toSet(),
        cards(CLUBS, Cards.NINE),
    )

    val ruff = CardExercise(
        Goal.WINNER,
        GameType.HEARTS,
        cards(SPADES, Cards.ACE, Cards.TEN) + cards(HEARTS, Cards.SEVEN),
        cards(HEARTS, Cards.SEVEN).toSet(),
    )

    val grandWinner = CardExercise(
        Goal.WINNER,
        GameType.GRAND,
        cards(SPADES, Cards.ACE) + jacks(DIAMONDS) + cards(HEARTS, Cards.ACE),
        jacks(DIAMONDS).toSet(),
    )

    val grandFollow = CardExercise(
        Goal.LEGAL,
        GameType.GRAND,
        jacks(HEARTS) + cards(CLUBS, Cards.TEN) + cards(HEARTS, Cards.ACE) + cards(SPADES, Cards.NINE) +
            cards(DIAMONDS, Cards.ACE, Cards.SEVEN),
        jacks(HEARTS).toSet(),
        jacks(DIAMONDS),
    )

    val nullWinner = CardExercise(
        Goal.WINNER,
        GameType.NULL,
        cards(DIAMONDS, Cards.TEN, Cards.JACK, Cards.NINE),
        jacks(DIAMONDS).toSet(),
    )

    val nullFollow = CardExercise(
        Goal.LEGAL,
        GameType.NULL,
        cards(CLUBS, Cards.JACK, Cards.EIGHT) + cards(HEARTS, Cards.NINE) + cards(SPADES, Cards.JACK, Cards.SEVEN) +
            cards(DIAMONDS, Cards.KING),
        cards(SPADES, Cards.JACK, Cards.SEVEN).toSet(),
        cards(SPADES, Cards.EIGHT),
    )

    /** Middlehand called 18 and 20; forehand held 18 and passed at 20. */
    val bidding = ChoiceExercise(Seat.entries.toList(), Seat.REARHAND)

    val valueWith = ChoiceExercise(
        listOf(20, 30, 40),
        30,
        jacks(CLUBS, SPADES, DIAMONDS) + cards(HEARTS, Cards.ACE, Cards.TEN, Cards.EIGHT) +
            cards(CLUBS, Cards.ACE, Cards.NINE) + cards(SPADES, Cards.KING) + cards(DIAMONDS, Cards.SEVEN),
    )

    val valueWithout = ChoiceExercise(
        listOf(22, 33, 44),
        33,
        jacks(HEARTS, DIAMONDS) + cards(SPADES, Cards.ACE, Cards.KING, Cards.QUEEN, Cards.NINE) +
            cards(HEARTS, Cards.ACE, Cards.TEN) + cards(CLUBS, Cards.EIGHT) + cards(DIAMONDS, Cards.ACE),
    )

    val discard = DiscardExercise(
        jacks(CLUBS, HEARTS) + cards(CLUBS, Cards.ACE, Cards.TEN, Cards.QUEEN, Cards.EIGHT, Cards.SEVEN) +
            cards(HEARTS, Cards.ACE, Cards.NINE) + cards(SPADES, Cards.TEN) + cards(DIAMONDS, Cards.KING, Cards.SEVEN),
    )

    /** The defenders have two tricks. */
    val level = ChoiceExercise(Win.entries.toList(), Win.SCHNEIDER, points = 92)

    /** Hearts with one, won without an announcement. */
    val levelValue = ChoiceExercise(listOf(20, 30, 40), 30, points = 95)

    val split = ChoiceExercise(Party.entries.toList(), Party.DEFENDERS, points = 60)

    /** The partner led the ace, the declarer followed, the player is last. */
    val feed = CardExercise(
        Goal.MOST_POINTS,
        GameType.HEARTS,
        cards(HEARTS, Cards.ACE) + cards(SPADES, Cards.TEN, Cards.KING, Cards.EIGHT) + cards(DIAMONDS, Cards.ACE),
        cards(SPADES, Cards.TEN).toSet(),
        cards(SPADES, Cards.ACE, Cards.NINE),
    )

    /** A lost game of 20 points. */
    const val LOST_VALUE = 20
    val pubScore = ChoiceExercise(listOf(-20, -40, -90), -40)
    val leagueScore = ChoiceExercise(listOf(-40, -70, -90), -90)
}
