// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.BuildConfig
import io.github.naturelle137.grandskat.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SOURCE = "https://github.com/naturelle137/Grand-Skat"
private const val NOTICES = "THIRD-PARTY-NOTICES.txt"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val metrics = LocalMetrics.current
    val links = LocalUriHandler.current
    val assets = LocalContext.current.assets
    val notices by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) { assets.open(NOTICES).bufferedReader().use { it.readText().split("\n\n") } }
    }
    Page(stringResource(R.string.about), onBack) {
        Row(Modifier.fillMaxSize().padding(bottom = metrics.margin), Arrangement.spacedBy(metrics.gap)) {
            Column(Modifier.weight(0.8f).verticalScroll(rememberScrollState())) {
                Panel {
                    Heading(stringResource(R.string.app_name), color = Palette.gold)
                    SmallText(stringResource(R.string.version, BuildConfig.VERSION_NAME))
                    Text(stringResource(R.string.about_text), Modifier.padding(vertical = 10.dp))
                    SmallText(stringResource(R.string.about_licence), Modifier.padding(bottom = 12.dp))
                    SkatButton(stringResource(R.string.source_code), {
                        try {
                            links.openUri(SOURCE)
                        } catch (_: IllegalArgumentException) {
                            // No browser on this device.
                        } catch (_: ActivityNotFoundException) {
                            // The same on older versions.
                        }
                    })
                    SmallText(SOURCE.removePrefix("https://"), Modifier.padding(top = 6.dp))
                }
            }
            Panel(Modifier.weight(1.2f).fillMaxHeight()) {
                Heading(stringResource(R.string.third_party), Modifier.padding(bottom = 6.dp))
                LazyColumn { items(notices) { SmallText(it, Modifier.padding(bottom = 8.dp)) } }
            }
        }
    }
}
