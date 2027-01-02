// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.Language
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.Settings
import io.github.naturelle137.grandskat.Speed
import io.github.naturelle137.grandskat.engine.Cards
import io.github.naturelle137.grandskat.game.Voice

/** A few cards that show how the decks differ. */
private val SAMPLE = listOf(
    Cards.of(0, Cards.JACK),
    Cards.of(1, Cards.QUEEN),
    Cards.of(2, Cards.KING),
    Cards.of(3, Cards.ACE),
    Cards.of(1, Cards.TEN),
)

@Composable
fun SettingsScreen(settings: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit) {
    val metrics = LocalMetrics.current
    Page(stringResource(R.string.settings), onBack) {
        Row(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = metrics.margin),
            Arrangement.spacedBy(metrics.gap),
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(metrics.gap)) {
                Panel(Modifier.fillMaxWidth()) {
                    Heading(stringResource(R.string.deck), Modifier.padding(bottom = 8.dp))
                    val names = stringArrayResource(R.array.decks)
                    Choice(Deck.entries.map { it to names[it.ordinal] }, settings.deck, { onChange(settings.copy(deck = it)) })
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                        for (card in SAMPLE) CardFace(card, Modifier.weight(1f))
                    }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Toggle(
                        stringResource(R.string.sound),
                        stringResource(R.string.sound_hint),
                        settings.sound,
                        { onChange(settings.copy(sound = it)) },
                    )
                    Rule(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
                    Toggle(
                        stringResource(R.string.room_sound),
                        stringResource(R.string.room_sound_hint),
                        settings.sound && settings.room,
                        { onChange(settings.copy(room = it)) },
                        enabled = settings.sound,
                    )
                    Rule(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
                    Toggle(
                        stringResource(R.string.calls),
                        stringResource(R.string.calls_hint),
                        settings.sound && settings.calls,
                        { onChange(settings.copy(calls = it)) },
                        enabled = settings.sound,
                    )
                    if (settings.sound && settings.calls) {
                        SmallText(stringResource(R.string.own_voice), Modifier.padding(top = 4.dp, bottom = 6.dp))
                        Choice(
                            listOf(Voice.WOMAN to stringResource(R.string.voice_woman), Voice.MAN to stringResource(R.string.voice_man)),
                            settings.voice,
                            { onChange(settings.copy(voice = it)) },
                        )
                    }
                    if (rememberHasVibrator()) {
                        Rule(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
                        Toggle(
                            stringResource(R.string.haptics),
                            stringResource(R.string.haptics_hint),
                            settings.haptics,
                            { onChange(settings.copy(haptics = it)) },
                        )
                    }
                }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(metrics.gap)) {
                Panel(Modifier.fillMaxWidth()) {
                    Heading(stringResource(R.string.language), Modifier.padding(bottom = 8.dp))
                    // Each language by its own name.
                    Choice(
                        listOf(Language.GERMAN to "Deutsch", Language.ENGLISH to "English"),
                        settings.language,
                        { onChange(settings.copy(language = it)) },
                    )
                }
                Panel(Modifier.fillMaxWidth()) {
                    Heading(stringResource(R.string.speed), Modifier.padding(bottom = 8.dp))
                    val names = stringArrayResource(R.array.speeds)
                    Choice(Speed.entries.map { it to names[it.ordinal] }, settings.speed, { onChange(settings.copy(speed = it)) })
                }
                Panel(Modifier.fillMaxWidth()) {
                    Toggle(
                        stringResource(R.string.confirm_card),
                        stringResource(R.string.confirm_card_hint),
                        settings.confirmCard,
                        { onChange(settings.copy(confirmCard = it)) },
                    )
                }
                Panel(Modifier.fillMaxWidth()) {
                    Toggle(
                        stringResource(R.string.check_updates),
                        stringResource(R.string.check_updates_hint),
                        settings.checkUpdates,
                        { onChange(settings.copy(checkUpdates = it)) },
                    )
                }
            }
        }
    }
}
