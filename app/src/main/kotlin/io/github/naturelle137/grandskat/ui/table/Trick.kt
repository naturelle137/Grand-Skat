// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.util.lerp
import io.github.naturelle137.grandskat.engine.HUMAN
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Played
import io.github.naturelle137.grandskat.game.Table
import io.github.naturelle137.grandskat.ui.CARD_ASPECT
import io.github.naturelle137.grandskat.ui.CardArt
import io.github.naturelle137.grandskat.ui.Stage
import io.github.naturelle137.grandskat.ui.cardName
import io.github.naturelle137.grandskat.ui.picture

private const val HEIGHT = 0.3f

/** Where a player's card comes to lie; the three overlap a little. */
private fun slot(player: Int, stage: Stage): Spot {
    val u = stage.height
    val middle = Offset(stage.width / 2, 0.415f * u)
    return when (player) {
        HUMAN -> Spot(middle + Offset(0.01f * u, 0.075f * u), 2f)
        LEFT -> Spot(middle + Offset(-0.135f * u, -0.03f * u), -7f)
        else -> Spot(middle + Offset(0.15f * u, -0.035f * u), 6f)
    }
}

/** Where the won cards disappear. */
private fun pile(player: Int, stage: Stage): Offset = when (player) {
    HUMAN -> Offset(stage.width / 2, 1.2f * stage.height)
    LEFT -> Offset(-0.15f * stage.height, 0.75f * stage.height)
    else -> Offset(stage.width + 0.15f * stage.height, 0.75f * stage.height)
}

/**
 * The cards on the table. New ones fly in from their player ([from] for the
 * human), a complete trick goes to its [taker].
 */
@Composable
internal fun Trick(cards: List<Played>, taker: Int?, stage: Stage, pace: Float, from: () -> Spot?) {
    val pictures = CardArt.pictures()
    val density = LocalDensity.current
    val height = HEIGHT * stage.height
    val leaving by animateFloatAsState(
        if (taker == null) 0f else 1f,
        tween(if (taker == null) 0 else (Table.SWEEP * pace).toInt(), easing = FastOutSlowInEasing),
        label = "taker",
    )
    for (played in cards) {
        key(played.card) {
            val start = remember {
                if (played.player == HUMAN) from() ?: Spot(Offset(stage.width / 2, 0.85f * stage.height), 0f)
                else Spot(stage.hands(played.player), 0f)
            }
            val scale = remember { if (played.player == HUMAN) 0.42f / HEIGHT else 0.185f / HEIGHT }
            val arrival = remember { Animatable(0f) }
            LaunchedEffect(Unit) { arrival.animateTo(1f, tween((230 * pace).toInt(), easing = FastOutSlowInEasing)) }
            val end = slot(played.player, stage)
            val name = cardName(played.card)
            Canvas(
                with(density) { Modifier.size((height * CARD_ASPECT).toDp(), height.toDp()) }
                    .graphicsLayer {
                        val t = arrival.value
                        var centre = lerp(start.centre, end.centre, t)
                        if (taker != null) centre = lerp(centre, pile(taker, stage), leaving)
                        translationX = centre.x - size.width / 2
                        translationY = centre.y - size.height / 2
                        rotationZ = lerp(start.angle, end.angle, t)
                        scaleX = lerp(scale, 1f, t) * (1 - 0.35f * leaving)
                        scaleY = scaleX
                    }
                    .semantics { contentDescription = name },
            ) {
                pictures?.let { picture(it.face(played.card)) }
            }
        }
    }
}
