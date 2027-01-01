// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.GameType

/**
 * The announcements the engine allows, by game and additions: `s` Schneider,
 * `z` Schwarz, `o` Ouvert, in this order.
 */
class Announcements(private val legal: Collection<String>) {
    val games = GameType.entries.filter { game -> SETS.any { allows(game, it) } }

    fun text(game: GameType, flags: String) = "announce:${game.key}:$flags"

    fun allows(game: GameType, flags: String) = text(game, flags) in legal

    /** The fewest additions [game] can have; a high bid may leave only Null Ouvert. */
    fun start(game: GameType) = SETS.first { allows(game, it) }

    /**
     * The additions after switching [flag] on or off. Some include each other
     * (Ouvert in a suit game means Schwarz), so the legal set with the fewest
     * changes counts; what [game] needs stays on. `null`: [flag] is impossible
     * with this game.
     */
    fun toggle(game: GameType, flags: String, flag: Char): String? {
        val sets = SETS.filter { allows(game, it) }
        if (sets.none { flag in it }) return null
        val on = flag !in flags
        return sets.filter { (flag in it) == on }.minByOrNull { set -> "szo".count { (it in set) != (it in flags) } } ?: flags
    }

    private companion object {
        val SETS = listOf("", "s", "z", "o", "sz", "so", "zo", "szo")
    }
}
