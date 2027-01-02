// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.BockTrigger
import io.github.naturelle137.grandskat.engine.Contract
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.Record
import io.github.naturelle137.grandskat.engine.Result
import io.github.naturelle137.grandskat.engine.Scoring
import io.github.naturelle137.grandskat.engine.StepLevel
import io.github.naturelle137.grandskat.engine.TableView
import io.github.naturelle137.grandskat.ui.Bitter
import io.github.naturelle137.grandskat.ui.CardFace
import io.github.naturelle137.grandskat.ui.Heading
import io.github.naturelle137.grandskat.ui.IconAction
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.Panel
import io.github.naturelle137.grandskat.ui.Rule
import io.github.naturelle137.grandskat.ui.SkatButton
import io.github.naturelle137.grandskat.ui.SmallText
import io.github.naturelle137.grandskat.ui.announced
import io.github.naturelle137.grandskat.ui.contractName
import io.github.naturelle137.grandskat.ui.gameName
import io.github.naturelle137.grandskat.ui.playerName

/** A layer over the table that closes when touched outside its content. */
@Composable
internal fun Overlay(onClose: (() -> Unit)?, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x8C0C0603))
            .then(
                if (onClose != null) Modifier.clickable(source, null, onClick = onClose)
                else Modifier.pointerInput(Unit) { },
            )
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(LocalMetrics.current.gap / 2),
        content = content,
    )
}

/** Signed with a real minus. */
internal fun signed(points: Int) = if (points > 0) "+$points" else points.toString().replace('-', '−')

internal fun plain(points: Int) = points.toString().replace('-', '−')

/** What the finished game was worth, and how to go on. */
@Composable
internal fun ResultPanel(
    view: TableView,
    records: List<Record>,
    onNext: () -> Unit,
    onScores: () -> Unit,
    onHome: () -> Unit,
    onNewSeries: () -> Unit,
) {
    val tablet = LocalMetrics.current.tablet
    Overlay(null) {
        Panel(Modifier.align(Alignment.Center).widthIn(max = if (tablet) 640.dp else 560.dp)) {
            val result = view.result
            val contract = view.contract
            val declarer = view.declarer
            if (result == null || contract == null || declarer == null) {
                Heading(stringResource(R.string.passed_out))
                SmallText(stringResource(R.string.passed_out_hint))
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Outcome(view, result, contract, declarer) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(4.dp)) {
                            for (card in view.skat.orEmpty()) {
                                CardFace(card, Modifier.width(if (tablet) 74.dp else 46.dp))
                            }
                        }
                        SmallText(stringResource(R.string.skat))
                    }
                }
            }
            Rule(Modifier.padding(vertical = if (tablet) 10.dp else 5.dp))
            if (view.over) SeriesResult(view)
            Points(view, records)
            Row(
                Modifier.fillMaxWidth().padding(top = if (tablet) 16.dp else 8.dp),
                Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                SkatButton(stringResource(R.string.scores), onScores)
                if (view.over) {
                    SkatButton(stringResource(R.string.home), onHome)
                    SkatButton(stringResource(R.string.new_series), onNewSeries, primary = true)
                } else {
                    SkatButton(stringResource(R.string.next_game), onNext, primary = true)
                }
            }
        }
    }
}

@Composable
private fun Outcome(view: TableView, result: Result, contract: Contract, declarer: Int) {
    val metrics = LocalMetrics.current
    // Good news is what is good for the human.
    val good = result.won == (declarer == HUMAN)
    Text(
        stringResource(
            when {
                declarer == HUMAN -> if (result.won) R.string.you_won else R.string.you_lost
                result.won -> R.string.they_won
                else -> R.string.they_lost
            },
            contractName(contract),
            playerName(declarer),
        ),
        color = if (good) Palette.good else Palette.bad,
        fontFamily = Bitter,
        fontWeight = FontWeight.Bold,
        fontSize = metrics.heading * 1.1f,
        lineHeight = metrics.heading * 1.35f,
    )
    val augen = if (result.conceded) {
        stringResource(if (declarer == HUMAN && !result.won) R.string.given_up else R.string.given_away)
    } else if (result.base != null) {
        stringResource(R.string.augen, result.augen, 120 - result.augen)
    } else {
        null
    }
    val notes = listOfNotNull(
        augen,
        announced(contract),
        stringResource(R.string.overbid, view.bid).takeIf { result.overbid },
    )
    if (notes.isNotEmpty()) SmallText(notes.joinToString(" · "), color = Palette.cream)
    SmallText(calculation(result))
    val bock = result.bockTrigger
    if (bock != null && !view.over) {
        val games = view.config.games
        val follow = if (games == 0) view.bockLeft else minOf(view.bockLeft, games - view.number)
        val text = pluralStringResource(R.plurals.bock_follow, follow, follow)
        SmallText("${stringResource(trigger(bock))} · $text", color = Palette.gold)
    }
}

private fun trigger(bock: BockTrigger) = when (bock) {
    BockTrigger.SPLIT -> R.string.bock_split
    BockTrigger.KONTRA -> R.string.bock_kontra
    BockTrigger.RE -> R.string.bock_re
    BockTrigger.GRAND_HAND -> R.string.bock_grand_hand
}

/** E.g. "mit 2, Spiel 3, Schneider 4 · 4 × 24 = 96 · Kontra ×2". */
@Composable
private fun calculation(result: Result): String {
    val parts = mutableListOf<String>()
    val base = result.base
    if (base != null) {
        val steps = result.steps.map { (level, count) ->
            stringResource(
                when (level) {
                    StepLevel.GAME -> R.string.step_game
                    StepLevel.HAND -> R.string.step_hand
                    StepLevel.SCHNEIDER -> R.string.step_schneider
                    StepLevel.SCHNEIDER_ANNOUNCED -> R.string.step_schneider_announced
                    StepLevel.SCHWARZ -> R.string.step_schwarz
                    StepLevel.SCHWARZ_ANNOUNCED -> R.string.step_schwarz_announced
                    StepLevel.OUVERT -> R.string.step_ouvert
                },
                count,
            )
        }
        val matadors = stringResource(if (result.with == true) R.string.with else R.string.without, result.matadors)
        parts += (listOf(matadors) + steps).joinToString(", ")
        val factor = result.steps.lastOrNull()?.count ?: 1
        parts += "$factor × $base = ${result.value}"
    } else {
        parts += stringResource(R.string.null_value, result.value)
    }
    if (result.scored != result.value) parts += stringResource(R.string.counted_as, result.scored)
    if (result.kontra == 2) parts += stringResource(R.string.kontra_factor)
    if (result.kontra == 4) parts += stringResource(R.string.re_factor)
    if (result.bock) parts += stringResource(R.string.bock_factor)
    return parts.joinToString(" · ")
}

@Composable
private fun SeriesResult(view: TableView) {
    val best = view.totals.max()
    val winners = (0..2).filter { view.totals[it] == best }
    Heading(
        when {
            winners.size > 1 -> stringResource(R.string.series_draw)
            winners.single() == HUMAN -> stringResource(R.string.series_won)
            else -> stringResource(R.string.series_lost, playerName(winners.single()))
        },
        Modifier.padding(bottom = 6.dp),
        Palette.gold,
    )
}

@Composable
private fun Points(view: TableView, records: List<Record>) {
    val last = records.lastOrNull() ?: return
    val metrics = LocalMetrics.current
    val best = view.totals.max()
    Row(Modifier.fillMaxWidth()) {
        for (player in 0..2) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                SmallText(playerName(player))
                Text(
                    plain(view.totals[player]),
                    color = if (view.totals[player] == best) Palette.gold else Palette.cream,
                    fontFamily = Bitter,
                    fontWeight = FontWeight.Bold,
                    fontSize = metrics.title,
                )
                val points = last.points[player]
                SmallText(
                    if (points == 0) "±0" else signed(points),
                    color = if (points > 0) Palette.good else if (points < 0) Palette.bad else Palette.muted,
                )
            }
        }
    }
}

/** All games of the series. */
@Composable
internal fun ScoreSheet(view: TableView, records: List<Record>, onClose: () -> Unit) {
    val metrics = LocalMetrics.current
    val list = rememberLazyListState()
    LaunchedEffect(records.size) { if (records.isNotEmpty()) list.scrollToItem(records.lastIndex) }
    Overlay(onClose) {
        Panel(Modifier.align(Alignment.Center).widthIn(max = 720.dp).fillMaxHeight().clickable(enabled = false) { }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(stringResource(R.string.scores))
                    SmallText(
                        stringResource(
                            if (view.config.scoring == Scoring.PUB) R.string.scoring_pub else R.string.scoring_tournament,
                        ),
                    )
                }
                IconAction(R.drawable.ic_close, stringResource(R.string.close), onClose)
            }
            Line("", stringResource(R.string.game), List(3) { playerName(it) }, List(3) { Palette.muted }, bold = true)
            Rule()
            LazyColumn(Modifier.weight(1f), list) {
                items(records, { it.number }) { record ->
                    Line(
                        record.number.toString(),
                        describe(record),
                        record.totals.mapIndexed { player, total ->
                            if (record.points[player] == 0) "·" else plain(total)
                        },
                        record.points.map { if (it > 0) Palette.good else if (it < 0) Palette.bad else Palette.muted },
                    )
                }
            }
            if (records.isEmpty()) SmallText(stringResource(R.string.no_games_yet), Modifier.align(Alignment.CenterHorizontally))
            Rule()
            Line("", stringResource(R.string.total), view.totals.map(::plain), List(3) { Palette.cream }, bold = true)
            if (view.config.games > 0) {
                val left = (view.config.games - records.size).coerceAtLeast(0)
                SmallText(
                    pluralStringResource(R.plurals.games_left, left, left),
                    Modifier.padding(top = metrics.gap / 3),
                )
            }
        }
    }
}

@Composable
private fun describe(record: Record): String {
    val game = record.type?.let { gameName(it) } ?: return stringResource(R.string.passed_out_short)
    return buildList {
        add(game)
        if (record.hand) add(stringResource(R.string.hand))
        if (record.ouvert) add(stringResource(R.string.ouvert))
        if (record.kontra == 2) add("K")
        if (record.kontra == 4) add("R")
        if (record.bock) add("B")
    }.joinToString(" ")
}

@Composable
private fun Line(number: String, game: String, values: List<String>, colours: List<Color>, bold: Boolean = false) {
    val metrics = LocalMetrics.current
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = if (metrics.tablet) 5.dp else 2.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallText(number, Modifier.width(34.dp))
        Text(game, Modifier.weight(1.5f), fontSize = metrics.body, fontWeight = weight, maxLines = 1)
        values.forEachIndexed { player, value ->
            Text(
                value,
                Modifier.weight(1f),
                color = colours[player],
                fontSize = metrics.body,
                fontWeight = weight,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}
