// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.EventKind
import io.github.naturelle137.grandskat.engine.HUMAN

/** What the cards and hands at the table can be heard doing. */
enum class Sound { SHUFFLE, SLAP, SLIDE, SWEEP, KNOCK }

/** A [sound] made by [player]. */
data class Cue(val sound: Sound, val player: Int = HUMAN) {
    companion object {
        /** Who passes knocks on the table; bids and announcements are only spoken. */
        fun of(event: EventKind): Sound? = when (event) {
            EventKind.PASS -> Sound.KNOCK
            EventKind.TAKE, EventKind.DISCARD -> Sound.SLIDE
            EventKind.CARD -> Sound.SLAP
            EventKind.TRICK -> Sound.SWEEP
            else -> null
        }
    }
}
