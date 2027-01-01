// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.tutorial

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.ui.Bitter
import io.github.naturelle137.grandskat.ui.CardFace
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Page
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.Panel
import io.github.naturelle137.grandskat.ui.SkatButton
import io.github.naturelle137.grandskat.ui.SmallText
import io.github.naturelle137.grandskat.ui.cardName
import io.github.naturelle137.grandskat.ui.gameName
import io.github.naturelle137.grandskat.ui.rankName
import io.github.naturelle137.grandskat.ui.suitName
import kotlin.math.max

/**
 * The rules of Skat for beginners. [reached] is the lesson to go on with;
 * [onPlay] starts a first easy game.
 */
@Composable
fun TutorialScreen(reached: Int, onReach: (Int) -> Unit, onBack: () -> Unit, onPlay: () -> Unit) {
    val page = reached.coerceIn(lessons.indices)
    val turn = { by: Int -> onReach((page + by).coerceIn(lessons.indices)) }
    val metrics = LocalMetrics.current
    val lesson = lessons[page]
    val last = page == lessons.lastIndex
    // After the last lesson it starts over.
    val leave = { if (last) onReach(0); onBack() }
    Page(
        stringResource(lesson.title),
        leave,
        actions = {
            val spoken = stringResource(R.string.tut_progress_spoken, page + 1, lessons.size)
            Text(
                stringResource(R.string.tut_progress, page + 1, lessons.size),
                Modifier.padding(horizontal = 6.dp).semantics { contentDescription = spoken },
                color = Palette.gold,
                fontFamily = Bitter,
                fontWeight = FontWeight.Bold,
            )
            // A phone has no height to spare for a bar of its own.
            if (!metrics.tablet) {
                if (page > 0) Previous { turn(-1) }
                if (!last) Next { turn(1) }
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().padding(bottom = metrics.gap),
            Arrangement.spacedBy(metrics.gap),
        ) {
            key(page) {
                // A tablet lies on the table, farther from the eyes.
                val size = if (metrics.tablet) metrics.body * 1.12f else metrics.body
                val style = LocalTextStyle.current.copy(fontSize = size, lineHeight = size * 1.4f)
                CompositionLocalProvider(LocalTextStyle provides style) {
                    Row(Modifier.weight(1f), Arrangement.spacedBy(metrics.gap)) {
                        LessonText(lesson, Modifier.weight(0.43f).fillMaxHeight())
                        Panel(Modifier.weight(0.57f).fillMaxHeight()) {
                            when (val side = lesson.side) {
                                is Side.Picture -> side.content({ onReach(0); onPlay() }, leave)
                                is Side.Tasks -> Tasks(side.list)
                            }
                        }
                    }
                }
            }
            if (metrics.tablet) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { if (page > 0) Previous { turn(-1) } }
                    Dots(page)
                    Box(Modifier.weight(1f), Alignment.CenterEnd) { if (!last) Next { turn(1) } }
                }
            }
        }
    }
}

@Composable
private fun Previous(onClick: () -> Unit) = SkatButton(stringResource(R.string.tut_previous), onClick)

@Composable
private fun Next(onClick: () -> Unit) = SkatButton(stringResource(R.string.tut_next), onClick, primary = true)

@Composable
private fun Dots(page: Int) = Canvas(Modifier.size((lessons.size * 24).dp, 16.dp)) {
    val step = size.width / lessons.size
    for (i in lessons.indices) {
        val at = Offset((i + 0.5f) * step, size.height / 2)
        when {
            i == page -> drawCircle(Palette.gold, 7.dp.toPx(), at)
            i < page -> drawCircle(Palette.gold, 4.dp.toPx(), at)
            else -> drawCircle(Palette.muted, 4.dp.toPx(), at, style = Stroke(1.5f.dp.toPx()))
        }
    }
}

/** The explanation; scrolls where it does not fit. */
@Composable
private fun LessonText(lesson: Lesson, modifier: Modifier) {
    val metrics = LocalMetrics.current
    val scroll = rememberScrollState()
    Panel(modifier) {
        Box(Modifier.weight(1f).scrollHint(scroll)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 2.dp, end = 12.dp),
                Arrangement.spacedBy(metrics.gap * 0.8f),
            ) {
                lesson.text()
            }
        }
    }
}

/** A scroll bar, and a fading edge while there is more below. */
private fun Modifier.scrollHint(scroll: ScrollState) = drawWithContent {
    drawContent()
    val hidden = scroll.maxValue.takeIf { it in 1 until Int.MAX_VALUE } ?: return@drawWithContent
    if (scroll.value < hidden) {
        val fade = 28.dp.toPx()
        val top = size.height - fade
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF291A10)), top, size.height),
            Offset(0f, top),
            Size(size.width, fade),
        )
    }
    val bar = Size(4.dp.toPx(), size.height * size.height / (size.height + hidden))
    val x = size.width - bar.width
    val round = CornerRadius(bar.width / 2)
    drawRoundRect(Palette.line, Offset(x, 0f), Size(bar.width, size.height), round)
    drawRoundRect(Palette.gold, Offset(x, (size.height - bar.height) * scroll.value / hidden), bar, round)
}

private class Verdict(val text: String, val right: Boolean)

/** What stands around every exercise. */
private class Frame(
    /** E.g. "Übung 1 von 2". */
    val title: String,
    /** `null` for the last exercise of a lesson. */
    val onNext: (() -> Unit)?,
    val onAgain: () -> Unit,
)

@Composable
private fun Tasks(tasks: List<Task>) {
    var index by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    val frame = Frame(
        if (tasks.size == 1) {
            stringResource(R.string.tut_exercise)
        } else {
            stringResource(R.string.tut_exercise_of, index + 1, tasks.size)
        },
        if (index < tasks.lastIndex) ({ index = (index + 1).coerceAtMost(tasks.lastIndex) }) else null,
        { index = 0; round++ },
    )
    key(index, round) {
        when (val task = tasks[index]) {
            is CardTask -> CardTaskView(task, frame)
            is ChoiceTask<*> -> ChoiceTaskView(task, frame)
            is DiscardTask -> DiscardTaskView(task.exercise, frame)
        }
    }
}

/**
 * Question, [content] and the answer. With cards, [fill] gives [content] all
 * the space left. Scrolls if large letters leave too little height.
 */
@Composable
private fun TaskLayout(
    frame: Frame,
    question: String,
    verdict: Verdict?,
    done: Boolean,
    fill: Boolean = true,
    content: @Composable () -> Unit,
) {
    val metrics = LocalMetrics.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = constraints.maxHeight
        val scroll = rememberScrollState()
        LaunchedEffect(verdict) { if (verdict != null) scroll.scrollTo(scroll.maxValue) }
        Layout(
            listOf(
                {
                    Column {
                        SmallText(frame.title, color = Palette.gold)
                        Text(question, fontWeight = FontWeight.Medium)
                    }
                },
                content,
                { Answer(frame, verdict, done) },
            ),
            Modifier.verticalScroll(scroll),
        ) { (top, middle, bottom), constraints ->
            val loose = constraints.copy(minHeight = 0)
            val gap = (metrics.gap * 0.6f).roundToPx()
            val above = top.single().measure(loose)
            val below = bottom.single().measure(loose)
            val height = max(room - above.height - below.height - 2 * gap, 104.dp.roundToPx())
            val width = constraints.maxWidth
            val cards = middle.single().measure(
                if (fill) Constraints.fixed(width, height) else Constraints.fixedWidth(width),
            )
            layout(constraints.maxWidth, above.height + below.height + cards.height + 2 * gap) {
                above.place(0, 0)
                cards.place(0, above.height + gap)
                below.place(0, above.height + cards.height + 2 * gap)
            }
        }
    }
}

/** Keeps its place while empty, so that the cards do not jump. */
@Composable
private fun Answer(frame: Frame, verdict: Verdict?, done: Boolean) {
    val metrics = LocalMetrics.current
    val lines = with(LocalDensity.current) { (LocalTextStyle.current.lineHeight * 3).toDp() }
    val shape = RoundedCornerShape(12.dp)
    val base = Modifier.fillMaxWidth().heightIn(min = lines + 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
    if (verdict == null) return Box(base)
    val color = if (verdict.right) Palette.good else Palette.bad
    Row(
        base.background(Palette.night, shape).border(1.dp, color, shape).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Badge(verdict.right, Modifier.size(if (metrics.tablet) 28.dp else 22.dp))
        Text(rememberMarked(verdict.text), Modifier.weight(1f))
        if (done) {
            if (frame.onNext == null) {
                SkatButton(stringResource(R.string.tut_again), frame.onAgain)
            } else {
                SkatButton(stringResource(R.string.tut_next_exercise), frame.onNext, primary = true)
            }
        }
    }
}

/** A tick or a cross in a disc. */
@Composable
private fun Badge(right: Boolean, modifier: Modifier, color: Color = if (right) Palette.good else Palette.bad) =
    Canvas(modifier) {
        drawCircle(color)
        val s = size.minDimension
        val path = Path().apply {
            if (right) {
                moveTo(0.27f * s, 0.52f * s)
                lineTo(0.44f * s, 0.69f * s)
                lineTo(0.74f * s, 0.34f * s)
            } else {
                moveTo(0.32f * s, 0.32f * s)
                lineTo(0.68f * s, 0.68f * s)
                moveTo(0.68f * s, 0.32f * s)
                lineTo(0.32f * s, 0.68f * s)
            }
        }
        drawPath(path, Palette.night, style = Stroke(0.12f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

private enum class Mark { RIGHT, WRONG, CHOSEN }

/** A card to tap. */
@Composable
private fun TapCard(card: Int, mark: Mark?, dim: Boolean, onTap: () -> Unit) {
    val state = when (mark) {
        Mark.RIGHT -> stringResource(R.string.tut_right)
        Mark.WRONG -> stringResource(R.string.tut_wrong)
        Mark.CHOSEN -> stringResource(R.string.tut_chosen)
        null -> null
    }
    Box(
        Modifier
            .alpha(if (dim) 0.45f else 1f)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics { if (state != null) stateDescription = state },
    ) {
        CardFace(card, Modifier.fillMaxSize())
        if (mark != null) {
            val color = when (mark) {
                Mark.RIGHT -> Palette.good
                Mark.WRONG -> Palette.bad
                Mark.CHOSEN -> Palette.gold
            }
            Box(Modifier.fillMaxSize().border(3.dp, color, RoundedCornerShape(8.dp)))
            val size = if (LocalMetrics.current.tablet) 28.dp else 20.dp
            Badge(
                mark != Mark.WRONG,
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(size).border(1.5f.dp, Palette.night, CircleShape),
                color,
            )
        }
    }
}

@Composable
private fun CardTaskView(task: CardTask, frame: Frame) {
    val exercise = task.exercise
    var found by remember { mutableStateOf(emptySet<Int>()) }
    var tapped by remember { mutableStateOf<Int?>(null) }
    val done = found.size == exercise.solution.size
    val verdict = tapped?.let {
        Verdict(if (done) task.done() else explain(exercise, it), it in exercise.solution)
    }
    TaskLayout(frame, task.question(), verdict, done) {
        val cards = @Composable { modifier: Modifier, labels: List<String> ->
            CardGrid(exercise.cards, modifier, labels) { card ->
                val mark = when {
                    card in found -> Mark.RIGHT
                    card == tapped -> Mark.WRONG
                    else -> null
                }
                TapCard(card, mark, done && card !in found) {
                    if (!done) {
                        tapped = card
                        if (card in exercise.solution) found = found + card
                    }
                }
            }
        }
        if (exercise.goal == Goal.WINNER) {
            val order = listOf(R.string.tut_first, R.string.tut_second, R.string.tut_third)
            cards(Modifier, order.map { stringResource(it) })
        } else if (exercise.table.isEmpty()) {
            cards(Modifier, emptyList())
        } else {
            WithTable(exercise.table) { cards(it, emptyList()) }
        }
    }
}

/** The cards on the table and the hand: side by side on a phone, one above the other on a tablet. */
@Composable
private fun WithTable(table: List<Int>, hand: @Composable (Modifier) -> Unit) {
    val metrics = LocalMetrics.current
    val title = stringResource(if (table.size == 1) R.string.tut_led else R.string.tut_trick)
    val onTable = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            SmallText(title, Modifier.wrapContentWidth(unbounded = true))
            CardGrid(table, Modifier.weight(1f).fillMaxWidth()) { CardFace(it, Modifier.fillMaxSize()) }
        }
    }
    val inHand = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            SmallText(stringResource(R.string.tut_hand))
            hand(Modifier.weight(1f).fillMaxWidth())
        }
    }
    if (metrics.tablet) {
        Column(verticalArrangement = Arrangement.spacedBy(metrics.gap)) {
            onTable(Modifier.weight(1f))
            inHand(Modifier.weight(1f))
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(metrics.gap)) {
            onTable(Modifier.weight(table.size + 0.15f))
            inHand(Modifier.weight(6f))
        }
    }
}

@Composable
private fun explain(exercise: CardExercise, card: Int): String {
    val name = cardName(card)
    val jacks = jacks()
    val led = suitName(Cards.suit(exercise.table.ifEmpty { exercise.cards }.first()))
    return when (exercise.reason(card)) {
        Reason.FOLLOWS, Reason.SOLVED -> stringResource(R.string.tut_follows, name)
        Reason.IS_TRUMP -> stringResource(R.string.tut_is_trump, name)
        Reason.JACK_IS_TRUMP -> stringResource(R.string.tut_jack_is_trump, name, jacks)
        Reason.MUST_FOLLOW -> stringResource(R.string.tut_must_follow, name, led)
        Reason.MUST_FOLLOW_TRUMP -> stringResource(R.string.tut_must_follow_trump, name)
        Reason.JACK_DOES_NOT_FOLLOW -> stringResource(R.string.tut_jack_does_not_follow, name, led)
        Reason.LOWER -> stringResource(R.string.tut_lower, name, rankName(Cards.ACE))
        Reason.LOWER_IN_NULL -> stringResource(R.string.tut_lower_in_null, name, rankName(Cards.JACK))
        Reason.OTHER_SUIT -> stringResource(R.string.tut_other_suit, name, led)
        Reason.BEATEN_BY_TRUMP -> stringResource(R.string.tut_beaten_by_trump, name)
        Reason.NO_TRUMP -> stringResource(R.string.tut_no_trump, name, jacks, gameName(exercise.game))
        Reason.FEWER_POINTS -> stringResource(R.string.tut_fewer_points, name)
    }
}

@Composable
private fun <T> ChoiceTaskView(task: ChoiceTask<T>, frame: Frame) {
    val exercise = task.exercise
    var tried by remember { mutableStateOf(emptyList<T>()) }
    val done = exercise.solution in tried
    val verdict = tried.lastOrNull()?.let { Verdict(task.answer(it), done) }
    TaskLayout(frame, task.question(), verdict, done, fill = exercise.cards.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(LocalMetrics.current.gap * 0.6f)) {
            task.picture()
            exercise.points?.let { PointsBar(it) }
            if (exercise.cards.size > 4) {
                CardFan(exercise.cards, Modifier.weight(1f).fillMaxWidth())
            } else if (exercise.cards.isNotEmpty()) {
                CardGrid(exercise.cards, Modifier.weight(1f).fillMaxWidth()) { CardFace(it, Modifier.fillMaxSize()) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(LocalMetrics.current.gap * 0.6f)) {
                for (option in exercise.options) {
                    val right = (option == exercise.solution).takeIf { option in tried }
                    Option(task.label(option), right, Modifier.weight(1f)) {
                        if (!done) tried = tried - option + option
                    }
                }
            }
        }
    }
}

/** The declarer's share of the 120 card points, with a line at the 61st. */
@Composable
private fun PointsBar(declarer: Int) {
    val metrics = LocalMetrics.current
    Column(Modifier.padding(vertical = metrics.gap * 0.4f)) {
        val shape = RoundedCornerShape(8.dp)
        Canvas(Modifier.fillMaxWidth().height(if (metrics.tablet) 44.dp else 22.dp).clip(shape)) {
            val one = size.width / 120
            drawRect(Palette.muted, alpha = 0.5f)
            drawRect(Palette.gold, size = Size(declarer * one, size.height))
            drawRect(Palette.night, Offset(declarer * one - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            drawLine(
                Palette.cream,
                Offset(Rules.DECLARER_WINS * one, 0f),
                Offset(Rules.DECLARER_WINS * one, size.height),
                2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
        Box(Modifier.fillMaxWidth()) {
            SmallText("${stringResource(R.string.tut_declarer)}: $declarer", color = Palette.gold)
            SmallText("${Rules.DECLARER_WINS}", Modifier.align(Alignment.TopCenter))
            SmallText(
                "${stringResource(R.string.tut_defenders)}: ${120 - declarer}",
                Modifier.align(Alignment.TopEnd),
                Palette.cream,
            )
        }
    }
}

/** An answer; [right] once it was chosen. */
@Composable
private fun Option(text: String, right: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalMetrics.current
    val shape = RoundedCornerShape(14.dp)
    val state = right?.let { stringResource(if (it) R.string.tut_right else R.string.tut_wrong) }
    val color = when (right) {
        true -> Palette.good
        false -> Palette.bad
        null -> Palette.line
    }
    Box(
        modifier
            .heightIn(min = metrics.button)
            .background(Palette.raised, shape)
            .border(if (right == null) 1.dp else 2.dp, color, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (state != null) stateDescription = state }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        Alignment.Center,
    ) {
        // On the corner, so that a long word keeps its room.
        if (right != null) Badge(right, Modifier.align(Alignment.TopEnd).offset(8.dp, (-13).dp).size(20.dp))
        Text(
            text,
            fontFamily = Bitter,
            fontWeight = FontWeight.Bold,
            fontSize = if (metrics.tablet) TextUnit.Unspecified else metrics.small * 1.07f,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DiscardTaskView(exercise: DiscardExercise, frame: Frame) {
    var chosen by remember { mutableStateOf(emptyList<Int>()) }
    val verdict = when (chosen.size) {
        0 -> null
        1 -> Verdict(stringResource(R.string.tut_discard_one), true)
        else -> {
            val points = chosen.sumOf(Cards::augen)
            val text = when (points) {
                0 -> stringResource(R.string.tut_discard_zero)
                else -> stringResource(R.string.tut_discard_points, points)
            }
            Verdict(text, true)
        }
    }
    TaskLayout(frame, stringResource(R.string.tut_discard_q), verdict, chosen.size == 2) {
        CardGrid(exercise.cards) { card ->
            val isChosen = card in chosen
            TapCard(card, Mark.CHOSEN.takeIf { isChosen }, chosen.size == 2 && !isChosen) {
                if (isChosen) chosen = chosen - card else if (chosen.size < 2) chosen = chosen + card
            }
        }
    }
}
