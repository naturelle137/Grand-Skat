// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.content.Context
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.util.Log
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.game.Cue
import io.github.naturelle137.grandskat.game.Sound
import io.github.naturelle137.grandskat.ui.Scene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays the samples of `assets/sounds` (`art/sounds.py`). Both kinds lie decoded
 * in memory, so that nothing but mixing is left to do during the game. Main thread only.
 */
class Sounds(context: Context, private val scope: CoroutineScope) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SONIFICATION)).build()
    private val samples = Sound.entries.associateWith { sound ->
        List(TAKES.getValue(sound)) { take ->
            context.assets.openFd("sounds/${sound.name.lowercase()}-$take.ogg").use { pool.load(it, 1) }
        }
    }
    private val last = mutableMapOf<Sound, Int>()
    private val room = Room(context.assets, context.getSystemService(AudioManager::class.java), scope)

    fun play(cue: Cue) {
        // Never the same take twice in a row, if there are others.
        val takes = samples.getValue(cue.sound)
        val take = takes.indices.filter { takes.size == 1 || it != last[cue.sound] }.random()
        last[cue.sound] = take
        val far = if (cue.player == HUMAN) 1f else 0.7f
        val left = if (cue.player == HUMAN || cue.player == LEFT) far else far * 0.5f
        val right = if (cue.player != LEFT) far else far * 0.5f
        // Takes some milliseconds on old devices, just when a card flies.
        scope.launch(Dispatchers.Default) { pool.play(takes[take], left, right, 1, 0, 1f) }
    }

    /** The room that can be heard from now on, `null` for none. */
    fun enter(scene: Scene?) = room.enter(scene)

    fun close() {
        pool.release()
        room.close()
    }

    private companion object {
        /** Files per sound. */
        val TAKES = mapOf(Sound.SHUFFLE to 2, Sound.SLAP to 4, Sound.SLIDE to 2, Sound.SWEEP to 2, Sound.KNOCK to 2)
    }
}

/** The quiet noise of a room. */
private class Room(private val assets: AssetManager, private val audio: AudioManager, scope: CoroutineScope) {
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
        .setOnAudioFocusChangeListener { change ->
            // Where turning down is enough, Android does it without asking.
            hear(wanted.takeIf { change == AudioManager.AUDIOFOCUS_GAIN })
        }
        .build()
    private var wanted: Scene? = null

    /** [wanted] unless another app is to be heard. */
    private var heard: Scene? = null
    private val changed = Channel<Unit>(Channel.CONFLATED)

    private var track: AudioTrack? = null
    private var loaded: Scene? = null
    private var volume = 0

    init {
        scope.launch { while (true) step() }
    }

    fun enter(scene: Scene?) {
        if (scene == wanted) return
        wanted = scene
        val free = scene != null && !othersPlay() &&
            audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!free) audio.abandonAudioFocusRequest(focus)
        // A room that could not be loaded gets another chance.
        if (track == null) loaded = null
        hear(scene.takeIf { free })
    }

    /** Music or a podcast of another app; old players do not say what they play. */
    private fun othersPlay() = audio.activePlaybackConfigurations.any {
        it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == AudioAttributes.USAGE_UNKNOWN
    }

    private fun hear(scene: Scene?) {
        heard = scene
        changed.trySend(Unit)
    }

    /** One small move towards [heard]: louder, softer, the other room, or waiting for a change. */
    private suspend fun step() {
        val scene = heard
        if (scene != null && scene == loaded && volume < LOUD) {
            if (volume == 0) track?.play()
            turn(1)
        } else if (scene != loaded && volume > 0) {
            turn(-3)
            if (volume == 0) track?.pause()
        } else if (scene != null && scene != loaded) {
            load(scene)
        } else {
            changed.receive()
        }
    }

    private suspend fun turn(by: Int) {
        volume = (volume + by).coerceIn(0, LOUD)
        track?.setVolume(VOLUME * volume / LOUD)
        delay(40)
    }

    private suspend fun load(scene: Scene) {
        track?.release()
        track = withContext(Dispatchers.Default) {
            // The game goes on without it.
            runCatching { loop(assets, "sounds/room-${scene.folder}.wav") }.onFailure { Log.w("Sounds", it) }.getOrNull()
        }
        loaded = scene
    }

    fun close() {
        audio.abandonAudioFocusRequest(focus)
        track?.release()
        track = null
    }

    private companion object {
        const val VOLUME = 0.5f

        /** Steps from silence to [VOLUME]. */
        const val LOUD = 40
    }
}

/**
 * Lays a room into memory as a loop without a seam; from then on it costs no more than a sample.
 * (A MediaPlayer decodes all the time and, on Android 8, pauses at each turn.)
 */
private fun loop(assets: AssetManager, path: String): AudioTrack {
    val sound = Adpcm(assets.open(path).use { it.readBytes() })
    val track = AudioTrack.Builder()
        .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sound.rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(2 * sound.samples.size)
        .build()
    track.write(sound.samples, 0, sound.samples.size)
    check(track.setLoopPoints(0, sound.samples.size, -1) == AudioTrack.SUCCESS)
    track.setVolume(0f)
    return track
}

internal fun attributes(content: Int) =
    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(content).build()
