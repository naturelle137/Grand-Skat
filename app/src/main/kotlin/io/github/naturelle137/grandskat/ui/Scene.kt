// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import io.github.naturelle137.grandskat.engine.LEFT
import io.github.naturelle137.grandskat.engine.Mode
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where a game is played. [edge] is the height of the far table edge in the
 * background picture.
 */
enum class Scene(val folder: String, val edge: Float) {
    PUB("pub", 0.657f),
    HELL("hell", 0.645f),
    HEAVEN("heaven", 0.695f);

    companion object {
        fun of(mode: Mode) = when (mode) {
            Mode.CLASSIC -> PUB
            Mode.MEPHISTO -> HELL
            Mode.GOD -> HEAVEN
        }
    }
}

/**
 * Positions of the table and the two opponents on a screen of [width] ×
 * [height] pixels. The figures are square pictures (`art/scene.py`).
 */
class Stage(val width: Float, val height: Float) {
    /** Far edge of the table. */
    val edge = 0.655f * height

    /** Side length of a figure's picture. */
    val figure = 0.74f * height

    private fun centre(player: Int) = width / 2 + min(0.315f * width, 0.66f * height) * if (player == LEFT) -1 else 1

    fun figureAt(player: Int) =
        Rect(Offset(centre(player) - figure / 2, edge + 0.022f * height - BOTTOM * figure), Size(figure, figure))

    /** Where the fingers hold the cards. */
    fun hands(player: Int): Offset {
        val (x, y) = if (player == LEFT) 0.512f to 0.772f else 0.482f to 0.752f
        return figureAt(player).run { Offset(left + x * width, top + y * height) }
    }

    /** The part of the figure's picture that lies over its cards. */
    fun fingers(player: Int): Rect = figureAt(player).run {
        Rect(left + FINGERS.left * width, top + FINGERS.top * height, left + FINGERS.right * width, top + FINGERS.bottom * height)
    }

    /** Beside the head, on the inner side. */
    fun mouth(player: Int): Offset = figureAt(player).run {
        Offset(left + width * if (player == LEFT) 0.79f else 0.2f, top + 0.3f * height)
    }

    companion object {
        /** Lower end of the figures in their pictures: the elbows. */
        const val BOTTOM = 0.9f

        /** Cut of `hands-*.webp` in the figure's picture. */
        val FINGERS = Rect(0.3125f, 0.6153f, 0.703f, 0.8594f)
    }
}

private object SceneArt {
    private const val KEPT = 5
    private val images = LinkedHashMap<Triple<Scene, Size, Boolean>, ImageBitmap>(8, 0.75f, true)

    fun cached(scene: Scene, size: Size, people: Boolean) = synchronized(images) { images[Triple(scene, size, people)] }

    /** Paints everything that does not move into one picture. */
    suspend fun render(context: Context, scene: Scene, size: Size, people: Boolean): ImageBitmap =
        cached(scene, size, people) ?: withContext(Dispatchers.Default) {
            paint(context, scene, size, people).asImageBitmap().also {
                synchronized(images) {
                    images[Triple(scene, size, people)] = it
                    if (images.size > KEPT) images.remove(images.keys.first())
                }
            }
        }

    /** Small pictures of a scene need only a part of the pixels. */
    private fun open(context: Context, scene: Scene, name: String, height: Float): Bitmap {
        val options = BitmapFactory.Options().apply { inSampleSize = if (height < 500) 2 else 1 }
        return context.assets.open("scenes/${scene.folder}/$name.webp").use {
            checkNotNull(BitmapFactory.decodeStream(it, null, options))
        }
    }

    private fun paint(context: Context, scene: Scene, size: Size, people: Boolean): Bitmap {
        val w = size.width
        val h = size.height
        val result = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val stage = Stage(w, h)

        // Covers the screen with the table edge at its place.
        val room = open(context, scene, "room", h)
        val rest = 1 - stage.edge / h
        val scale = max(w / room.width, max(stage.edge / (scene.edge * room.height), rest * h / ((1 - scene.edge) * room.height)))
        val left = (w - room.width * scale) / 2
        val top = stage.edge - scene.edge * room.height * scale
        canvas.drawBitmap(room, null, RectF(left, top, left + room.width * scale, top + room.height * scale), paint)
        room.recycle()

        if (people) {
            for ((player, name) in listOf("left", "right").withIndex()) {
                val at = stage.figureAt(player + 1)
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
                val y = at.top + Stage.BOTTOM * at.height
                shadow.shader = RadialGradient(0f, 0f, 1f, 0x99000000.toInt(), 0, Shader.TileMode.CLAMP)
                canvas.save()
                canvas.translate(at.center.x, y - 0.004f * h)
                canvas.scale(0.44f * at.width, 0.055f * h)
                canvas.drawCircle(0f, 0f, 1f, shadow)
                canvas.restore()
                val figure = open(context, scene, name, h)
                // The picture ends at the elbows.
                canvas.drawBitmap(figure, null, RectF(at.left, at.top, at.right, y), paint)
                figure.recycle()
            }
        }
        // Calms the area behind the hand and the name plates.
        paint.shader = LinearGradient(0f, 0.6f * h, 0f, h, 0, 0x8C000000.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0.6f * h, w, h, paint)
        paint.shader = LinearGradient(0f, 0f, 0f, 0.16f * h, 0x80000000.toInt(), 0, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, 0.16f * h, paint)
        return result.copy(Bitmap.Config.HARDWARE, false)?.also { result.recycle() } ?: result
    }
}

/** The room as a full-screen picture, with or without the opponents. */
@Composable
fun Backdrop(scene: Scene, modifier: Modifier = Modifier, people: Boolean = false, dim: Float = 0f) {
    val context = LocalContext.current.applicationContext
    BoxWithConstraints(modifier.fillMaxSize().background(Palette.night)) {
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        // Rather no picture than one for another size, e.g. from before a rotation.
        val image by key(scene, size, people) {
            produceState(SceneArt.cached(scene, size, people)) {
                value = SceneArt.render(context, scene, size, people)
            }
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                image?.let { drawImage(it) }
                if (dim > 0) drawRect(Palette.night, alpha = dim)
            },
        )
    }
}
