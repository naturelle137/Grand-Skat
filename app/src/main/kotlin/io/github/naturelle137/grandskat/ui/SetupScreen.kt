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
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.engine.Config
import io.github.naturelle137.grandskat.engine.Level
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.engine.Scoring

private val LENGTHS = listOf(0, 12, 24, 36)

/** Choices for a new series. */
@Composable
fun SetupScreen(
    mode: Mode,
    config: Config,
    endsSeries: Boolean,
    onChange: (Config) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val metrics = LocalMetrics.current
    Page(modeName(mode), onBack, actions = {
        if (endsSeries && metrics.tablet) SmallText(stringResource(R.string.ends_running_series), Modifier.padding(end = 8.dp))
        SkatButton(stringResource(R.string.start), onStart, primary = true, icon = R.drawable.ic_play)
    }) {
        Row(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = metrics.margin),
            Arrangement.spacedBy(metrics.gap),
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(metrics.gap)) {
                if (mode == Mode.CLASSIC) {
                    Panel(Modifier.fillMaxWidth()) {
                        Heading(stringResource(R.string.level), Modifier.padding(bottom = 8.dp))
                        Choice(Level.entries.map { it to levelName(it) }, config.level, { onChange(config.copy(level = it)) })
                        SmallText(
                            stringArrayResource(R.array.level_hints)[config.level.ordinal],
                            Modifier.padding(top = 8.dp),
                        )
                    }
                } else {
                    Panel(Modifier.fillMaxWidth()) {
                        SmallText(stringArrayResource(R.array.mode_hints)[mode.ordinal], color = Palette.cream)
                    }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Heading(stringResource(R.string.series_length), Modifier.padding(bottom = 8.dp))
                    val endless = stringResource(R.string.endless)
                    Choice(
                        LENGTHS.map { it to if (it == 0) endless else it.toString() },
                        config.games,
                        { onChange(config.copy(games = it)) },
                    )
                }
                if (endsSeries && !metrics.tablet) SmallText(stringResource(R.string.ends_running_series))
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(metrics.gap)) {
                Panel(Modifier.fillMaxWidth()) {
                    Heading(stringResource(R.string.scoring), Modifier.padding(bottom = 8.dp))
                    Choice(
                        listOf(
                            Scoring.SEEGER_FABIAN to stringResource(R.string.tournament),
                            Scoring.PUB to stringResource(R.string.pub),
                        ),
                        config.scoring,
                        { onChange(config.copy(scoring = it)) },
                    )
                    SmallText(
                        stringResource(
                            if (config.scoring == Scoring.PUB) R.string.scoring_pub_hint else R.string.scoring_tournament_hint,
                        ),
                        Modifier.padding(top = 8.dp),
                    )
                }
                Panel(Modifier.fillMaxWidth()) {
                    Toggle(
                        stringResource(R.string.kontra_re),
                        stringResource(R.string.kontra_re_hint),
                        config.kontra,
                        { onChange(config.copy(kontra = it)) },
                    )
                    Rule(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
                    Toggle(
                        stringResource(R.string.bock_rounds),
                        stringResource(R.string.bock_rounds_hint),
                        config.bock,
                        { onChange(config.copy(bock = it)) },
                    )
                }
            }
        }
    }
}
