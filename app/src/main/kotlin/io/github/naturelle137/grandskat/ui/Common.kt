// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import android.content.ActivityNotFoundException
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.Update

private val buttonShape = RoundedCornerShape(14.dp)
private val panelShape = RoundedCornerShape(18.dp)

/** Headline in the display face. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, color: Color = Palette.cream) = Text(
    text,
    modifier,
    color = color,
    fontFamily = Bitter,
    fontWeight = FontWeight.Bold,
    fontSize = LocalMetrics.current.heading,
)

@Composable
fun SmallText(text: String, modifier: Modifier = Modifier, color: Color = Palette.muted, align: TextAlign? = null) {
    val size = LocalMetrics.current.small
    Text(text, modifier, color = color, fontSize = size, lineHeight = size * 1.35f, textAlign = align)
}

/** Filled golden ([primary]) or dark button. */
@Composable
fun SkatButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val metrics = LocalMetrics.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val content = if (primary) Palette.night else Palette.cream
    Row(
        modifier
            .heightIn(min = metrics.button)
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.4f
                scaleX = if (pressed) 0.97f else 1f
                scaleY = scaleX
            }
            .background(if (primary) Palette.gold else Palette.raised, buttonShape)
            .border(1.dp, if (primary) Color(0xFFF8DB9A) else Palette.line, buttonShape)
            .clickable(interaction, null, enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (metrics.tablet) 22.dp else 14.dp, vertical = 8.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), content)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            color = content,
            fontFamily = Bitter,
            fontWeight = FontWeight.Bold,
            fontSize = metrics.body,
            textAlign = TextAlign.Center,
        )
    }
}

/** Opens a link in the browser. */
@Composable
fun rememberOpenLink(): (String) -> Unit {
    val links = LocalUriHandler.current
    return remember(links) {
        {
            try {
                links.openUri(it)
            } catch (_: IllegalArgumentException) {
                // No browser on this device.
            } catch (_: ActivityNotFoundException) {
                // The same on older versions.
            }
        }
    }
}

/** Downloads the APK of a newer version with the browser. */
@Composable
fun UpdateButton(update: Update, modifier: Modifier = Modifier) {
    val open = rememberOpenLink()
    SkatButton(
        stringResource(R.string.update_download, update.version),
        { open(update.url) },
        modifier,
        primary = true,
        icon = R.drawable.ic_download,
    )
}

/** Round icon button with a large touch target. */
@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tablet = LocalMetrics.current.tablet
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (tablet) 42.dp else 36.dp)
                .background(Color(0xB3140B06), CircleShape)
                .border(1.dp, Palette.line, CircleShape),
            Alignment.Center,
        ) {
            Icon(painterResource(icon), label, Modifier.size(if (tablet) 23.dp else 20.dp), Palette.cream)
        }
    }
}

/** Dark surface for text over the scene. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .background(Palette.panel, panelShape)
        .border(1.dp, Palette.line, panelShape)
        .padding(LocalMetrics.current.gap),
    content = content,
)

/** One choice out of a few, as a row of equal segments. */
@Composable
fun <T> Choice(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalMetrics.current
    Row(
        modifier
            .fillMaxWidth()
            .background(Palette.night, buttonShape)
            .border(1.dp, Palette.line, buttonShape)
            .padding(3.dp),
    ) {
        for ((value, label) in options) {
            val active = value == selected
            // On phones a long word gets more room instead of a break.
            val share = if (metrics.tablet) 1f else label.split(' ').maxOf { it.length }.coerceAtLeast(7).toFloat()
            Box(
                Modifier
                    .weight(share)
                    .heightIn(min = metrics.button - 6.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (active) Palette.gold else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (active) Palette.night else Palette.cream,
                    fontFamily = Bitter,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontSize = metrics.small * 1.07f,
                    lineHeight = metrics.small * 1.2f,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Switch with a name and an explanation; the whole row reacts. */
@Composable
fun Toggle(
    title: String,
    hint: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .toggleable(checked, enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Heading(title)
            if (hint != null) SmallText(hint)
        }
        Switch(
            checked,
            null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Palette.night,
                checkedTrackColor = Palette.gold,
                uncheckedThumbColor = Palette.muted,
                uncheckedTrackColor = Palette.night,
                uncheckedBorderColor = Palette.muted,
            ),
        )
    }
}

/** A full screen with a title and a way back, over the darkened pub. */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val metrics = LocalMetrics.current
    Box(modifier.fillMaxSize()) {
        Backdrop(Scene.PUB, dim = 0.72f)
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = metrics.margin),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = if (metrics.tablet) 14.dp else 6.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                Text(
                    title,
                    Modifier.weight(1f),
                    style = LocalTextStyle.current.copy(lineHeight = metrics.title * 1.2f),
                    fontFamily = Bitter,
                    fontWeight = FontWeight.Bold,
                    fontSize = metrics.title,
                )
                actions()
            }
            Box(Modifier.weight(1f).fillMaxWidth(), content = content)
        }
    }
}

/** Thin divider. */
@Composable
fun Rule(modifier: Modifier = Modifier) = Box(
    modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = 1.dp, max = 1.dp).background(Palette.line),
)

internal val panelBorder = BorderStroke(1.dp, Palette.line)
