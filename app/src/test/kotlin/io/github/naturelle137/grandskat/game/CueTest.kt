// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import io.github.naturelle137.grandskat.engine.EventKind
import org.junit.Assert.assertEquals
import org.junit.Test

class CueTest {
    @Test
    fun onlyHandsAndCardsAreHeard() {
        val heard = EventKind.entries.associateWith(Cue::of).filterValues { it != null }
        assertEquals(
            mapOf(
                EventKind.PASS to Sound.KNOCK,
                EventKind.TAKE to Sound.SLIDE,
                EventKind.DISCARD to Sound.SLIDE,
                EventKind.CARD to Sound.SLAP,
                EventKind.TRICK to Sound.SWEEP,
            ),
            heard,
        )
    }
}
