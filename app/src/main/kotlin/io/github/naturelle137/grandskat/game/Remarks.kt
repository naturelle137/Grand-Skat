// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Phase
import io.github.naturelle137.grandskat.engine.RIGHT
import io.github.naturelle137.grandskat.engine.TableView
import kotlin.random.Random

/**
 * What a finished game gives the computer players to talk about. `MY_`: the speaker was the
 * declarer, `IN_`: the speaker's side is meant; without either it is the others' bad luck.
 */
enum class Topic {
    GRAND_LOST, MY_GRAND_LOST,
    NULL_LOST, MY_NULL_LOST,
    OVERBID, MY_OVERBID,

    /** 60 : 60. */
    SPLIT, MY_SPLIT,
    SCHNEIDER, IN_SCHNEIDER,
    SCHWARZ, IN_SCHWARZ,

    /** The speaker said Kontra. */
    KONTRA_WON, KONTRA_LOST,

    /** The human said it, and the speaker won with them. */
    KONTRA_PRAISE,

    /** It was said against the speaker, who lost or won. */
    KONTRA_HIT, KONTRA_MOCKED,
    PASSED_OUT,

    /** The declarer's answer to the remark of the other computer player. */
    RETORT;

    /** In [Lines]. */
    val key = name.lowercase().replace('_', '-')
}

data class Remark(val player: Int, val topic: Topic)

/** Gerda and Hinnerk now and then have something to say about the game just played. */
class Remarks(private val random: Random = Random) {
    /** What is said about the finished game of [view], one after the other; often nothing. */
    fun about(view: TableView): List<Remark> {
        val all = possible(view)
        // Schneider happens so often that anything else is more interesting.
        val rare = all.filter { it.topic != Topic.SCHNEIDER && it.topic != Topic.IN_SCHNEIDER }
        val remark = rare.ifEmpty { all }.randomOrNull(random)?.takeIf { random.nextFloat() < CHANCE } ?: return emptyList()
        val loser = view.declarer?.takeIf { it != HUMAN && it != remark.player && view.result?.won == false }
        // Praise for the human is no reason to hit back.
        if (loser == null || remark.topic == Topic.KONTRA_PRAISE || random.nextFloat() >= RETORT_CHANCE) return listOf(remark)
        return listOf(remark, Remark(loser, Topic.RETORT))
    }

    companion object {
        private const val CHANCE = 0.75f
        private const val RETORT_CHANCE = 0.5f

        /** Everything that is true of the finished game of [view], for each who could say it. */
        fun possible(view: TableView): List<Remark> = (LEFT..RIGHT).flatMap { player -> topics(view, player).map { Remark(player, it) } }

        private fun topics(view: TableView, player: Int): List<Topic> {
            // After the last game nobody deals again.
            if (view.phase == Phase.PASSED_OUT) return if (view.over) emptyList() else listOf(Topic.PASSED_OUT)
            val result = view.result ?: return emptyList()
            val contract = view.contract ?: return emptyList()
            val declarer = view.declarer ?: return emptyList()
            val game = contract.game
            val suitOrGrand = game != GameType.NULL
            // Whoever agreed to give up has had the last word, and the rest was not played.
            if (result.conceded || suitOrGrand && view.tricks.sum() < 10) return emptyList()

            val mine = player == declarer
            val won = result.won == mine
            return buildList {
                if (!result.won) {
                    if (game == GameType.GRAND) add(if (mine) Topic.MY_GRAND_LOST else Topic.GRAND_LOST)
                    if (game == GameType.NULL) add(if (mine) Topic.MY_NULL_LOST else Topic.NULL_LOST)
                    if (result.overbid) {
                        add(if (mine) Topic.MY_OVERBID else Topic.OVERBID)
                    } else if (suitOrGrand && result.augen == 60 && !contract.schneider) {
                        add(if (mine) Topic.MY_SPLIT else Topic.SPLIT)
                    }
                }
                if (suitOrGrand) {
                    // Not `result.schneider` and `result.schwarz`: they also count what was only announced.
                    val augen = if (result.won) 120 - result.augen else result.augen
                    val tricks = if (result.won) 10 - view.tricks[declarer] else view.tricks[declarer]
                    if (tricks == 0) {
                        add(if (won) Topic.SCHWARZ else Topic.IN_SCHWARZ)
                    } else if (augen <= 30) {
                        add(if (won) Topic.SCHNEIDER else Topic.IN_SCHNEIDER)
                    }
                }
                if (view.kontraBy != null) when {
                    mine -> add(if (won) Topic.KONTRA_MOCKED else Topic.KONTRA_HIT)
                    player == view.kontraBy -> add(if (won) Topic.KONTRA_WON else Topic.KONTRA_LOST)
                    view.kontraBy == HUMAN && won -> add(Topic.KONTRA_PRAISE)
                }
            }
        }
    }
}
