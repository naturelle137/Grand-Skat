// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.engine.Contract
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.Level
import io.github.naturelle137.grandskat.engine.Mode

/** Names of suits and cards as printed on the chosen deck. */
@Composable
fun suitName(suit: Int, deck: Deck = LocalDeck.current): String =
    stringArrayResource(if (deck == Deck.GERMAN) R.array.suits_german else R.array.suits)[suit]

@Composable
fun rankName(rank: Int, deck: Deck = LocalDeck.current): String =
    stringArrayResource(if (deck == Deck.GERMAN) R.array.ranks_german else R.array.ranks)[rank]

@Composable
fun cardName(card: Int): String =
    stringResource(R.string.card_name, suitName(Cards.suit(card)), rankName(Cards.rank(card)))

@Composable
fun gameName(game: GameType): String = when (game) {
    GameType.GRAND -> stringResource(R.string.grand)
    GameType.NULL -> stringResource(R.string.null_game)
    else -> suitName(checkNotNull(game.suit))
}

/** E.g. "Herz Hand"; see [announced] for the rest. */
@Composable
fun contractName(contract: Contract): String {
    val parts = buildList {
        add(gameName(contract.game))
        if (contract.hand) add(stringResource(R.string.hand))
        if (contract.ouvert) add(stringResource(R.string.ouvert))
    }
    return parts.joinToString(" ")
}

/** "Schneider angesagt" or "Schwarz angesagt": the declarer needs more than 61. */
@Composable
fun announced(contract: Contract): String? = when {
    contract.schwarz -> stringResource(R.string.schwarz_announced)
    contract.schneider -> stringResource(R.string.schneider_announced)
    else -> null
}

@Composable
fun playerName(player: Int): String = stringArrayResource(R.array.players)[player]

@Composable
fun levelName(level: Level): String = stringArrayResource(R.array.levels)[level.ordinal]

@Composable
fun modeName(mode: Mode): String = stringArrayResource(R.array.modes)[mode.ordinal]
