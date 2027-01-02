// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.engine.Contract
import io.github.naturelle137.grandskat.engine.EventKind
import io.github.naturelle137.grandskat.engine.GameType
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.TableEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** Who speaks; recordings in `assets/voices/<folder>`. The human is [MAN] or [WOMAN]. */
enum class Voice(val folder: String) { GERDA("gerda"), HINNERK("hinnerk"), MAN("man"), WOMAN("woman") }

/** Something said aloud: its words, what they mean in [english] if that is known, and the recording, which lasts [millis]. */
data class Line(val text: String, val english: String?, val file: String, val millis: Long)

/** Everything that can be said: `assets/voices/lines.json`, written by `art/voices.py`. */
class Lines(json: String, private val random: Random = Random) {
    @Serializable
    private class Take(val text: String, val millis: Long, val english: String? = null)

    /** By folder and key. */
    private val takes = Json.decodeFromString<Map<String, Map<String, List<Take>>>>(json)

    /** The last choice by path. */
    private val said = mutableMapOf<String, Int>()

    /** What [voice] says for [key], each time in other words, if there are some. */
    fun next(voice: Voice, key: String): Line? {
        val choices = takes[voice.folder]?.get(key) ?: return null
        val path = "${voice.folder}/$key"
        val i = (said[path]?.plus(1) ?: random.nextInt(choices.size)) % choices.size
        said[path] = i
        return choices[i].run { Line(text, english, "$path-$i.ogg", millis) }
    }

    companion object {
        /** What [event] is called in the list, `null` if nobody speaks. */
        fun key(event: TableEvent, contract: Contract?, declarer: Int?, deck: Deck): String? = when (event.kind) {
            EventKind.BID -> "bid-${event.value}"
            EventKind.HOLD -> "hold"
            EventKind.PASS -> "pass"
            EventKind.WON -> "won"
            EventKind.TAKE -> "take"
            EventKind.ANNOUNCE -> contract?.let { key(it, deck) }
            EventKind.KONTRA -> "kontra"
            EventKind.RE -> "re"
            EventKind.NO_RE -> "no-re"
            EventKind.AGREE -> if (declarer == HUMAN) "accept" else "agree"
            EventKind.OFFER -> "offer"
            EventKind.REFUSE -> "refuse"
            EventKind.CONCEDE -> if (declarer == HUMAN) "give-up" else "give-away"
            // Hand is part of the announcement.
            else -> null
        }

        /** E.g. `clubs-hand-schneider`. Ouvert includes the announcements below it. */
        private fun key(contract: Contract, deck: Deck) = listOfNotNull(
            GERMAN_SUITS[contract.game]?.takeIf { deck == Deck.GERMAN } ?: contract.game.key,
            "hand".takeIf { contract.hand },
            when {
                contract.ouvert -> "ouvert"
                contract.schwarz -> "schwarz"
                contract.schneider -> "schneider"
                else -> null
            },
        ).joinToString("-")

        private val GERMAN_SUITS = mapOf(GameType.CLUBS to "acorns", GameType.SPADES to "leaves", GameType.DIAMONDS to "bells")
    }
}
