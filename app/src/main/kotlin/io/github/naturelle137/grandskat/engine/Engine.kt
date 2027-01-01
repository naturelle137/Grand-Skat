// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.engine

import android.content.Context
import android.os.Process
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

internal val EngineJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Rules and computer players, see `engine/`. */
object Engine {
    private const val MODEL = "model/card-play.gcnn"
    private const val MODEL_SHA256 = "6eeb33593eb1e0a8fc91eb2774488a3e9729fb28a45e76b8812e37bf569def75"

    /** Works ahead for a deal without disturbing the table. */
    private val background = Executors.newSingleThreadExecutor {
        // Above 10 Android moves a thread to the one or two background cores.
        Thread({ Process.setThreadPriority(9); it.run() }, "prepare")
    }

    /** What [background] works on or will start next. */
    private val work = AtomicReference<String?>()

    private val loaded = CompletableDeferred<Boolean>()

    /** Loads the neural model once; every other call may come before. */
    suspend fun load(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!loaded.isCompleted) {
            val bytes = context.assets.open(MODEL).use { it.readBytes() }
            loaded.complete(NativeEngine.load(bytes, MODEL_SHA256))
        }
        loaded.await()
    }

    internal suspend fun ready() = loaded.await()

    /**
     * Works out the auction of the current deal (0) or the next one (1).
     * The same work asked for again goes on; anything else is given up.
     */
    internal fun prepare(session: Long, ahead: Int) {
        val wanted = NativeEngine.work(session, ahead) ?: return
        if (wanted == work.get()) return
        stop()
        work.set(wanted)
        background.execute {
            runBlocking { ready() }
            if (work.get() === wanted) {
                NativeEngine.prepare(wanted)
                work.compareAndSet(wanted, null)
            }
        }
    }

    /** Ends what [Session.prepare] started. */
    fun stop() {
        work.set(null)
        NativeEngine.stop()
    }
}

/** One series of games. Release it with [close]. */
class Session private constructor(private val id: Long) : AutoCloseable {
    fun view(): TableView = EngineJson.decodeFromString(checkNotNull(NativeEngine.view(id)))

    /** Every finished game. */
    fun records(): List<Record> = EngineJson.decodeFromString(checkNotNull(NativeEngine.records(id)))

    /** Performs [action]; an illegal one leaves the table unchanged and gives `null`. */
    fun act(action: String): List<TableEvent>? {
        val outcome: Outcome = EngineJson.decodeFromString(NativeEngine.act(id, action) ?: return null)
        return outcome.events.takeIf { outcome.error == null }
    }

    /** The decision of the computer player to move, or an offer to give up; both for [act]. */
    suspend fun decide(): String? = withContext(thinking) {
        Engine.ready()
        NativeEngine.decide(id)
    }

    /** What the computer players say to giving up, as an action for [act]. */
    suspend fun answer(): String? = withContext(thinking) {
        Engine.ready()
        NativeEngine.answer(id)
    }

    /**
     * Lets the computer players think about the auction of this deal or the
     * [next] one in the background; replaces other work.
     */
    fun prepare(next: Boolean) = Engine.prepare(id, if (next) 1 else 0)

    fun nextDeal() = NativeEngine.nextDeal(id)

    fun save(): String? = NativeEngine.save(id)

    override fun close() = NativeEngine.release(id)

    companion object {
        private val thinking = Executors.newSingleThreadExecutor { Thread(it, "thinking") }.asCoroutineDispatcher()

        fun start(config: Config, seed: Long) =
            Session(NativeEngine.create(EngineJson.encodeToString(config), seed).also { check(it != 0L) })

        fun restore(save: String) = NativeEngine.restore(save).takeIf { it != 0L }?.let(::Session)
    }
}
