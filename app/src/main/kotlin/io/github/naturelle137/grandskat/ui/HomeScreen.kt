// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.Screen
import io.github.naturelle137.grandskat.Update
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.engine.RIGHT
import io.github.naturelle137.grandskat.ui.table.HeldCards

/** The three ways to play and everything around them. */
@Composable
fun HomeScreen(
    canContinue: Boolean,
    update: Update?,
    onMode: (Mode) -> Unit,
    onContinue: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val metrics = LocalMetrics.current
    Box(Modifier.fillMaxSize()) {
        Backdrop(Scene.PUB, dim = 0.55f)
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = metrics.margin, vertical = metrics.gap),
            Arrangement.spacedBy(metrics.gap),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name),
                    Modifier.weight(1f),
                    color = Palette.gold,
                    fontFamily = Bitter,
                    fontWeight = FontWeight.Bold,
                    fontSize = metrics.title * 1.5f,
                    lineHeight = metrics.title * 1.6f,
                )
                if (update != null) UpdateButton(update, Modifier.padding(end = metrics.gap))
                IconAction(R.drawable.ic_settings, stringResource(R.string.settings), { onOpen(Screen.SETTINGS) })
                IconAction(R.drawable.ic_info, stringResource(R.string.about), { onOpen(Screen.ABOUT) })
            }
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(metrics.gap)) {
                for (mode in Mode.entries) ModeCard(mode, Modifier.weight(1f)) { onMode(mode) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(metrics.gap)) {
                if (canContinue) {
                    SkatButton(
                        stringResource(R.string.continue_series),
                        onContinue,
                        Modifier.weight(1f),
                        primary = true,
                        icon = R.drawable.ic_play,
                    )
                }
                SkatButton(
                    stringResource(R.string.learn),
                    { onOpen(Screen.TUTORIAL) },
                    Modifier.weight(1f),
                    icon = R.drawable.ic_learn,
                )
            }
        }
    }
}

@Composable
private fun ModeCard(mode: Mode, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalMetrics.current
    val shape = RoundedCornerShape(20.dp)
    val accent = when (mode) {
        Mode.CLASSIC -> Palette.gold
        Mode.MEPHISTO -> Palette.hell
        Mode.GOD -> Palette.heaven
    }
    Box(
        modifier
            .fillMaxSize()
            .clip(shape)
            .border(1.5.dp, accent.copy(alpha = 0.7f), shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Backdrop(Scene.of(mode), people = true)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val stage = remember(constraints) { Stage(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()) }
            HeldCards(LEFT, count = 10, mode, stage)
            HeldCards(RIGHT, count = 10, mode, stage)
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0xD9140B06), 1f to Color(0xF2140B06)))
                .padding(metrics.gap)
                .padding(top = metrics.gap * 1.6f),
        ) {
            Heading(modeName(mode), color = accent)
            SmallText(stringArrayResource(R.array.mode_hints)[mode.ordinal], color = Palette.cream)
        }
    }
}
