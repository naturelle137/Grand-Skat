// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.game

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.naturelle137.grandskat.Speed
import io.github.naturelle137.grandskat.engine.Engine
import io.github.naturelle137.grandskat.engine.EventKind
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.Phase
import io.github.naturelle137.grandskat.engine.Played
import io.github.naturelle137.grandskat.engine.Record
import io.github.naturelle137.grandskat.engine.Session
import io.github.naturelle137.grandskat.engine.TableEvent
import io.github.naturelle137.grandskat.engine.TableView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What a player says at [event], in their own words if [line] is there; [serial] tells two equal
 * calls apart. A remark belongs to [EventKind.FINISH].
 */
data class Speech(val event: TableEvent, val serial: Int, val line: Line?)

/**
 * Runs one series: lets the computer players move, paces everything so that it
 * can be followed, and holds what the table screen shows. [say] speaks an event
 * aloud and returns the words, [comment] does so with a remark, [silence] waits
 * for the end, [hush] cuts it off.
 * Main thread only.
 */
class Table(
    private val session: Session,
    private val scope: CoroutineScope,
    private val speed: () -> Speed,
    private val onCue: (Cue) -> Unit,
    private val say: (TableEvent, TableView) -> Line?,
    private val comment: (Remark) -> Line?,
    private val silence: suspend () -> Unit,
    private val hush: () -> Unit,
    private val onChange: (save: String?) -> Unit,
) {
    /** The state of the game; behind it the pictures below may lag a moment. */
    var view by mutableStateOf(session.view())
        private set

    /** Cards lying on the table, also a complete trick until it is taken. */
    var trick by mutableStateOf(view.trick)
        private set

    /** Who takes the complete trick, while it moves away. */
    var taker by mutableStateOf<Int?>(null)
        private set

    /** Tricks as counted on the table. */
    var tricks by mutableStateOf(view.tricks)
        private set

    /** Finished games; not part of [view], since a long series has many. */
    var records by mutableStateOf(emptyList<Record>())
        private set

    /** Last words of each player. */
    var speech by mutableStateOf<Map<Int, Speech>>(emptyMap())
        private set

    /** The human may act. */
    var awaiting by mutableStateOf(false)
        private set

    /** When [awaiting] became true, in [SystemClock.uptimeMillis]. */
    var turnSince = 0L
        private set

    /** The computer player who has been thinking for a noticeable time. */
    var thinking by mutableStateOf<Int?>(null)
        private set

    /** The finished game may be shown. */
    var settled by mutableStateOf(view.phase.isOver)
        private set

    private val actions = Channel<String>(Channel.CONFLATED)
    private val hurry = Channel<Unit>(Channel.CONFLATED)
    private var loop: Job? = null
    private var serial = 0
    private val remarks = Remarks()

    /** Starts or continues the game; call again after [pause]. */
    fun resume() {
        if (loop?.isActive == true) return
        sync()
        loop = scope.launch { run() }
    }

    /** Stops between two moves, e.g. while the app is in the background. */
    fun pause() {
        loop?.cancel()
        awaiting = false
        thinking = null
        Engine.stop()
    }

    fun close() {
        pause()
        session.close()
    }

    /** A decision of the human; ignored while it is not their turn. */
    fun act(action: String) {
        if (awaiting) actions.trySend(action)
    }

    /** Cuts the current pause short. */
    fun hurry() {
        hurry.trySend(Unit)
    }

    /** Deals the next game once the current one is settled. */
    fun nextDeal() {
        if (!settled || view.over || !session.nextDeal()) return
        speech = emptyMap()
        onCue(Cue(Sound.SHUFFLE))
        sync()
        onChange(session.save())
        resume()
    }

    private fun sync() {
        view = session.view()
        trick = view.trick
        taker = null
        tricks = view.tricks
        records = session.records()
        settled = view.phase.isOver
    }

    private suspend fun run() {
        prepareNext()
        while (!view.phase.isOver) {
            val action = if (view.current == HUMAN) ask().let { if (it == CONCEDE) consult() else it } else think()
            val events = action?.let(session::act)
            if (events == null) continue
            val before = view.phase
            onChange(session.save())
            show(events)
            if (view.phase != before) prepareNext()
        }
        settled = true
    }

    /** Uses the time of card play and of the result to work out the next auction. */
    private fun prepareNext() {
        val last = view.config.games != 0 && view.number >= view.config.games
        if (view.phase == Phase.BIDDING) {
            session.prepare(next = false)
        } else if ((view.phase == Phase.PLAY || view.phase.isOver) && !last) {
            session.prepare(next = true)
        }
    }

    private suspend fun ask(): String? {
        // Nothing to decide with the last card.
        if (view.phase == Phase.PLAY && view.hand.size == 1 && !view.legal.run { kontra || kontraQuestion || reQuestion || offer }) {
            pause(CARD)
            return "play:${view.hand.single()}"
        }
        while (actions.tryReceive().isSuccess) { /* taps from before */ }
        turnSince = SystemClock.uptimeMillis()
        awaiting = true
        return try {
            actions.receive()
        } finally {
            awaiting = false
        }
    }

    private suspend fun think(): String? {
        val pace = if (view.phase == Phase.PLAY) CARD else CALL
        return wait(view.current, pace, session::decide)
    }

    /** Asks the partner, or as declarer the opponents, whether the game may end here. */
    private suspend fun consult(): String? {
        say(TableEvent(EventKind.CONCEDE, HUMAN, 0, emptyList()), view)
        val asked = (1..2).first { it != view.declarer }
        return wait(asked, CALL, session::answer)
    }

    /** The [answer] of [player], not faster than [pace]. */
    private suspend fun wait(player: Int?, pace: Long, answer: suspend () -> String?): String? {
        val start = SystemClock.uptimeMillis()
        val patience = scope.launch {
            delay(900)
            thinking = player
        }
        val action = try {
            answer()
        } finally {
            patience.cancel()
            thinking = null
        }
        // The pause grows with the factor; the time spent thinking does not.
        pause(pace - ((SystemClock.uptimeMillis() - start) / speed().factor.coerceAtLeast(1f)).toLong())
        return action
    }

    private suspend fun show(events: List<TableEvent>) {
        val next = session.view()
        for (event in events) {
            when (event.kind) {
                EventKind.CARD -> {
                    if (trick.size == 3) trick = emptyList()
                    if (trick.isEmpty()) speech = emptyMap()
                    view = next
                    trick = trick + Played(event.player ?: HUMAN, event.cards.single())
                    cue(event, (LANDING * speed().factor).toLong())
                }
                EventKind.TRICK -> {
                    pause(TRICK)
                    taker = event.player
                    cue(event)
                    delay((SWEEP * speed().factor).toLong())
                    trick = emptyList()
                    taker = null
                    tricks = next.tricks
                }
                // The human has said it before the others thought about it.
                EventKind.REVEAL, EventKind.FINISH, EventKind.CONCEDE -> Unit
                EventKind.OFFER, EventKind.AGREE, EventKind.REFUSE -> {
                    // One after the other: two long answers do not fit side by side.
                    event.player?.let { speech = mapOf(it to speech(event, next)) }
                    pause(ANSWER)
                }
                else -> {
                    view = next
                    if (event.kind == EventKind.ANNOUNCE) speech = emptyMap()
                    cue(event)
                    event.player?.let { speech = speech + (it to speech(event, next)) }
                }
            }
        }
        if (view.version != next.version) view = next
        if (next.phase.isOver) {
            records = session.records()
            conclude(swept = events.any { it.kind == EventKind.TRICK })
            trick = emptyList()
        } else if (view.phase != Phase.PLAY && events.any { it.kind == EventKind.WON }) {
            pause(CALL)
        } else if (events.any { it.kind == EventKind.ANNOUNCE }) {
            pause(ANNOUNCE)
        }
    }

    /** The last look at the table before the result, and what the computer players say about it. */
    private suspend fun conclude(swept: Boolean) {
        val said = remarks.about(view)
        if (said.isEmpty()) {
            // A Null game can end before the trick is complete.
            if (view.result?.conceded != true) pause(TRICK)
            return
        }
        // Nobody remarks on the last pass before it is heard.
        if (!swept && pause(CALL)) return
        for (remark in said) {
            val line = comment(remark) ?: break
            speech = mapOf(remark.player to Speech(TableEvent(EventKind.FINISH, remark.player, 0, emptyList()), ++serial, line))
            // The result covers it: also a fast game leaves time to read. Who taps wants the result, not the next remark.
            if (pause((REMARK / speed().factor.coerceAtMost(1f)).toLong())) return
        }
    }

    private fun speech(event: TableEvent, view: TableView) = Speech(event, ++serial, say(event, view))

    /** Lets [event] be heard, a played card only when it reaches the table. */
    private fun cue(event: TableEvent, after: Long = 0) {
        val cue = Cue(Cue.of(event.kind) ?: return, event.player ?: HUMAN)
        if (after == 0L) onCue(cue) else scope.launch { delay(after); onCue(cue) }
    }

    /** Waits this long, and until everybody has finished speaking, or for a tap: then `true`. */
    private suspend fun pause(millis: Long): Boolean = coroutineScope {
        var tapped = false
        while (hurry.tryReceive().isSuccess) { /* taps from before */ }
        val rest = launch {
            delay((millis * speed().factor).toLong())
            silence()
        }
        val tap = launch {
            hurry.receive()
            tapped = true
            rest.cancel()
            hush()
        }
        rest.join()
        tap.cancel()
        tapped
    }

    companion object {
        /** Milliseconds at normal speed. */
        const val CALL = 850L
        const val CARD = 650L
        const val TRICK = 1400L
        const val ANNOUNCE = 1600L
        const val SWEEP = 380L

        /** A card flies for 230; it is nearly there by now, and the speaker takes a moment, too. */
        const val LANDING = 110L
        const val ANSWER = 1500L
        const val REMARK = 1900L

        /** For [act]: the human wants to give up the game. */
        const val CONCEDE = "concede"
    }
}
