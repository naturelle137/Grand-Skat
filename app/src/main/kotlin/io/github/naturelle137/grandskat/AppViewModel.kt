// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.naturelle137.grandskat.engine.Config
import io.github.naturelle137.grandskat.engine.Engine
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.engine.RIGHT
import io.github.naturelle137.grandskat.engine.Session
import io.github.naturelle137.grandskat.engine.TableEvent
import io.github.naturelle137.grandskat.engine.TableView
import io.github.naturelle137.grandskat.game.Cue
import io.github.naturelle137.grandskat.game.Line
import io.github.naturelle137.grandskat.game.Lines
import io.github.naturelle137.grandskat.game.Remark
import io.github.naturelle137.grandskat.game.Sound
import io.github.naturelle137.grandskat.game.Table
import io.github.naturelle137.grandskat.game.Voice
import io.github.naturelle137.grandskat.ui.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom

enum class Screen { HOME, SETUP, TABLE, TUTORIAL, SETTINGS, ABOUT }

enum class UpdateCheck { IDLE, RUNNING, UP_TO_DATE, FAILED }

/** Navigation, settings and the life of the running series. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val sounds = Sounds(app, viewModelScope)
    private val voices = Voices(app.assets, viewModelScope)

    /** `null` until it is read. */
    private var lines: Lines? = null

    var settings by mutableStateOf(store.settings)
        private set

    /** Open screens, the visible one last. */
    var stack by mutableStateOf(listOf(Screen.HOME))
        private set

    /** Mode chosen on the home screen for [Screen.SETUP]. */
    var mode by mutableStateOf(Mode.CLASSIC)
        private set

    var table by mutableStateOf<Table?>(null)
        private set

    /** A series can be continued. */
    var canContinue by mutableStateOf(store.series != null)
        private set

    /** Lesson of the tutorial. */
    var lesson by mutableIntStateOf(store.lesson)
        private set

    /** A newer version to download. */
    var update by mutableStateOf(store.update)
        private set

    var updateCheck by mutableStateOf(UpdateCheck.IDLE)
        private set

    val screen get() = stack.last()

    /** The app is on the screen. */
    private var visible by mutableStateOf(false)

    private var seed = 0L

    /** The series being set up. */
    private var next: Session? = null

    init {
        viewModelScope.launch { Engine.load(app) }
        viewModelScope.launch { snapshotFlow(::room).collect(sounds::enter) }
        viewModelScope.launch {
            lines = withContext(Dispatchers.IO) { Lines(app.assets.open("voices/lines.json").use { it.reader().readText() }) }
        }
    }

    /** The room heard behind the game, also while its settings are open. */
    private fun room(): Scene? {
        val mode = table?.view?.config?.mode
        return if (visible && settings.sound && settings.room && mode != null) Scene.of(mode) else null
    }

    private fun play(cue: Cue) {
        if (visible && settings.sound) sounds.play(cue)
    }

    /** Speaks [event], if somebody is to be heard, and returns the words. */
    private fun say(event: TableEvent, view: TableView): Line? {
        val player = event.player ?: return null
        val key = Lines.key(event, view.contract, view.declarer, settings.deck) ?: return null
        return say(player, key)
    }

    private fun say(remark: Remark) = say(remark.player, remark.topic.key)

    private fun say(player: Int, key: String): Line? {
        val voice = when (player) {
            LEFT -> Voice.GERDA
            RIGHT -> Voice.HINNERK
            else -> settings.voice
        }
        return lines?.next(voice, key)?.also { if (visible && settings.sound && settings.calls) voices.say(it, player) }
    }

    fun toggleSound() = change(settings.copy(sound = !settings.sound))

    fun open(screen: Screen) {
        if (this.screen == screen) return
        // The computer players wait until the human looks at the table again.
        if (this.screen == Screen.TABLE) table?.pause()
        stack = stack + screen
    }

    /** `false` if there is nothing to go back to. */
    fun back(): Boolean {
        if (stack.size == 1) return false
        if (screen == Screen.TABLE) leaveTable()
        voices.hush()
        if (screen == Screen.SETUP) {
            Engine.stop()
            next?.close()
            next = null
        }
        stack = stack.dropLast(1)
        onForeground()
        return true
    }

    fun change(settings: Settings) {
        val before = this.settings
        this.settings = settings
        store.settings = settings
        if (!settings.sound || !settings.calls || settings.voice != before.voice) voices.hush()
        // The new voice introduces itself.
        if (settings.voice != before.voice) say(HUMAN, "won")
    }

    fun reach(lesson: Int) {
        this.lesson = lesson
        store.lesson = lesson
    }

    /** Opens the choices for a new series; its first deal is drawn now. */
    fun setUp(mode: Mode) {
        this.mode = mode
        seed = SecureRandom().nextLong()
        open(Screen.SETUP)
        shuffle()
    }

    /** Changes a choice for the new series. */
    fun choose(table: Config) {
        change(settings.copy(table = table))
        shuffle()
    }

    /** Lets the computer players look at their first cards while the human chooses. */
    private fun shuffle() {
        next?.close()
        next = Session.start(settings.table.copy(mode = mode), seed).also { it.prepare(next = false) }
    }

    fun start() {
        sit(next ?: return)
        next = null
        play(Cue(Sound.SHUFFLE))
    }

    /** Continues the saved series; a damaged one is dropped. */
    fun resume() {
        val session = store.series?.let(Session::restore)
        if (session == null) keep(null) else sit(session)
    }

    private fun sit(session: Session) {
        table?.close()
        keep(session.save())
        table = Table(session, viewModelScope, { settings.speed }, ::play, ::say, ::say, voices::silence, voices::hush, ::keep).also { it.resume() }
        stack = listOf(Screen.HOME, Screen.TABLE)
    }

    private fun keep(save: String?) {
        store.series = save
        canContinue = save != null
    }

    private fun leaveTable() {
        // A finished series leaves nothing to continue.
        if (table?.view?.let { it.over && it.phase.isOver } == true) {
            keep(null)
        }
        table?.close()
        table = null
    }

    /** Once a day, unless the player switched it off; without an answer again at the next start. */
    fun checkUpdatesDaily() {
        val age = System.currentTimeMillis() - store.checked
        // A negative age: the clock was wrong.
        if (settings.checkUpdates && age !in 0 until DAY) checkUpdates(silent = true)
    }

    /** A [silent] check does not report a failure. */
    fun checkUpdates(silent: Boolean = false) {
        if (updateCheck == UpdateCheck.RUNNING) return
        updateCheck = UpdateCheck.RUNNING
        viewModelScope.launch {
            val answer = Updates.newest()
            answer.onSuccess {
                update = it
                store.update = it
                store.checked = System.currentTimeMillis()
            }
            updateCheck = when {
                answer.isSuccess -> UpdateCheck.UP_TO_DATE
                silent -> UpdateCheck.IDLE
                else -> UpdateCheck.FAILED
            }
        }
    }

    fun onStart() {
        visible = true
        onForeground()
    }

    private fun onForeground() {
        if (screen == Screen.TABLE) table?.resume()
        if (screen == Screen.SETUP) next?.prepare(next = false)
    }

    fun onBackground() {
        visible = false
        voices.hush()
        table?.pause()
        Engine.stop()
    }

    override fun onCleared() {
        Engine.stop()
        sounds.close()
        voices.close()
        table?.close()
        next?.close()
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
