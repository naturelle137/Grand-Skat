// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.content.Context
import io.github.naturelle137.grandskat.engine.Config
import io.github.naturelle137.grandskat.engine.EngineJson
import kotlinx.serialization.Serializable

enum class Language(val tag: String) { GERMAN("de"), ENGLISH("en") }

/** `assets/cards/<folder>`. */
enum class Deck(val folder: String) { TOURNAMENT("french4"), FRENCH("french2"), GERMAN("german") }

/** Factor for every pause and animation. */
enum class Speed(val factor: Float) { SLOW(1.6f), NORMAL(1f), FAST(0.4f) }

@Serializable
data class Settings(
    val language: Language = Language.GERMAN,
    val deck: Deck = Deck.TOURNAMENT,
    val speed: Speed = Speed.NORMAL,
    /** First tap raises a card, the second plays it. */
    val confirmCard: Boolean = false,
    /** Last choice on the "new game" screen. */
    val table: Config = Config(),
)

/** Everything kept between two starts of the app. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("grandskat", Context.MODE_PRIVATE)

    var settings: Settings
        get() = prefs.getString("settings", null)
            ?.let { runCatching { EngineJson.decodeFromString<Settings>(it) }.getOrNull() }
            ?: Settings()
        set(value) = prefs.edit().putString("settings", EngineJson.encodeToString(value)).apply()

    /** Lesson of the tutorial to go on with. */
    var lesson: Int
        get() = prefs.getInt("lesson", 0)
        set(value) = prefs.edit().putInt("lesson", value).apply()

    /** The running series as written by the engine. */
    var series: String?
        get() = prefs.getString("series", null)
        set(value) = prefs.edit().putString("series", value).apply()
}
