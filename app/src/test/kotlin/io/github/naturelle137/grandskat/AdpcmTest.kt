// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import io.github.naturelle137.grandskat.ui.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AdpcmTest {
    /** 440 Hz at half the volume, encoded by FFmpeg. */
    @Test
    fun decodesWhatAnotherProgramEncoded() {
        val tone = Adpcm(checkNotNull(javaClass.getResourceAsStream("/tone-440.wav")).readBytes())
        assertEquals(24000, tone.rate)
        assertEquals(2 * 2041, tone.samples.size)
        // The first samples find the right step size.
        for (i in 20 until tone.samples.size) {
            assertEquals("sample $i", 16384 * sin(2 * PI * 440 * i / 24000), tone.samples[i].toDouble(), 400.0)
        }
    }

    @Test
    fun everyRoomIsALoopWithoutASeam() {
        for (scene in Scene.entries) {
            val sound = Adpcm(File("src/main/assets/sounds/room-${scene.folder}.wav").readBytes()).samples
            val step = { i: Int -> abs(sound[i] - sound[(i + 1) % sound.size]) }
            val largest = (0 until 2000).maxOf { maxOf(step(it), step(sound.size - 2 - it)) }
            assertTrue("$scene", step(sound.lastIndex) <= largest)
        }
    }
}
