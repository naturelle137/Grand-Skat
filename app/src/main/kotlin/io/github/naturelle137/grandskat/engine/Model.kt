// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The JSON of `engine/src/view.rs` and `session.rs`; the meaning of each field
 * is documented there. Players: 0 human, 1 left, 2 right. Cards: suit * 8 +
 * rank, see [Cards].
 */

@Serializable
enum class Mode {
    @SerialName("classic") CLASSIC,
    @SerialName("mephisto") MEPHISTO,
    @SerialName("god") GOD,
}

@Serializable
enum class Level {
    @SerialName("rookie") ROOKIE,
    @SerialName("easy") EASY,
    @SerialName("medium") MEDIUM,
    @SerialName("strong") STRONG,
}

@Serializable
enum class Scoring {
    @SerialName("seegerFabian") SEEGER_FABIAN,
    @SerialName("pub") PUB,
}

@Serializable
data class Config(
    val mode: Mode = Mode.CLASSIC,
    val level: Level = Level.EASY,
    val scoring: Scoring = Scoring.SEEGER_FABIAN,
    val kontra: Boolean = true,
    val bock: Boolean = false,
    /** 0: no end. */
    val games: Int = 0,
)

@Serializable
enum class Phase {
    @SerialName("bidding") BIDDING,
    @SerialName("skat") SKAT,
    @SerialName("discard") DISCARD,
    @SerialName("announce") ANNOUNCE,
    @SerialName("play") PLAY,
    @SerialName("finished") FINISHED,
    @SerialName("passedOut") PASSED_OUT;

    val isOver get() = this == FINISHED || this == PASSED_OUT
}

@Serializable
enum class GameType(val key: String) {
    @SerialName("clubs") CLUBS("clubs"),
    @SerialName("spades") SPADES("spades"),
    @SerialName("hearts") HEARTS("hearts"),
    @SerialName("diamonds") DIAMONDS("diamonds"),
    @SerialName("grand") GRAND("grand"),
    @SerialName("null") NULL("null");

    /** Trump suit as in [Cards.suit], `null` for Grand and Null. */
    val suit get() = ordinal.takeIf { it < 4 }
}

@Serializable
data class Played(val player: Int, val card: Int)

@Serializable
data class Contract(
    val game: GameType,
    val hand: Boolean,
    val schneider: Boolean,
    val schwarz: Boolean,
    val ouvert: Boolean,
)

@Serializable
data class Legal(
    val cards: List<Int>,
    val bid: Int?,
    val hold: Int?,
    val pass: Boolean,
    val skat: Boolean,
    val discard: Boolean,
    val announce: List<String>,
    val kontra: Boolean,
    val kontraQuestion: Boolean,
    val reQuestion: Boolean,
)

@Serializable
enum class StepLevel {
    @SerialName("game") GAME,
    @SerialName("hand") HAND,
    @SerialName("schneider") SCHNEIDER,
    @SerialName("schneiderAnnounced") SCHNEIDER_ANNOUNCED,
    @SerialName("schwarz") SCHWARZ,
    @SerialName("schwarzAnnounced") SCHWARZ_ANNOUNCED,
    @SerialName("ouvert") OUVERT,
}

@Serializable
data class Step(val level: StepLevel, val count: Int)

@Serializable
enum class BockTrigger {
    @SerialName("split") SPLIT,
    @SerialName("kontra") KONTRA,
    @SerialName("re") RE,
    @SerialName("grandHand") GRAND_HAND,
}

@Serializable
data class Result(
    val won: Boolean,
    val overbid: Boolean,
    val augen: Int,
    val schneider: Boolean,
    val schwarz: Boolean,
    val with: Boolean?,
    val matadors: Int,
    val steps: List<Step>,
    val base: Int?,
    val value: Int,
    val scored: Int,
    val kontra: Int,
    val bock: Boolean,
    val bockTrigger: BockTrigger?,
)

@Serializable
data class Record(
    val number: Int,
    val declarer: Int?,
    /** A [GameType.key], empty if everybody passed. */
    val game: String,
    val hand: Boolean,
    val ouvert: Boolean,
    val won: Boolean,
    val kontra: Int,
    val bock: Boolean,
    val points: List<Int>,
    val totals: List<Int>,
) {
    val type get() = GameType.entries.find { it.key == game }
}

@Serializable
data class TableView(
    val version: Int,
    val config: Config,
    val number: Int,
    val phase: Phase,
    val over: Boolean,
    val dealer: Int,
    val current: Int?,
    val hand: List<Int>,
    val legal: Legal,
    val handSizes: List<Int>,
    val bid: Int,
    val calls: List<Int?>,
    val declarer: Int?,
    val handGame: Boolean?,
    val contract: Contract?,
    val kontra: Int,
    val kontraBy: Int?,
    val trick: List<Played>,
    val lastTrick: List<Played>,
    val lastWinner: Int?,
    val tricks: List<Int>,
    val open: List<List<Int>?>,
    val skat: List<Int>?,
    val result: Result?,
    val totals: List<Int>,
    val bock: Boolean,
    val bockLeft: Int,
)

@Serializable
enum class EventKind {
    @SerialName("bid") BID,
    @SerialName("hold") HOLD,
    @SerialName("pass") PASS,
    @SerialName("won") WON,
    @SerialName("passedOut") PASSED_OUT,
    @SerialName("hand") HAND,
    @SerialName("take") TAKE,
    @SerialName("discard") DISCARD,
    @SerialName("announce") ANNOUNCE,
    @SerialName("kontra") KONTRA,
    @SerialName("noKontra") NO_KONTRA,
    @SerialName("re") RE,
    @SerialName("noRe") NO_RE,
    @SerialName("reveal") REVEAL,
    @SerialName("card") CARD,
    @SerialName("trick") TRICK,
    @SerialName("finish") FINISH,
}

@Serializable
data class TableEvent(
    val kind: EventKind,
    val player: Int?,
    val value: Int,
    val cards: List<Int>,
)

@Serializable
data class Outcome(val events: List<TableEvent>, val error: String?)

const val HUMAN = 0
const val LEFT = 1
const val RIGHT = 2

/** Numbering of the 32 cards. */
object Cards {
    const val SEVEN = 0
    const val EIGHT = 1
    const val NINE = 2
    const val TEN = 3
    const val JACK = 4
    const val QUEEN = 5
    const val KING = 6
    const val ACE = 7

    /** 0 clubs, 1 spades, 2 hearts, 3 diamonds. */
    fun suit(card: Int) = card / 8
    fun rank(card: Int) = card % 8
    fun of(suit: Int, rank: Int) = suit * 8 + rank

    /** Card points. */
    fun augen(card: Int) = when (rank(card)) {
        ACE -> 11
        TEN -> 10
        KING -> 4
        QUEEN -> 3
        JACK -> 2
        else -> 0
    }

    /**
     * The order in which a player holds the cards for [game]: trumps first,
     * then the suits by turns black and red. Before the announcement (`null`)
     * jacks lead as in a Grand.
     */
    fun sorted(cards: Collection<Int>, game: GameType?): List<Int> {
        if (game == GameType.NULL) {
            return cards.sortedWith(compareBy({ SUITS.indexOf(suit(it)) }, { -rank(it) }))
        }
        val trump = game?.suit
        val suits = if (trump == null) SUITS else rotateTo(trump)
        return cards.sortedWith(
            compareBy(
                { if (rank(it) == JACK) 0 else 1 + suits.indexOf(suit(it)) },
                { if (rank(it) == JACK) suit(it) else -STRENGTH[rank(it)] },
            ),
        )
    }

    private val SUITS = listOf(0, 2, 1, 3)

    /** Strength outside Null by rank: 7 8 9 D K 10 A. */
    private val STRENGTH = intArrayOf(0, 1, 2, 5, 0, 3, 4, 6)

    private fun rotateTo(first: Int): List<Int> {
        val at = SUITS.indexOf(first)
        return List(4) { SUITS[(at + it) % 4] }
    }
}
