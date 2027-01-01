// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Mode
import io.github.naturelle137.grandskat.ui.CARD_ASPECT
import io.github.naturelle137.grandskat.ui.CardArt
import io.github.naturelle137.grandskat.ui.LocalMetrics
import io.github.naturelle137.grandskat.ui.Scene
import io.github.naturelle137.grandskat.ui.Stage
import io.github.naturelle137.grandskat.ui.cardName
import io.github.naturelle137.grandskat.ui.decode
import io.github.naturelle137.grandskat.ui.playerName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Darkens or tints a card, its round corners included. */
internal fun DrawScope.shade(colour: Color, alpha: Float) =
    drawRoundRect(colour, alpha = alpha, cornerRadius = CornerRadius(size.width * 0.07f))

private fun DrawScope.card(image: ImageBitmap, centre: Offset, height: Float, angle: Float, pivot: Offset = centre) {
    val size = Size(height * CARD_ASPECT, height)
    withTransform({ rotate(angle, pivot) }) {
        drawImage(
            image,
            dstOffset = IntOffset((centre.x - size.width / 2).toInt(), (centre.y - size.height / 2).toInt()),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** The backs of an opponent's cards between chest and fingers. */
@Composable
internal fun HeldCards(player: Int, count: Int, mode: Mode, stage: Stage) {
    val context = LocalContext.current.applicationContext
    val pictures = CardArt.pictures()
    val scene = Scene.of(mode)
    val fingers by produceState<ImageBitmap?>(null, scene, player) {
        value = withContext(Dispatchers.Default) {
            val side = if (player == LEFT) "left" else "right"
            decode(context.assets, "scenes/${scene.folder}/hands-$side.webp", stage.fingers(player).height.toInt())
        }
    }
    // Its own layer: drawn again only when a card leaves.
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val back = pictures?.back(mode) ?: return@Canvas
        val hands = stage.hands(player)
        val height = 0.185f * stage.height
        val step = if (count > 1) minOf(8.5f, 64f / (count - 1)) else 0f
        for (i in 0 until count) {
            val angle = (i - (count - 1) / 2f) * step + if (player == LEFT) 7f else -7f
            card(back, hands - Offset(0f, height * 0.47f), height, angle, hands + Offset(0f, height * 0.12f))
        }
        if (count > 0) {
            val at = stage.fingers(player)
            fingers?.let {
                drawImage(
                    it,
                    dstOffset = IntOffset(at.left.toInt(), at.top.toInt()),
                    dstSize = IntSize(at.width.toInt(), at.height.toInt()),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

/** An opponent's cards laid open (God Mode, Ouvert), beside the prompts in the middle. */
@Composable
internal fun OpenCards(player: Int, cards: List<Int>, stage: Stage) {
    val pictures = CardArt.pictures()
    val density = LocalDensity.current
    val prompt = with(density) { bidWidth(LocalMetrics.current.tablet).toPx() + 12.dp.toPx() }
    val height = 0.27f * stage.height
    val gaps = cards.size - 1
    // The outer cards lean over by about an eighth of their height.
    val ends = height * (CARD_ASPECT + 0.13f)
    val room = (stage.width - prompt) / 2
    val step = minOf(0.25f * height * CARD_ASPECT, (room - ends) / maxOf(gaps, 1))
    val inset = minOf(stage.figureAt(LEFT).center.x, room - (gaps * step + ends) / 2)
    val middle = if (player == LEFT) inset else stage.width - inset
    val y = stage.edge - 0.1f * stage.height
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        pictures ?: return@Canvas
        cards.forEachIndexed { i, card ->
            val k = i - gaps / 2f
            card(pictures.face(card), Offset(middle + k * step, y + k * k * 0.0011f * stage.height), height, k * 1.6f)
        }
    }
    // The canvas fills the screen; this is where the cards are for screen readers.
    val description = "${playerName(player)}: ${cards.map { cardName(it) }.joinToString()}"
    val width = gaps * step + ends
    Box(
        Modifier
            .offset { IntOffset((middle - width / 2).toInt(), (y - height / 2).toInt()) }
            .size(with(density) { DpSize(width.toDp(), height.toDp()) })
            .semantics { contentDescription = description },
    )
}
