// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.Language
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.Settings
import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.engine.EventKind
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.engine.Phase
import io.github.naturelle137.grandskat.engine.RIGHT
import io.github.naturelle137.grandskat.engine.TableEvent
import io.github.naturelle137.grandskat.engine.TableView
import io.github.naturelle137.grandskat.game.Speech
import io.github.naturelle137.grandskat.game.Table
import io.github.naturelle137.grandskat.ui.Backdrop
import io.github.naturelle137.grandskat.ui.Bitter
import io.github.naturelle137.grandskat.ui.CardBack
import io.github.naturelle137.grandskat.ui.CardFace
import io.github.naturelle137.grandskat.ui.Heading
import io.github.naturelle137.grandskat.ui.IconAction
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.Panel
import io.github.naturelle137.grandskat.ui.Scene
import io.github.naturelle137.grandskat.ui.SmallText
import io.github.naturelle137.grandskat.ui.Stage
import io.github.naturelle137.grandskat.ui.announced
import io.github.naturelle137.grandskat.ui.contractName
import io.github.naturelle137.grandskat.ui.playerName
import io.github.naturelle137.grandskat.ui.rememberHaptics

private enum class Sheet { NONE, SCORES, LAST_TRICK }

/**
 * An offer comes unexpectedly and only once. A tap within this many
 * milliseconds was meant to hurry the opponents, not to answer.
 */
private const val OFFER_REACTION = 500

private const val PASS = "pass"

/** The game itself. */
@Composable
fun TableScreen(
    table: Table,
    settings: Settings,
    onHome: () -> Unit,
    onSettings: () -> Unit,
    onSound: () -> Unit,
    onNewSeries: () -> Unit,
) {
    val view = table.view
    val mode = view.config.mode
    val pace = settings.speed.factor
    val haptics = rememberHaptics(settings.haptics)
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    // Cards put aside for the Skat or, with confirmation, the card to play.
    var raised by remember(view.number, view.phase) { mutableStateOf(emptySet<Int>()) }
    var launch by remember { mutableStateOf<Spot?>(null) }
    // The human is asked whether they really want to give up.
    var conceding by remember(view.version) { mutableStateOf(false) }
    BackHandler(conceding) { conceding = false }
    BackHandler(sheet != Sheet.NONE) { sheet = Sheet.NONE }

    Box(Modifier.fillMaxSize()) {
        Backdrop(Scene.of(mode), people = true)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth.toFloat()
            val height = constraints.maxHeight.toFloat()
            val stage = remember(width, height) { Stage(width, height) }

            for (player in LEFT..RIGHT) {
                val open = view.open[player]?.takeIf { it.isNotEmpty() && !view.phase.isOver }
                if (open == null) {
                    HeldCards(player, view.handSizes[player], mode, stage)
                } else {
                    val cards = remember(open, view.contract) { Cards.sorted(open, view.contract?.game) }
                    OpenCards(player, cards, stage)
                }
            }
            SkatOnTable(view, Modifier.align(BiasAlignment(0f, if (LocalMetrics.current.tablet) -0.55f else -0.62f)))
            Trick(table.trick, table.taker, stage, pace) { launch }

            val hand = remember(view.hand, view.contract) { Cards.sorted(view.hand, view.contract?.game) }
            val fresh = rememberFresh(view)
            HandFan(
                cards = hand,
                playable = view.legal.cards.toSet().takeIf { table.awaiting && view.phase == Phase.PLAY },
                raised = raised,
                marked = fresh,
                width = width,
                height = height,
                pace = pace,
                since = { table.turnSince },
                onTap = { card, from ->
                    when {
                        !table.awaiting -> table.hurry()
                        view.phase == Phase.DISCARD -> raised = when {
                            card in raised -> raised - card
                            raised.size < 2 -> raised + card
                            else -> raised
                        }
                        view.phase != Phase.PLAY || card !in view.legal.cards -> Unit
                        settings.confirmCard && card !in raised -> raised = setOf(card)
                        else -> {
                            launch = from
                            raised = emptySet()
                            haptics?.card()
                            table.act("play:$card")
                        }
                    }
                },
                onMiss = {
                    table.hurry()
                    if (view.phase == Phase.PLAY) raised = emptySet()
                },
            )
            for (player in LEFT..RIGHT) SpeechBubble(table, player, stage, settings.language)
        }

        Header(view, table, onSettings) { sheet = Sheet.SCORES }
        OwnPlate(view, table, Modifier.align(Alignment.BottomCenter))

        val tablet = LocalMetrics.current.tablet
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(if (tablet) 14.dp else 6.dp)) {
            if (view.lastTrick.isNotEmpty() && view.phase == Phase.PLAY) {
                IconAction(
                    R.drawable.ic_last_trick,
                    stringResource(R.string.last_trick),
                    { sheet = Sheet.LAST_TRICK },
                    Modifier.align(Alignment.BottomStart),
                )
            }
            if (table.awaiting) {
                // The wide panel of the announcement goes above open hands.
                val above = view.legal.announce.isNotEmpty() && (LEFT..RIGHT).any { !view.open[it].isNullOrEmpty() }
                val bias = if (above) { if (tablet) -0.62f else -0.95f } else { if (tablet) 0.06f else -0.08f }
                val answer = { action: String ->
                    val meant = !view.legal.offer || SystemClock.uptimeMillis() >= table.turnSince + OFFER_REACTION
                    if (meant) {
                        if (action == PASS) haptics?.knock()
                        table.act(action)
                    }
                }
                Prompt(view, raised, answer, Modifier.align(BiasAlignment(0f, bias)))
                if (conceding) {
                    ConcedeQuestion(view, { conceding = false }, { conceding = false; table.act(Table.CONCEDE) }, Modifier.align(BiasAlignment(0f, bias)))
                }
                // One above the other: side by side they cover the last card on phones.
                Column(Modifier.align(Alignment.BottomEnd), Arrangement.spacedBy(8.dp), Alignment.End) {
                    if (view.legal.concede) ConcedeButton(view) { conceding = true }
                    KontraButton(view, table::act)
                }
            }
        }

        if (table.settled) ResultPanel(view, table.records, table::nextDeal, { sheet = Sheet.SCORES }, onHome, onNewSeries)
        // Above the result: the room can be heard there, too.
        Corner(settings.sound, onHome, onSound)
        when (sheet) {
            Sheet.SCORES -> ScoreSheet(view, table.records) { sheet = Sheet.NONE }
            Sheet.LAST_TRICK -> LastTrick(view) { sheet = Sheet.NONE }
            Sheet.NONE -> Unit
        }
    }
}

/** The two cards just picked up, to tell them from the ten others. */
@Composable
private fun rememberFresh(view: TableView): Set<Int> {
    var before by remember(view.number) { mutableStateOf(view.hand.toSet()) }
    val fresh = if (view.phase == Phase.DISCARD && view.hand.size == 12 && before.size == 10) view.hand.toSet() - before else emptySet()
    LaunchedEffect(view.hand) { if (view.hand.size != 12) before = view.hand.toSet() }
    return fresh
}

/** The Skat lies on the table until somebody takes it. */
@Composable
private fun SkatOnTable(view: TableView, modifier: Modifier) {
    val open = view.skat.takeIf { view.config.mode == Mode.GOD }
    val waiting = view.phase == Phase.BIDDING || view.phase == Phase.SKAT
    if (!waiting) return
    val metrics = LocalMetrics.current
    val side = Modifier.widthIn(max = if (metrics.tablet) 104.dp else 62.dp)
    Row(modifier, Arrangement.spacedBy(6.dp)) {
        for (i in 0..1) {
            if (open != null) CardFace(open[i], side) else CardBack(view.config.mode, side)
        }
    }
}

private val plateColour = Color(0xCC140B06)

/** Name plates of the opponents, the game number and the buttons at the top. */
@Composable
private fun Header(
    view: TableView,
    table: Table,
    onSettings: () -> Unit,
    onScores: () -> Unit,
) {
    val metrics = LocalMetrics.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stage = with(LocalDensity.current) { Stage(maxWidth.toPx(), maxHeight.toPx()) }
        for (player in LEFT..RIGHT) {
            Plate(
                view,
                table,
                player,
                RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                Modifier.align(BiasAlignment((stage.figureAt(player).center.x / stage.width * 2 - 1) * 1.02f, -1f)),
            )
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = if (metrics.tablet) 8.dp else 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val games = view.config.games
            Text(
                if (games == 0) stringResource(R.string.game_number, view.number)
                else stringResource(R.string.game_number_of, view.number, games),
                color = Palette.cream,
                fontFamily = Bitter,
                fontWeight = FontWeight.Medium,
                fontSize = metrics.small,
            )
            view.contract?.let { announced(it) }?.let { SmallText(it, color = Palette.gold) }
            if (view.bock) SmallText(stringResource(R.string.bock_left, view.bockLeft), color = Palette.gold)
            if (view.kontra > 1) {
                SmallText(stringResource(if (view.kontra == 4) R.string.re_said else R.string.kontra_said), color = Palette.gold)
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(4.dp),
        ) {
            IconAction(R.drawable.ic_scores, stringResource(R.string.scores), onScores)
            IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
    }
}

/** Home and mute. */
@Composable
private fun Corner(sound: Boolean, onHome: () -> Unit, onSound: () -> Unit) {
    val modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(4.dp)
    val buttons = @Composable {
        IconAction(R.drawable.ic_home, stringResource(R.string.home), onHome)
        IconAction(
            if (sound) R.drawable.ic_sound else R.drawable.ic_sound_off,
            stringResource(if (sound) R.string.sound_off else R.string.sound_on),
            onSound,
        )
    }
    // On phones the name plate leaves no room for a second button beside the first.
    if (LocalMetrics.current.tablet) Row(modifier) { buttons() } else Column(modifier) { buttons() }
}

@Composable
private fun OwnPlate(view: TableView, table: Table, modifier: Modifier) =
    Plate(view, table, HUMAN, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp), modifier)

/**
 * Who sits here, what they play and how far they are. Two lines for the
 * opponents on phones, where the buttons are near.
 */
@Composable
private fun Plate(view: TableView, table: Table, player: Int, shape: RoundedCornerShape, modifier: Modifier) {
    val metrics = LocalMetrics.current
    val turn = view.current == player && !table.settled && (player != HUMAN || table.awaiting)
    val game = view.contract.takeIf { view.declarer == player }?.let { contractName(it) }
    val detail = when {
        player == table.thinking -> stringResource(R.string.thinking)
        view.phase == Phase.PLAY || view.phase.isOver -> pluralStringResource(R.plurals.tricks, table.tricks[player], table.tricks[player])
        else -> seatName(view, player)
    }
    val gold = SpanStyle(Palette.gold, fontWeight = FontWeight.Bold)
    val frame = modifier
        .background(plateColour, shape)
        .border(1.dp, if (turn) Palette.gold else Palette.line, shape)
        .padding(horizontal = if (metrics.tablet) 18.dp else 12.dp, vertical = if (metrics.tablet) 7.dp else 3.dp)
    if (player != HUMAN && !metrics.tablet) {
        Column(frame, horizontalAlignment = Alignment.CenterHorizontally) {
            PlateName(AnnotatedString(playerName(player)))
            Text(
                buildAnnotatedString {
                    if (game != null) {
                        withStyle(gold) { append(game) }
                        append(" · ")
                    }
                    append(detail)
                },
                color = Palette.muted,
                fontSize = metrics.small,
                lineHeight = metrics.small * 1.2f,
                maxLines = 1,
            )
        }
        return
    }
    val verb = stringResource(if (player == HUMAN) R.string.play_second else R.string.play_third)
    val name = playerName(player)
    Row(frame, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        PlateName(
            buildAnnotatedString {
                append(name)
                if (game != null) {
                    append(" $verb ")
                    withStyle(gold) { append(game) }
                }
            },
        )
        SmallText(detail)
    }
}

@Composable
private fun PlateName(text: AnnotatedString) = Text(
    text,
    fontFamily = Bitter,
    fontWeight = FontWeight.Medium,
    fontSize = LocalMetrics.current.body,
    maxLines = 1,
)

/** Dealer, forehand or middlehand: they bid in this order. */
@Composable
private fun seatName(view: TableView, player: Int) = stringResource(
    when ((player - view.dealer + 3) % 3) {
        0 -> R.string.rearhand
        1 -> R.string.forehand
        else -> R.string.middlehand
    },
)

/** What an opponent said last, beside the mouth. */
@Composable
private fun SpeechBubble(table: Table, player: Int, stage: Stage, language: Language) {
    val speech = table.speech[player]
    val at = stage.mouth(player)
    val metrics = LocalMetrics.current
    val left = player == LEFT
    // Both may speak at once: each has its half.
    val room = with(LocalDensity.current) { ((stage.mouth(RIGHT).x - stage.mouth(LEFT).x) / 2).toDp() } - 4.dp
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            speech != null,
            Modifier
                .align(if (left) Alignment.TopStart else Alignment.TopEnd)
                .offset { IntOffset((if (left) at.x else at.x - stage.width).toInt(), (at.y - 24.dp.toPx()).toInt()) },
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut(),
        ) {
            val shown = remember { mutableStateOf(speech) }.apply { if (speech != null) value = speech }
            val text = shown.value?.let { words(it, language) ?: spoken(it.event, table.view) } ?: return@AnimatedVisibility
            Text(
                text,
                Modifier
                    .widthIn(max = room)
                    .background(
                        Color(0xFFFDF6E6),
                        if (left) RoundedCornerShape(18.dp, 18.dp, 18.dp, 3.dp) else RoundedCornerShape(18.dp, 18.dp, 3.dp, 18.dp),
                    )
                    .border(1.5.dp, Color(0xFF7A5A34), RoundedCornerShape(18.dp, 18.dp, if (left) 18.dp else 3.dp, if (left) 3.dp else 18.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = Palette.night,
                fontFamily = Bitter,
                fontWeight = FontWeight.Bold,
                fontSize = metrics.heading,
            )
        }
    }
}

/** As it is heard, or translated; numbers and games are easier to read the usual way. All voices speak German. */
private fun words(speech: Speech, language: Language): String? = when {
    language == Language.ENGLISH -> speech.line?.english
    speech.event.kind == EventKind.BID || speech.event.kind == EventKind.ANNOUNCE -> null
    else -> speech.line?.text
}

@Composable
private fun spoken(event: TableEvent, view: TableView): String = when (event.kind) {
    EventKind.BID -> event.value.toString()
    EventKind.HOLD -> stringResource(R.string.say_hold)
    EventKind.PASS, EventKind.PASSED_OUT -> stringResource(R.string.say_pass)
    EventKind.WON -> stringResource(R.string.say_won, event.value)
    EventKind.HAND -> stringResource(R.string.say_hand)
    EventKind.TAKE -> stringResource(R.string.say_take)
    EventKind.ANNOUNCE -> view.contract?.let { contract ->
        buildList {
            add(contractName(contract))
            if (contract.schwarz && !contract.ouvert) add(stringResource(R.string.schwarz))
            else if (contract.schneider && !contract.ouvert) add(stringResource(R.string.schneider))
        }.joinToString(", ") + "!"
    }.orEmpty()
    EventKind.KONTRA -> stringResource(R.string.say_kontra)
    EventKind.RE -> stringResource(R.string.say_re)
    EventKind.NO_RE -> stringResource(R.string.say_no_re)
    EventKind.AGREE -> stringResource(if (view.declarer == HUMAN) R.string.say_accept else R.string.say_agree)
    EventKind.OFFER -> stringResource(R.string.say_offer)
    EventKind.REFUSE -> stringResource(R.string.say_refuse)
    else -> "…"
}

/** The trick before, as it lay on the table. */
@Composable
private fun LastTrick(view: TableView, onClose: () -> Unit) {
    val winner = view.lastWinner ?: return
    Overlay(onClose) {
        Panel(Modifier.align(Alignment.Center)) {
            Heading(stringResource(R.string.last_trick_of, playerName(winner)), Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp)) {
                for (played in view.lastTrick) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CardFace(played.card, Modifier.widthIn(max = if (LocalMetrics.current.tablet) 150.dp else 92.dp))
                        SmallText(playerName(played.player), color = if (played.player == winner) Palette.gold else Palette.muted)
                    }
                }
            }
        }
    }
}
