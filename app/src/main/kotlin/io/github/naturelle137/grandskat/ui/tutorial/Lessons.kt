// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.tutorial

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.ui.Bitter
import io.github.naturelle137.grandskat.ui.CARD_ASPECT
import io.github.naturelle137.grandskat.ui.CardBack
import io.github.naturelle137.grandskat.ui.CardFace
import io.github.naturelle137.grandskat.ui.Heading
import io.github.naturelle137.grandskat.ui.LocalDeck
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.SkatButton
import io.github.naturelle137.grandskat.ui.SmallText
import io.github.naturelle137.grandskat.ui.cardName
import io.github.naturelle137.grandskat.ui.gameName
import io.github.naturelle137.grandskat.ui.rankName
import io.github.naturelle137.grandskat.ui.suitName
import kotlin.math.min

/** One page: [text] on the left, [side] on the right. */
internal class Lesson(@StringRes val title: Int, val side: Side, val text: @Composable () -> Unit)

internal sealed interface Side {
    /** One exercise after the other. */
    class Tasks(vararg tasks: Task) : Side {
        val list = tasks.toList()
    }

    class Picture(val content: @Composable (onPlay: () -> Unit, onBack: () -> Unit) -> Unit) : Side
}

/** An exercise with its words. */
internal sealed interface Task

internal class CardTask(
    val exercise: CardExercise,
    val question: @Composable () -> String,
    val done: @Composable () -> String,
) : Task

internal class ChoiceTask<T>(
    val exercise: ChoiceExercise<T>,
    val question: @Composable () -> String,
    val label: @Composable (T) -> String,
    val answer: @Composable (T) -> String,
    /** Shown above the answers. */
    val picture: @Composable () -> Unit = {},
) : Task

internal class DiscardTask(val exercise: DiscardExercise) : Task

private const val CLUBS = 0
private const val SPADES = 1
private const val HEARTS = 2
private const val DIAMONDS = 3

private val clubsJack = Cards.of(CLUBS, Cards.JACK)
private val spadesJack = Cards.of(SPADES, Cards.JACK)
private val heartsJack = Cards.of(HEARTS, Cards.JACK)

/** The four jacks in the words of the chosen deck. */
@Composable
internal fun jacks() =
    stringResource(if (LocalDeck.current == Deck.GERMAN) R.string.tut_jacks_german else R.string.tut_jacks)

@Composable
private fun text(@StringRes id: Int, vararg args: Any) = stringResource(id, *args)

private fun signed(points: Int) = if (points < 0) "−${-points}" else "$points"

@Composable
private fun seatName(seat: Seat) = text(
    when (seat) {
        Seat.FOREHAND -> R.string.tut_forehand
        Seat.MIDDLEHAND -> R.string.tut_middlehand
        Seat.REARHAND -> R.string.tut_rearhand
    },
)

internal val lessons = listOf(
    Lesson(R.string.tut_aim, Side.Picture { _, _ -> Round() }) {
        Para(R.string.tut_aim_1)
        Para(R.string.tut_aim_2)
        Para(R.string.tut_aim_3)
        Para(R.string.tut_aim_4)
        Para(R.string.tut_aim_5)
    },
    Lesson(
        R.string.tut_cards,
        Side.Tasks(
            ChoiceTask(
                Exercises.points,
                { text(R.string.tut_cards_q) },
                { "$it" },
                {
                    when (it) {
                        21 -> text(R.string.tut_cards_21)
                        24 -> text(R.string.tut_cards_24)
                        else -> text(R.string.tut_cards_25)
                    }
                },
            ),
        ),
    ) {
        Para(R.string.tut_cards_1, suitName(CLUBS), suitName(SPADES), suitName(HEARTS), suitName(DIAMONDS))
        val german = LocalDeck.current == Deck.GERMAN
        Para(if (german) R.string.tut_cards_letters_german else R.string.tut_cards_letters)
        Para(R.string.tut_cards_2)
        val clubs = (Cards.SEVEN..Cards.ACE).map { Cards.of(CLUBS, it) }
            .sortedWith(compareBy({ -Cards.augen(it) }, { -it }))
        Strip(clubs, clubs.map { "${Cards.augen(it)}" })
        Para(R.string.tut_cards_3)
    },
    Lesson(
        R.string.tut_tricks,
        Side.Tasks(
            CardTask(
                Exercises.follow,
                { text(R.string.tut_follow_q, cardName(Exercises.follow.table.first())) },
                { text(R.string.tut_follow_done, suitName(HEARTS)) },
            ),
            CardTask(
                Exercises.winner,
                { text(R.string.tut_winner_q) },
                { text(R.string.tut_winner_done, cardName(Exercises.winner.cards.last())) },
            ),
        ),
    ) {
        Para(R.string.tut_tricks_1)
        Para(R.string.tut_tricks_2, suitName(HEARTS))
        Para(R.string.tut_tricks_3, rankName(Cards.ACE))
        Strip(Rules.ORDER.map { Cards.of(HEARTS, it) })
        Para(R.string.tut_tricks_4)
        Para(R.string.tut_tricks_5, rankName(Cards.JACK), jacks())
    },
    Lesson(
        R.string.tut_trumps,
        Side.Tasks(
            CardTask(
                Exercises.trumps,
                { text(R.string.tut_trumps_q, suitName(HEARTS)) },
                { text(R.string.tut_trumps_done, jacks(), suitName(HEARTS)) },
            ),
            CardTask(
                Exercises.followWithJack,
                { text(R.string.tut_jack_q, suitName(HEARTS), cardName(Exercises.followWithJack.table.first())) },
                { text(R.string.tut_jack_done, cardName(clubsJack), suitName(CLUBS)) },
            ),
            CardTask(
                Exercises.ruff,
                { text(R.string.tut_ruff_q, suitName(HEARTS)) },
                { text(R.string.tut_ruff_done, rankName(Cards.ACE)) },
            ),
        ),
    ) {
        Para(R.string.tut_trumps_1)
        Para(R.string.tut_trumps_2, jacks(), suitName(CLUBS), suitName(SPADES), suitName(HEARTS), suitName(DIAMONDS))
        Para(R.string.tut_trumps_3, suitName(HEARTS))
        Fan(Rules.trumps(GameType.HEARTS))
        Para(R.string.tut_trumps_4)
        Para(R.string.tut_trumps_5)
    },
    Lesson(
        R.string.tut_grand,
        Side.Tasks(
            CardTask(
                Exercises.grandWinner,
                { text(R.string.tut_grand_winner_q) },
                {
                    val jack = Exercises.grandWinner.solution.single()
                    text(R.string.tut_grand_winner_done, cardName(jack), rankName(Cards.ACE))
                },
            ),
            CardTask(
                Exercises.grandFollow,
                { text(R.string.tut_grand_follow_q, cardName(Exercises.grandFollow.table.first())) },
                { text(R.string.tut_grand_follow_done, cardName(heartsJack)) },
            ),
        ),
    ) {
        Para(R.string.tut_grand_1, jacks())
        Strip(Rules.trumps(GameType.GRAND))
        Para(R.string.tut_grand_2, rankName(Cards.ACE), rankName(Cards.QUEEN))
        Para(R.string.tut_grand_3, jacks())
        Para(R.string.tut_grand_4)
    },
    Lesson(
        R.string.tut_null,
        Side.Tasks(
            CardTask(
                Exercises.nullWinner,
                { text(R.string.tut_null_winner_q) },
                { text(R.string.tut_null_winner_done, cardName(Exercises.nullWinner.solution.single())) },
            ),
            CardTask(
                Exercises.nullFollow,
                { text(R.string.tut_null_follow_q, cardName(Exercises.nullFollow.table.first())) },
                { text(R.string.tut_null_follow_done, cardName(spadesJack), suitName(SPADES)) },
            ),
        ),
    ) {
        Para(R.string.tut_null_1)
        Para(R.string.tut_null_2, jacks())
        Para(R.string.tut_null_3)
        Strip(Rules.NULL_ORDER.map { Cards.of(DIAMONDS, it) })
        Para(R.string.tut_null_4)
    },
    Lesson(
        R.string.tut_bidding,
        Side.Tasks(
            ChoiceTask(
                Exercises.bidding,
                { text(R.string.tut_bidding_q) },
                { seatName(it) },
                {
                    when (it) {
                        Seat.FOREHAND -> text(R.string.tut_bidding_fore)
                        Seat.MIDDLEHAND -> text(R.string.tut_bidding_middle)
                        Seat.REARHAND -> text(R.string.tut_bidding_rear)
                    }
                },
                {
                    val middle = seatName(Seat.MIDDLEHAND)
                    val fore = seatName(Seat.FOREHAND)
                    Cells(
                        middle to "18",
                        fore to text(R.string.tut_bidding_yes),
                        middle to "20",
                        fore to text(R.string.tut_bidding_pass),
                    )
                },
            ),
        ),
    ) {
        Para(R.string.tut_bidding_1)
        Para(R.string.tut_bidding_2)
        Para(R.string.tut_bidding_3)
        Numbered(1, text(R.string.tut_bidding_duel))
        Numbered(2, text(R.string.tut_bidding_duel_2))
        Para(R.string.tut_bidding_4, Rules.BIDS.take(7).joinToString())
        Para(R.string.tut_bidding_5)
    },
    Lesson(
        R.string.tut_value,
        Side.Tasks(
            ChoiceTask(
                Exercises.valueWith,
                { text(R.string.tut_value_q, suitName(HEARTS)) },
                { "$it" },
                {
                    when (it) {
                        20 -> text(R.string.tut_value_with_20)
                        30 -> text(R.string.tut_value_with_30)
                        else -> text(R.string.tut_value_with_40, cardName(heartsJack))
                    }
                },
            ),
            ChoiceTask(
                Exercises.valueWithout,
                { text(R.string.tut_value_q, suitName(SPADES)) },
                { "$it" },
                {
                    when (it) {
                        22 -> text(R.string.tut_value_without_22)
                        33 -> text(R.string.tut_value_without_33)
                        else -> text(R.string.tut_value_without_44, cardName(clubsJack), cardName(spadesJack))
                    }
                },
            ),
        ),
    ) {
        Para(R.string.tut_value_1)
        BaseValues()
        Para(R.string.tut_value_2, cardName(clubsJack))
        Para(R.string.tut_value_3)
        Para(R.string.tut_value_4, suitName(HEARTS))
        Para(R.string.tut_value_5)
        Para(R.string.tut_value_6)
    },
    Lesson(R.string.tut_discard, Side.Tasks(DiscardTask(Exercises.discard))) {
        Para(R.string.tut_discard_1)
        Para(R.string.tut_discard_2)
        Para(R.string.tut_discard_3)
        Para(R.string.tut_discard_4)
        Para(R.string.tut_discard_5)
    },
    Lesson(
        R.string.tut_level,
        Side.Tasks(
            ChoiceTask(
                Exercises.level,
                { text(R.string.tut_level_q) },
                {
                    when (it) {
                        Win.SIMPLE -> text(R.string.tut_level_simple)
                        Win.SCHNEIDER -> text(R.string.tut_level_schneider)
                        Win.SCHWARZ -> text(R.string.tut_level_schwarz)
                    }
                },
                {
                    when (it) {
                        Win.SIMPLE -> text(R.string.tut_level_simple_a)
                        Win.SCHNEIDER -> text(R.string.tut_level_schneider_a)
                        Win.SCHWARZ -> text(R.string.tut_level_schwarz_a)
                    }
                },
            ),
            ChoiceTask(
                Exercises.levelValue,
                { text(R.string.tut_level_value_q, suitName(HEARTS)) },
                { "$it" },
                {
                    when (it) {
                        20 -> text(R.string.tut_level_value_20)
                        30 -> text(R.string.tut_level_value_30)
                        else -> text(R.string.tut_level_value_40)
                    }
                },
            ),
        ),
    ) {
        Para(R.string.tut_level_1)
        Para(R.string.tut_level_2)
        Para(R.string.tut_level_3)
        Para(R.string.tut_level_4)
        Para(R.string.tut_level_5)
    },
    Lesson(
        R.string.tut_defence,
        Side.Tasks(
            ChoiceTask(
                Exercises.split,
                { text(R.string.tut_split_q) },
                {
                    when (it) {
                        Party.DECLARER -> text(R.string.tut_declarer)
                        Party.DEFENDERS -> text(R.string.tut_defenders)
                        Party.NOBODY -> text(R.string.tut_nobody)
                    }
                },
                {
                    when (it) {
                        Party.DECLARER -> text(R.string.tut_split_declarer)
                        Party.DEFENDERS -> text(R.string.tut_split_defenders)
                        Party.NOBODY -> text(R.string.tut_split_nobody)
                    }
                },
            ),
            CardTask(
                Exercises.feed,
                { text(R.string.tut_feed_q, suitName(HEARTS), cardName(Exercises.feed.table.first())) },
                { text(R.string.tut_feed_done, cardName(Exercises.feed.solution.single())) },
            ),
        ),
    ) {
        Para(R.string.tut_defence_1)
        Para(R.string.tut_defence_2)
        Para(R.string.tut_defence_3)
        Para(R.string.tut_defence_4)
        Para(R.string.tut_defence_5)
    },
    Lesson(
        R.string.tut_score,
        Side.Tasks(
            ChoiceTask(
                Exercises.pubScore,
                { text(R.string.tut_pub_q, Exercises.LOST_VALUE) },
                { signed(it) },
                {
                    when (it) {
                        -20 -> text(R.string.tut_pub_20)
                        -40 -> text(R.string.tut_pub_40)
                        else -> text(R.string.tut_pub_90)
                    }
                },
            ),
            ChoiceTask(
                Exercises.leagueScore,
                { text(R.string.tut_league_q, Exercises.LOST_VALUE) },
                { signed(it) },
                {
                    when (it) {
                        -40 -> text(R.string.tut_league_40)
                        -70 -> text(R.string.tut_league_70)
                        else -> text(R.string.tut_league_90)
                    }
                },
            ),
        ),
    ) {
        Para(R.string.tut_score_1)
        Para(R.string.tut_score_2)
        Para(R.string.tut_score_3)
        Para(R.string.tut_score_4)
        Para(R.string.tut_score_5)
    },
    Lesson(R.string.tut_ready, Side.Picture { onPlay, onBack -> Start(onPlay, onBack) }) {
        Para(R.string.tut_ready_1)
        Numbered(1, text(R.string.tut_ready_2))
        Numbered(2, text(R.string.tut_ready_3, jacks()))
        Numbered(3, text(R.string.tut_ready_4))
        Numbered(4, text(R.string.tut_ready_5))
        Para(R.string.tut_ready_6)
    },
)

/** [text] with the parts between asterisks in bold gold. */
@Composable
internal fun rememberMarked(text: String): AnnotatedString = remember(text) {
    buildAnnotatedString {
        text.split('*').forEachIndexed { i, part ->
            if (i % 2 == 0) append(part)
            else withStyle(SpanStyle(Palette.gold, fontWeight = FontWeight.Bold)) { append(part) }
        }
    }
}

@Composable
private fun Para(@StringRes id: Int, vararg args: Any) = Text(rememberMarked(stringResource(id, *args)))

@Composable
private fun Numbered(number: Int, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val size = if (LocalMetrics.current.tablet) 28.dp else 20.dp
    Box(Modifier.size(size).background(Palette.gold, CircleShape), Alignment.Center) {
        SmallText("$number", color = Palette.night)
    }
    Text(rememberMarked(text), Modifier.weight(1f))
}

/** Cards in the text, each with a label below. */
@Composable
private fun Strip(cards: List<Int>, labels: List<String> = emptyList()) {
    val height = if (LocalMetrics.current.tablet) 92.dp else 64.dp
    CardGrid(cards, Modifier.fillMaxWidth(), labels, height, rows = 1) { CardFace(it, Modifier.fillMaxSize()) }
}

@Composable
private fun Fan(cards: List<Int>) =
    CardFan(cards, Modifier.fillMaxWidth(), if (LocalMetrics.current.tablet) 110.dp else 70.dp)

@Composable
private fun BaseValues() {
    val games = listOf(GameType.DIAMONDS, GameType.HEARTS, GameType.SPADES, GameType.CLUBS, GameType.GRAND)
    // Five names do not fit side by side on a phone.
    val rows = if (LocalMetrics.current.tablet) listOf(games) else games.chunked(3)
    for (row in rows) Cells(*row.map { gameName(it) to "${Rules.base(it)}" }.toTypedArray())
}

/** Names and what belongs to them, in a row. */
@Composable
private fun Cells(vararg cells: Pair<String, String>) {
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        for ((name, value) in cells) {
            Column(
                Modifier
                    .weight(1f)
                    .background(Palette.night, shape)
                    .border(1.dp, Palette.line, shape)
                    .padding(vertical = 4.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SmallText(name, align = TextAlign.Center)
                Heading(value, color = Palette.gold)
            }
        }
    }
}

/** Three players, one of them alone, and the Skat. */
@Composable
private fun Round() = Column(Modifier.fillMaxSize()) {
    Row(Modifier.weight(1f).fillMaxWidth()) {
        PlayerCards(text(R.string.tut_defender), 10, Modifier.weight(1f).fillMaxHeight())
        PlayerCards(text(R.string.tut_defender), 10, Modifier.weight(1f).fillMaxHeight())
    }
    PlayerCards(text(R.string.tut_skat), 2, Modifier.weight(1f).fillMaxWidth())
    PlayerCards(text(R.string.tut_declarer), 10, Modifier.weight(1f).fillMaxWidth(), Palette.gold)
}

@Composable
private fun PlayerCards(
    name: String,
    count: Int,
    modifier: Modifier,
    color: Color = Palette.cream,
) = Column(
    modifier.semantics(mergeDescendants = true) { contentDescription = "$name: $count" },
    Arrangement.Center,
    Alignment.CenterHorizontally,
) {
    val height = if (LocalMetrics.current.tablet) 112.dp else 50.dp
    Spread(count, height, Modifier.padding(horizontal = 8.dp)) { CardBack(Mode.CLASSIC, Modifier.fillMaxSize()) }
    Text(
        name,
        Modifier.padding(top = 2.dp).clearAndSetSemantics {},
        color,
        fontFamily = Bitter,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Start(onPlay: () -> Unit, onBack: () -> Unit) = Column(
    Modifier.fillMaxSize(),
    Arrangement.spacedBy(LocalMetrics.current.gap),
    Alignment.CenterHorizontally,
) {
    CardGrid(Rules.trumps(GameType.GRAND), Modifier.weight(1f).fillMaxWidth(), rows = 1) {
        CardFace(it, Modifier.fillMaxSize())
    }
    val wide = Modifier.fillMaxWidth(0.7f)
    SkatButton(text(R.string.tut_play), onPlay, wide, primary = true)
    SkatButton(text(R.string.tut_leave), onBack, wide)
}

/**
 * Cards next to each other, at most [maxHeight] high and in up to [rows] rows,
 * as large as the space allows; centred if the height is given.
 */
@Composable
internal fun CardGrid(
    cards: List<Int>,
    modifier: Modifier = Modifier,
    labels: List<String> = emptyList(),
    maxHeight: Dp = 230.dp,
    rows: Int = 2,
    card: @Composable (Int) -> Unit,
) = Layout(
    listOf(
        { for (it in cards) Box { card(it) } },
        { for (it in labels) SmallText(it, color = Palette.cream) },
    ),
    modifier,
) { (faces, texts), constraints ->
    val gap = 5.dp.toPx()
    val names = texts.map { it.measure(Constraints()) }
    val below = names.maxOfOrNull { it.height } ?: 0

    fun height(rows: Int): Float {
        val columns = (faces.size + rows - 1) / rows
        val byWidth = (constraints.maxWidth - gap * (columns - 1)) / columns / CARD_ASPECT
        val space = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else Float.MAX_VALUE
        return min(byWidth, min((space - gap * (rows - 1)) / rows - below, maxHeight.toPx())).coerceAtLeast(0f)
    }

    val lines = (1..min(rows, faces.size)).maxBy(::height)
    val columns = (faces.size + lines - 1) / lines
    val h = height(lines)
    val w = h * CARD_ASPECT
    val placeables = faces.map { it.measure(Constraints.fixed(w.toInt(), h.toInt())) }
    val total = lines * (h + below) + (lines - 1) * gap
    val layoutHeight = if (constraints.hasFixedHeight) constraints.maxHeight else total.toInt()
    layout(constraints.maxWidth, layoutHeight) {
        placeables.forEachIndexed { i, face ->
            val line = i / columns
            val inLine = min(columns, faces.size - line * columns)
            val left = (constraints.maxWidth - inLine * w - (inLine - 1) * gap) / 2 + i % columns * (w + gap)
            val top = (layoutHeight - total) / 2 + line * (h + below + gap)
            face.place(left.toInt(), top.toInt())
            names.getOrNull(i)?.run { place((left + (w - width) / 2).toInt(), (top + h).toInt()) }
        }
    }
}

/** Overlapping cards of a hand, to look at. */
@Composable
internal fun CardFan(cards: List<Int>, modifier: Modifier = Modifier, maxHeight: Dp = 230.dp) =
    Spread(cards.size, maxHeight, modifier) { CardFace(cards[it], Modifier.fillMaxSize()) }

@Composable
private fun Spread(count: Int, maxHeight: Dp, modifier: Modifier = Modifier, card: @Composable (Int) -> Unit) = Layout(
    { repeat(count) { Box { card(it) } } },
    modifier,
) { faces, constraints ->
    val space = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else Float.MAX_VALUE
    // Leaves at least a third of each card in sight.
    val byWidth = constraints.maxWidth / (1 + (count - 1) / 3f) / CARD_ASPECT
    val h = min(min(space, maxHeight.toPx()), byWidth)
    val w = h * CARD_ASPECT
    val step = if (count == 1) 0f else min((constraints.maxWidth - w) / (count - 1), 0.55f * w)
    val width = w + step * (count - 1)
    val height = if (constraints.hasFixedHeight) constraints.maxHeight else h.toInt()
    layout(constraints.maxWidth, height) {
        faces.forEachIndexed { i, face ->
            face.measure(Constraints.fixed(w.toInt(), h.toInt()))
                .place(((constraints.maxWidth - width) / 2 + i * step).toInt(), ((height - h) / 2).toInt())
        }
    }
}
