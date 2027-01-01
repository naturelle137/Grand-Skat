// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.naturelle137.grandskat.BuildConfig
import io.github.naturelle137.grandskat.R
import io.github.naturelle137.grandskat.SOURCE
import io.github.naturelle137.grandskat.Update
import io.github.naturelle137.grandskat.UpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NOTICES = "THIRD-PARTY-NOTICES.txt"

@Composable
fun AboutScreen(update: Update?, check: UpdateCheck, onCheck: () -> Unit, onBack: () -> Unit) {
    val metrics = LocalMetrics.current
    val open = rememberOpenLink()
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
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                        if (update != null) {
                            UpdateButton(update, Modifier.padding(top = 10.dp))
                        } else {
                            SkatButton(
                                stringResource(if (check == UpdateCheck.RUNNING) R.string.update_running else R.string.update_check),
                                onCheck,
                                Modifier.padding(top = 10.dp),
                                enabled = check != UpdateCheck.RUNNING,
                            )
                            when (check) {
                                UpdateCheck.UP_TO_DATE -> R.string.update_none
                                UpdateCheck.FAILED -> R.string.update_failed
                                else -> null
                            }?.let { SmallText(stringResource(it), Modifier.padding(top = 6.dp)) }
                        }
                    }
                    Text(stringResource(R.string.about_text), Modifier.padding(vertical = 10.dp))
                    SmallText(stringResource(R.string.about_licence), Modifier.padding(bottom = 12.dp))
                    SkatButton(stringResource(R.string.source_code), { open(SOURCE) })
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
