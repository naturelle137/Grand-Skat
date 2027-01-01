// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.naturelle137.grandskat.Deck
import io.github.naturelle137.grandskat.engine.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Width of a card for a height of 1. */
const val CARD_ASPECT = 2f / 3f

/** The decoded pictures of one deck, kept in graphics memory. */
class CardPictures(val deck: Deck, private val faces: List<ImageBitmap>, private val backs: Map<Mode, ImageBitmap>) {
    fun face(card: Int) = faces[card]
    fun back(mode: Mode) = backs.getValue(mode)
}

/** Holds the pictures of the deck in use. */
object CardArt {
    private var loaded by mutableStateOf<CardPictures?>(null)

    /** The pictures of the chosen deck, `null` until they are decoded. */
    @Composable
    fun pictures(): CardPictures? {
        val deck = LocalDeck.current
        return loaded?.takeIf { it.deck == deck }
    }

    /** Decodes the chosen deck; once at the root, since a deck is large. */
    @Composable
    fun Load() {
        val context = LocalContext.current.applicationContext
        val deck = LocalDeck.current
        LaunchedEffect(deck) { load(context, deck) }
    }

    private suspend fun load(context: Context, deck: Deck) {
        if (loaded?.deck == deck) return
        // No card is drawn higher than 42 % of the screen.
        val height = (context.resources.displayMetrics.run { minOf(heightPixels, widthPixels) } * 0.42f).toInt()
        loaded = withContext(Dispatchers.Default) {
            coroutineScope {
                val faces = (0 until 32).map { async { decode(context.assets, "cards/${deck.folder}/$it.webp", height) } }
                val backs = Mode.entries.map { mode ->
                    async { mode to decode(context.assets, "cards/back/${mode.name.lowercase()}.webp", height / 2) }
                }
                CardPictures(deck, faces.awaitAll(), backs.awaitAll().toMap())
            }
        }
    }
}

/**
 * Decodes an asset for graphics memory, at most [height] pixels high. Never
 * give such a bitmap mipmaps: Android 8 aborts when it draws one.
 */
internal fun decode(assets: AssetManager, path: String, height: Int): ImageBitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
    options.inJustDecodeBounds = false
    options.inPreferredConfig = Bitmap.Config.HARDWARE
    if (options.outHeight > height) {
        options.inScaled = true
        options.inDensity = options.outHeight
        options.inTargetDensity = height
    }
    val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
    return checkNotNull(bitmap) { path }.asImageBitmap()
}

/** Fills the drawing area with a picture. */
internal fun DrawScope.picture(image: ImageBitmap) = drawImage(
    image,
    dstOffset = IntOffset.Zero,
    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
    filterQuality = FilterQuality.Medium,
)

/** One card, face up. Give it a height or a width. */
@Composable
fun CardFace(card: Int, modifier: Modifier = Modifier) {
    val pictures = CardArt.pictures()
    val name = cardName(card)
    Canvas(modifier.aspectRatio(CARD_ASPECT).semantics { contentDescription = name }) {
        pictures?.let { picture(it.face(card)) }
    }
}

/** One card, face down. */
@Composable
fun CardBack(mode: Mode, modifier: Modifier = Modifier) {
    val pictures = CardArt.pictures()
    Canvas(modifier.aspectRatio(CARD_ASPECT)) {
        pictures?.let { picture(it.back(mode)) }
    }
}
