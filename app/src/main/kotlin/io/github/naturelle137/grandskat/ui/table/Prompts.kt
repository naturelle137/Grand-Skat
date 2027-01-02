// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.Phase
import io.github.naturelle137.grandskat.engine.TableView
import io.github.naturelle137.grandskat.game.Announcements
import io.github.naturelle137.grandskat.ui.Bitter
import io.github.naturelle137.grandskat.ui.Heading
import io.github.naturelle137.grandskat.ui.LocalDeck
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.Panel
import io.github.naturelle137.grandskat.ui.SkatButton
import io.github.naturelle137.grandskat.ui.SmallText
import io.github.naturelle137.grandskat.ui.gameName
import io.github.naturelle137.grandskat.ui.playerName

/** Width of the small panels; open hands keep clear of them. */
internal fun bidWidth(tablet: Boolean): Dp = if (tablet) 400.dp else 300.dp

/** The question the human has to answer now, in the middle of the table. */
@Composable
internal fun Prompt(view: TableView, chosen: Set<Int>, act: (String) -> Unit, modifier: Modifier = Modifier) {
    val legal = view.legal
    when {
        legal.bid != null -> Question(
            stringResource(R.string.your_bid),
            if (view.bid == 0) null else stringResource(R.string.bid_so_far, view.bid),
            modifier,
        ) {
            SkatButton(stringResource(R.string.pass), { act("pass") }, Modifier.weight(1f))
            SkatButton(legal.bid.toString(), { act("bid:${legal.bid}") }, Modifier.weight(1f), primary = true)
        }
        legal.hold != null -> Question(
            stringResource(R.string.hold_question, legal.hold),
            stringResource(R.string.hold_hint, playerName(bidder(view))),
            modifier,
        ) {
            SkatButton(stringResource(R.string.pass), { act("pass") }, Modifier.weight(1f))
            SkatButton(stringResource(R.string.hold), { act("hold") }, Modifier.weight(1f), primary = true)
        }
        legal.skat -> Question(
            stringResource(R.string.you_play),
            stringResource(R.string.bid_reached, view.bid),
            modifier,
        ) {
            SkatButton(stringResource(R.string.play_hand), { act("hand") }, Modifier.weight(1f))
            SkatButton(stringResource(R.string.take_skat), { act("take") }, Modifier.weight(1f), primary = true)
        }
        legal.discard -> Question(
            stringResource(R.string.discard_title),
            stringResource(R.string.discard_hint, chosen.size),
            modifier,
        ) {
            SkatButton(
                stringResource(R.string.discard),
                { act("discard:${chosen.sorted().joinToString(",")}") },
                Modifier.fillMaxWidth(),
                primary = true,
                enabled = chosen.size == 2,
            )
        }
        legal.announce.isNotEmpty() -> Announce(view, act, modifier)
        legal.kontraQuestion -> Question(stringResource(R.string.kontra_question), null, modifier) {
            SkatButton(stringResource(R.string.no), { act("nokontra") }, Modifier.weight(1f))
            SkatButton(stringResource(R.string.kontra), { act("kontra") }, Modifier.weight(1f), primary = true)
        }
        legal.offer -> Question(
            stringResource(R.string.offer_question),
            stringResource(R.string.offer_hint, playerName(1), playerName(2)) +
                if (view.contract?.game == GameType.NULL) "" else "\n" + stringResource(R.string.offer_schneider),
            modifier,
        ) {
            SkatButton(stringResource(R.string.no), { act("decline") }, Modifier.weight(1f))
            SkatButton(stringResource(R.string.hold), { act("accept") }, Modifier.weight(1f), primary = true)
        }
        legal.reQuestion -> Question(
            stringResource(R.string.re_question),
            view.kontraBy?.let { stringResource(R.string.kontra_by, playerName(it)) },
            modifier,
        ) {
            SkatButton(stringResource(R.string.no), { act("nore") }, Modifier.weight(1f))
            SkatButton(stringResource(R.string.re), { act("re") }, Modifier.weight(1f), primary = true)
        }
    }
}

/** The opponent whose bid the human has to hold. */
private fun bidder(view: TableView): Int = (1..2).maxBy { view.calls[it] ?: -1 }

@Composable
private fun Question(
    title: String,
    hint: String?,
    modifier: Modifier,
    buttons: @Composable RowScope.() -> Unit,
) {
    val tablet = LocalMetrics.current.tablet
    Panel(modifier.widthIn(max = bidWidth(tablet))) {
        Heading(title, Modifier.align(Alignment.CenterHorizontally))
        if (hint != null) SmallText(hint, Modifier.align(Alignment.CenterHorizontally), align = TextAlign.Center)
        Row(
            Modifier.fillMaxWidth().padding(top = if (tablet) 14.dp else 8.dp),
            Arrangement.spacedBy(12.dp),
            content = buttons,
        )
    }
}

/** Choice of the game and of what may be announced with it. */
@Composable
private fun Announce(view: TableView, act: (String) -> Unit, modifier: Modifier) {
    val options = remember(view.legal.announce) { Announcements(view.legal.announce) }
    var game by rememberSaveable(view.number) { mutableStateOf<GameType?>(null) }
    var flags by rememberSaveable(view.number) { mutableStateOf("") }
    val tablet = LocalMetrics.current.tablet
    Panel(modifier.widthIn(max = if (tablet) 620.dp else 480.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Heading(stringResource(if (view.handGame == true) R.string.which_game_hand else R.string.which_game))
            SmallText(stringResource(R.string.bid_reached, view.bid))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            for (option in options.games) {
                GameTile(option, option == game, Modifier.weight(1f)) {
                    game = option
                    flags = options.start(option)
                }
            }
        }
        val chosen = game
        Row(
            Modifier.fillMaxWidth().heightIn(min = LocalMetrics.current.button),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            if (chosen != null) {
                for ((flag, label) in FLAGS) {
                    val next = options.toggle(chosen, flags, flag) ?: continue
                    Flag(stringResource(label), flag in flags) { flags = next }
                }
            }
            Box(Modifier.weight(1f))
            SkatButton(
                stringResource(R.string.announce),
                { chosen?.let { act(options.text(it, flags)) } },
                primary = true,
                enabled = chosen != null && options.allows(chosen, flags),
            )
        }
    }
}

/** Letters of the announcements in the order of the engine. */
private val FLAGS = listOf('s' to R.string.schneider, 'z' to R.string.schwarz, 'o' to R.string.ouvert)

@Composable
private fun GameTile(game: GameType, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalMetrics.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) Palette.gold else Color(0xFFF7F0E2))
            .border(2.dp, if (selected) Palette.cream else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = if (metrics.tablet) 10.dp else 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val suit = game.suit
        val side = if (metrics.tablet) 34.dp else 24.dp
        if (suit != null) {
            Image(painterResource(suitIcon(suit, LocalDeck.current)), null, Modifier.size(side))
        } else {
            Box(Modifier.heightIn(min = side), Alignment.Center) {
                Text(
                    if (game == GameType.GRAND) "G" else "0",
                    color = Palette.night,
                    fontFamily = Bitter,
                    fontWeight = FontWeight.Bold,
                    fontSize = metrics.title * 0.85f,
                )
            }
        }
        Text(
            gameName(game),
            color = Palette.night,
            fontWeight = FontWeight.Bold,
            fontSize = metrics.small,
            maxLines = 1,
        )
    }
}

@Composable
private fun Flag(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (on) Palette.gold else Palette.night)
            .border(1.dp, Palette.line, shape)
            .toggleable(on, role = Role.Checkbox) { onClick() }
            .padding(horizontal = 12.dp),
        Alignment.Center,
    ) {
        Text(
            (if (on) "✓ " else "") + label,
            color = if (on) Palette.night else Palette.cream,
            fontWeight = FontWeight.Medium,
            fontSize = LocalMetrics.current.small,
        )
    }
}

internal fun suitIcon(suit: Int, deck: Deck): Int = when (deck) {
    Deck.TOURNAMENT -> intArrayOf(R.drawable.suit_clubs, R.drawable.suit_spades_green, R.drawable.suit_hearts, R.drawable.suit_diamonds_orange)
    Deck.FRENCH -> intArrayOf(R.drawable.suit_clubs, R.drawable.suit_spades, R.drawable.suit_hearts, R.drawable.suit_diamonds)
    Deck.GERMAN -> intArrayOf(R.drawable.suit_acorns, R.drawable.suit_leaves, R.drawable.suit_hearts, R.drawable.suit_bells)
}[suit]

/** Ends a hopeless game early, if the others agree. Always there: whether it is hopeless is for the human to judge. */
@Composable
internal fun ConcedeButton(view: TableView, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(if (view.declarer == HUMAN) R.string.give_up else R.string.give_away)
    SkatButton(label, onClick, modifier, icon = R.drawable.ic_flag)
}

/** Makes sure that the human meant it, and says who decides. */
@Composable
internal fun ConcedeQuestion(view: TableView, onCancel: () -> Unit, onConcede: () -> Unit, modifier: Modifier = Modifier) {
    val declares = view.declarer == HUMAN
    val hint = when {
        !declares -> stringResource(R.string.give_away_hint, playerName((1..2).first { it != view.declarer }))
        view.hand.size >= FREE_CARDS -> stringResource(R.string.give_up_free_hint)
        else -> stringResource(R.string.give_up_hint)
    }
    Question(stringResource(if (declares) R.string.give_up_question else R.string.give_away_question), hint, modifier) {
        SkatButton(stringResource(R.string.no), onCancel, Modifier.weight(1f))
        SkatButton(stringResource(if (declares) R.string.give_up else R.string.give_away), onConcede, Modifier.weight(1f), primary = true)
    }
}

/** As in `engine/src/concede.rs`. */
private const val FREE_CARDS = 9

/** Kontra may be said at any time before the first own card. */
@Composable
internal fun KontraButton(view: TableView, act: (String) -> Unit, modifier: Modifier = Modifier) {
    if (view.phase == Phase.PLAY && view.legal.kontra && !view.legal.kontraQuestion && view.declarer != HUMAN) {
        SkatButton(stringResource(R.string.kontra), { act("kontra") }, modifier)
    }
}
