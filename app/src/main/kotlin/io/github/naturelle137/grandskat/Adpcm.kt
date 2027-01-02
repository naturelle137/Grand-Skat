// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The sound in a mono WAV file with IMA ADPCM, four bits for each sample.
 * Decoding a minute takes a moment; the codecs of Android 8 need seconds.
 */
class Adpcm(wav: ByteArray) {
    val rate: Int
    val samples: ShortArray

    init {
        val file = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        var rate = 0
        var block = 0
        while (file.getInt(at) != DATA) {
            if (file.getInt(at) == FORMAT) {
                require(file.getShort(at + 8).toInt() == IMA && file.getShort(at + 10).toInt() == 1) { "not mono IMA ADPCM" }
                rate = file.getInt(at + 12)
                block = file.getShort(at + 20).toInt()
            }
            at += 8 + file.getInt(at + 4)
        }
        val size = file.getInt(at + 4)
        require(block > HEAD && size % block == 0) { "incomplete block" }
        this.rate = rate
        samples = ShortArray(size / block * (2 * (block - HEAD) + 1))
        var written = 0
        for (start in at + 8 until at + 8 + size step block) {
            // Each block begins with one plain sample and the step size.
            var value = file.getShort(start).toInt()
            var index = wav[start + 2].toInt()
            samples[written++] = value.toShort()
            for (i in start + HEAD until start + block) {
                var code = wav[i].toInt()
                repeat(2) {
                    val step = STEPS[index]
                    var change = step shr 3
                    if (code and 1 != 0) change += step shr 2
                    if (code and 2 != 0) change += step shr 1
                    if (code and 4 != 0) change += step
                    value = (if (code and 8 != 0) value - change else value + change).coerceIn(-32768, 32767)
                    index = (index + if (code and 4 != 0) 2 * (code and 3) + 2 else -1).coerceIn(0, STEPS.lastIndex)
                    samples[written++] = value.toShort()
                    code = code shr 4
                }
            }
        }
    }

    private companion object {
        /** Chunk names "fmt " and "data". */
        const val FORMAT = 0x20746d66
        const val DATA = 0x61746164

        /** Format tag. */
        const val IMA = 0x11

        /** Bytes before the samples of a block. */
        const val HEAD = 4

        /** Given by the format: each step is about a tenth larger than the one before. */
        val STEPS = intArrayOf(
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107,
            118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963,
            1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894,
            6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794,
            32767,
        )
    }
}
