// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.R

object Palette {
    val night = Color(0xFF1A100A)
    val panel = Color(0xF7291A10)
    val raised = Color(0xFF3D2918)
    val line = Color(0x40E0A94A)
    val gold = Color(0xFFE9B656)
    val cream = Color(0xFFF7EAD3)
    val muted = Color(0xFFCDB595)
    val good = Color(0xFF9CCB7B)
    val bad = Color(0xFFF08A70)
    val hell = Color(0xFFF0603A)
    val heaven = Color(0xFFA9CBF5)
}

@OptIn(ExperimentalTextApi::class)
private fun bitter(weight: FontWeight) = Font(
    R.font.bitter,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Bitter = FontFamily(bitter(FontWeight.Medium), bitter(FontWeight.Bold))

/**
 * Sizes for the two classes of screens: phones in landscape (about 360 to 430
 * dp high) and tablets (from 600 dp).
 */
class Metrics(height: Int) {
    val tablet = height >= 560
    val title: TextUnit = if (tablet) 30.sp else 22.sp
    val heading: TextUnit = if (tablet) 21.sp else 16.sp
    val body: TextUnit = if (tablet) 17.sp else 14.sp
    val small: TextUnit = if (tablet) 14.sp else 12.sp
    val gap: Dp = if (tablet) 16.dp else 10.dp
    val button: Dp = if (tablet) 54.dp else 44.dp
    val margin: Dp = if (tablet) 28.dp else 16.dp
}

val LocalMetrics = staticCompositionLocalOf { Metrics(800) }

/** The deck chosen in the settings: pictures and names of cards follow it. */
val LocalDeck = staticCompositionLocalOf { Deck.TOURNAMENT }

@Composable
fun SkatTheme(deck: Deck, content: @Composable () -> Unit) {
    val metrics = Metrics(LocalConfiguration.current.screenHeightDp)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.gold,
            onPrimary = Palette.night,
            background = Palette.night,
            onBackground = Palette.cream,
            surface = Palette.panel,
            onSurface = Palette.cream,
        ),
    ) {
        CompositionLocalProvider(
            LocalMetrics provides metrics,
            LocalDeck provides deck,
            LocalTextStyle provides TextStyle(
                color = Palette.cream,
                fontSize = metrics.body,
                lineHeight = metrics.body * 1.4f,
            ),
            content = content,
        )
    }
}
