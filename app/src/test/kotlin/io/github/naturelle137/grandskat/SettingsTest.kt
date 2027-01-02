// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import io.github.naturelle137.grandskat.engine.EngineJson
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    /** As written by 0.3.1. */
    private val old = """{"language":"ENGLISH","deck":"GERMAN","speed":"FAST","confirmCard":true,"checkUpdates":false,
        "table":{"mode":"god","level":"strong","scoring":"pub","kontra":false,"bock":true,"games":12}}"""

    @Test
    fun anUpdateKeepsTheSettingsAndBringsSound() {
        val read = EngineJson.decodeFromString<Settings>(old)
        assertEquals(Language.ENGLISH, read.language)
        assertEquals(12, read.table.games)
        assertEquals(listOf(true, true, true), listOf(read.sound, read.room, read.haptics))
    }

    @Test
    fun theMuteSwitchIsKept() {
        val muted = Settings(sound = false)
        assertEquals(muted, EngineJson.decodeFromString<Settings>(EngineJson.encodeToString(muted)))
    }
}
