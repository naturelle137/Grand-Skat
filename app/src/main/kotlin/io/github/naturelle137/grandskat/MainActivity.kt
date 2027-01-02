// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.naturelle137.grandskat.engine.Level
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.ui.AboutScreen
import io.github.naturelle137.grandskat.ui.CardArt
import io.github.naturelle137.grandskat.ui.HomeScreen
import io.github.naturelle137.grandskat.ui.SettingsScreen
import io.github.naturelle137.grandskat.ui.SetupScreen
import io.github.naturelle137.grandskat.ui.SkatTheme
import io.github.naturelle137.grandskat.ui.table.TableScreen
import io.github.naturelle137.grandskat.ui.tutorial.TutorialScreen
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()
    private var touches by mutableIntStateOf(0)

    /** German unless the player chose otherwise, whatever the device speaks. */
    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(Store(base).settings.language.tag))
        // Large system fonts must not break the table.
        config.fontScale = config.fontScale.coerceAtMost(1.15f)
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // The volume keys mean the game, even while nothing is to be heard.
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent { SkatTheme(model.settings.deck) { App(model, { touches }, ::recreate) } }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        touches++
    }

    override fun onStart() {
        super.onStart()
        model.onStart()
        model.checkUpdatesDaily()
    }

    override fun onStop() {
        model.onBackground()
        super.onStop()
    }
}

/**
 * Thinking about a card takes longer than the screen stays on. Without any
 * [touches] for some minutes it goes dark all the same.
 */
@Composable
private fun KeepScreenOn(touches: () -> Int) {
    val view = LocalView.current
    LaunchedEffect(view, touches()) {
        view.keepScreenOn = true
        delay(10.minutes)
        view.keepScreenOn = false
    }
    DisposableEffect(view) { onDispose { view.keepScreenOn = false } }
}

@Composable
private fun App(model: AppViewModel, touches: () -> Int, onLanguage: () -> Unit) {
    val back: () -> Unit = { model.back() }
    BackHandler(model.stack.size > 1, back)
    CardArt.Load()
    if (model.screen == Screen.TABLE || model.screen == Screen.TUTORIAL) KeepScreenOn(touches)
    when (model.screen) {
        Screen.HOME -> HomeScreen(
            model.canContinue,
            model.update.takeIf { model.settings.checkUpdates },
            model::setUp,
            model::resume,
            model::open,
        )
        Screen.SETUP -> SetupScreen(model.mode, model.settings.table, model.canContinue, model::choose, model::start, back)
        Screen.TABLE -> model.table?.let { table ->
            key(table) {
                TableScreen(table, model.settings, back, { model.open(Screen.SETTINGS) }, model::toggleSound) {
                    back()
                    model.setUp(table.view.config.mode)
                }
            }
        }
        Screen.TUTORIAL -> TutorialScreen(model.lesson, model::reach, back) {
            back()
            model.choose(model.settings.table.copy(level = Level.ROOKIE))
            model.setUp(Mode.CLASSIC)
        }
        Screen.SETTINGS -> SettingsScreen(model.settings, {
            val language = model.settings.language
            model.change(it)
            if (it.language != language) onLanguage()
        }, back)
        Screen.ABOUT -> AboutScreen(model.update, model.updateCheck, { model.checkUpdates() }, back)
    }
}
