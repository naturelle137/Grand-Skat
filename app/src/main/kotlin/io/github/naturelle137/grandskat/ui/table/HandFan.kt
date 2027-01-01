// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.ui.CARD_ASPECT
import io.github.naturelle137.grandskat.ui.CardArt
import io.github.naturelle137.grandskat.ui.Palette
import io.github.naturelle137.grandskat.ui.cardName
import io.github.naturelle137.grandskat.ui.picture
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Nobody reacts faster to the start of their turn, in milliseconds. */
private const val REACTION = 200

/** Height of the strip where the gestures of the system begin. */
private val SYSTEM_EDGE = 28.dp

/** Place of a card: middle, turn in degrees. */
internal data class Spot(val centre: Offset, val angle: Float)

/** The arc of the human's cards along the lower edge of a [width] × [height] screen. */
internal class Fan(private val width: Float, private val height: Float, private val count: Int) {
    val cardHeight = 0.42f * height
    val cardWidth = cardHeight * CARD_ASPECT
    private val step = min(0.4f * cardWidth, (min(0.8f * width, 1.5f * height) - cardWidth) / (count - 1).coerceAtLeast(1))

    /** The cards turn about a point far below the screen. */
    private val radius = 2.6f * height
    private val turn = step / radius

    fun spot(index: Float, raised: Float = 0f): Spot {
        val angle = (index - (count - 1) / 2f) * turn
        val r = radius + raised * height
        val top = 0.665f * height
        return Spot(
            Offset(width / 2 + r * sin(angle), top + cardHeight / 2 + radius - r * cos(angle)),
            angle * 180 / PI.toFloat(),
        )
    }

    /** The card under a finger; later cards lie on top. */
    fun hit(at: Offset, raised: (Int) -> Boolean): Int? = (count - 1 downTo 0).firstOrNull { index ->
        val (centre, angle) = spot(index.toFloat(), if (raised(index)) RAISED else 0f)
        val a = -angle * PI.toFloat() / 180
        val d = at - centre
        val x = d.x * cos(a) - d.y * sin(a)
        val y = d.x * sin(a) + d.y * cos(a)
        // Below the screen edge there is no card to miss.
        abs(x) <= cardWidth / 2 && y >= -cardHeight / 2
    }

    companion object {
        const val RAISED = 0.055f
    }
}

/**
 * The human's cards. A finger lifts the card below it and may move on to
 * another one; letting go calls [onTap]. Moving down off the cards cancels.
 * A touch from before the turn, which began at [since], plays no card, and
 * neither does a swipe up from the edge, which is meant for the system.
 */
@Composable
internal fun HandFan(
    cards: List<Int>,
    playable: Set<Int>?,
    raised: Set<Int>,
    marked: Set<Int>,
    width: Float,
    height: Float,
    pace: Float,
    since: () -> Long,
    onTap: (card: Int, from: Spot) -> Unit,
    onMiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fan = remember(width, height, cards.size) { Fan(width, height, cards.size) }
    val pictures = CardArt.pictures()
    var touched by remember(fan) { mutableStateOf<Int?>(null) }
    val current by rememberUpdatedState(cards)
    val lifted by rememberUpdatedState(raised)
    val tap by rememberUpdatedState(onTap)
    val miss by rememberUpdatedState(onMiss)

    Box(
        modifier.fillMaxSize().pointerInput(fan) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun cardAt(at: Offset) = fan.hit(at) { current[it] in lifted }?.let(current::getOrNull)
                touched = cardAt(down.position)
                if (touched == null) {
                    miss()
                    return@awaitEachGesture
                }
                down.consume()
                val atEdge = down.position.y > height - SYSTEM_EDGE.toPx()
                var leaving = false
                while (true) {
                    val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                    // Consumed by nobody here: the system took the gesture over.
                    if (change.isConsumed) break
                    if (atEdge && down.position.y - change.position.y > 2 * viewConfiguration.touchSlop) leaving = true
                    // A swipe upwards keeps the card that was lifted.
                    val over = cardAt(change.position)
                    if (leaving) {
                        touched = null
                    } else if (over != null) {
                        touched = over
                    } else if (change.position.y > height * 0.98f) {
                        touched = null
                    }
                    change.consume()
                    if (!change.pressed) {
                        val card = touched
                        val index = current.indexOf(card)
                        when {
                            card == null || index < 0 -> Unit
                            down.uptimeMillis < since() + REACTION -> miss()
                            else -> tap(card, fan.spot(index.toFloat(), Fan.RAISED))
                        }
                        break
                    }
                }
                touched = null
            }
        },
    ) {
        val density = LocalDensity.current
        cards.forEachIndexed { index, card ->
            key(card) {
                val legal = playable == null || card in playable
                val up = card in raised || card == touched && legal
                val lift by animateFloatAsState(if (up) Fan.RAISED else 0f, tween(110), label = "lift")
                val place by animateFloatAsState(index.toFloat(), tween((220 * pace).toInt()), label = "place")
                val arrival = remember { Animatable(1f) }
                LaunchedEffect(Unit) { arrival.animateTo(0f, tween((260 * pace).toInt(), (index * 28 * pace).toInt())) }
                val name = cardName(card)
                Canvas(
                    with(density) { Modifier.size(fan.cardWidth.toDp(), fan.cardHeight.toDp()) }
                        .graphicsLayer {
                            val spot = fan.spot(place, lift)
                            translationX = spot.centre.x - size.width / 2
                            translationY = spot.centre.y - size.height / 2 + arrival.value * 0.4f * height
                            rotationZ = spot.angle
                            transformOrigin = TransformOrigin.Center
                        }
                        .semantics {
                            contentDescription = name
                            role = Role.Button
                            selected = card in raised
                            if (!legal) disabled()
                            onClick {
                                onTap(card, fan.spot(index.toFloat()))
                                true
                            }
                        },
                ) {
                    pictures?.let { picture(it.face(card)) }
                    if (!legal) shade(Color(0xFF2A1A0E), 0.42f)
                    if (card in marked) shade(Palette.gold, 0.22f)
                }
            }
        }
    }
}
