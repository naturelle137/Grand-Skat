// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import android.content.Context
import io.github.naturelle137.grandskat.engine.Config
import io.github.naturelle137.grandskat.engine.EngineJson
import io.github.naturelle137.grandskat.game.Voice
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
    /** Everything that can be heard; the mute switch. */
    val sound: Boolean = true,
    /** The murmur of the room behind the game, only with [sound]. */
    val room: Boolean = true,
    /** Bids and announcements are spoken, only with [sound]. */
    val calls: Boolean = true,
    /** Of the human: [Voice.MAN] or [Voice.WOMAN]. */
    val voice: Voice = Voice.MAN,
    val haptics: Boolean = true,
    /** Looks for a new version once a day. */
    val checkUpdates: Boolean = true,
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

    /** A newer version found earlier, kept for starts without internet. */
    var update: Update?
        get() = prefs.getString("update", null)
            ?.let { runCatching { EngineJson.decodeFromString<Update>(it) }.getOrNull() }
            ?.takeIf { Updates.isNewer(it.version) }
        set(value) = prefs.edit().putString("update", value?.let(EngineJson::encodeToString)).apply()

    /** When GitHub last answered, in milliseconds since 1970. */
    var checked: Long
        get() = prefs.getLong("checked", 0)
        set(value) = prefs.edit().putLong("checked", value).apply()

    /** The running series as written by the engine. */
    var series: String?
        get() = prefs.getString("series", null)
        set(value) = prefs.edit().putString("series", value).apply()
}
