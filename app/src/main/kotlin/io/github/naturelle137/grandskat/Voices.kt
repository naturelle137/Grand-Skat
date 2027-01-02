// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.SoundPool
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.game.Line
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Says the lines of `assets/voices`, one after the other. There are hundreds, each is short: they
 * are only loaded when it is their turn. Main thread only.
 */
class Voices(private val assets: AssetManager, private val scope: CoroutineScope) {
    private val loaded = Channel<Int>(Channel.UNLIMITED)
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SPEECH))
        .build()
        .apply { setOnLoadCompleteListener { _, sample, _ -> loaded.trySend(sample) } }
    private val waiting = ArrayDeque<Pair<Line, Int>>()
    private var talk: Job? = null

    fun say(line: Line, player: Int) {
        // Whoever hurries through the auction hears the last words only.
        if (waiting.size == 2) waiting.removeFirst()
        waiting += line to player
        if (talk?.isActive == true) return
        talk = scope.launch {
            while (true) {
                val (next, speaker) = waiting.removeFirstOrNull() ?: break
                speak(next, speaker)
            }
        }
    }

    /** Waits until everybody has finished. */
    suspend fun silence() {
        talk?.join()
    }

    /** Stops in the middle of a word. */
    fun hush() {
        waiting.clear()
        talk?.cancel()
    }

    private suspend fun speak(line: Line, player: Int) = withContext(Dispatchers.Default) {
        val sample = assets.openFd("voices/${line.file}").use { pool.load(it, 1) }
        var stream = 0
        try {
            withTimeoutOrNull(PATIENCE) { while (loaded.receive() != sample) { /* one that came too late */ } } ?: return@withContext
            val left = if (player == HUMAN || player == LEFT) 1f else FAR
            val right = if (player != LEFT) 1f else FAR
            stream = pool.play(sample, left, right, 1, 0, 1f)
            delay(line.millis + LATENCY)
            // Done: a speaker that had to wake up first may still be playing the end.
            stream = 0
        } finally {
            pool.stop(stream)
            pool.unload(sample)
        }
    }

    fun close() {
        hush()
        pool.release()
    }

    private companion object {
        /** How loud a player at one side is on the other. */
        const val FAR = 0.6f

        /** Milliseconds for a line to load; then the game goes on without it. */
        const val PATIENCE = 1000L

        /** Milliseconds until the speaker has played what was started. */
        const val LATENCY = 80L
    }
}
