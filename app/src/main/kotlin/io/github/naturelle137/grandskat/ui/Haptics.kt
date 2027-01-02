// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lets the fingers feel what the player's own hand does. Goes through the view:
 * that needs no permission and respects the touch feedback setting of the system.
 */
class Haptics(private val view: View, private val scope: CoroutineScope) {
    fun card() {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** Twice, like the sound of it. */
    fun knock() {
        scope.launch {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            delay(KNOCK_GAP)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    private companion object {
        /** As in `art/sounds.py`. */
        const val KNOCK_GAP = 170L
    }
}

/** `null` if the player does not want to feel anything. */
@Composable
fun rememberHaptics(wanted: Boolean): Haptics? {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    return remember(view, wanted) { if (wanted) Haptics(view, scope) else null }
}

/** Most tablets cannot vibrate. */
@Composable
fun rememberHasVibrator(): Boolean {
    val context = LocalContext.current
    return remember { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }
}
