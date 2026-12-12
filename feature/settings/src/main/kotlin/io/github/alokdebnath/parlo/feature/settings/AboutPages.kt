package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AboutPage(navigator: SettingsNavigator) {
    val context = LocalContext.current
    val open = rememberIntentLauncher()
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Page(R.string.feature_settings_about, navigator) {
        cardGroup(
            "about",
            rows = listOf(
                { ParloRow(title = stringResource(R.string.feature_settings_version), value = version) },
                {
                    Link(R.string.feature_settings_licence, R.string.feature_settings_licence_summary) {
                        navigator.open(SettingsPage.Licence)
                    }
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_settings_source),
                        subtitle = SOURCE_URL,
                        onClick = { open(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri())) },
                    )
                },
                {
                    Link(R.string.feature_settings_notices, R.string.feature_settings_notices_summary) {
                        navigator.open(SettingsPage.Notices)
                    }
                },
            ),
        )
    }
}

private const val SOURCE_URL = "https://github.com/alok-debnath/Parlo"

/**
 * A bundled text file (the licence, the notices), read off the main thread and shown paragraph
 * by paragraph in one card, so even the long licence scrolls smoothly.
 */
@Composable
internal fun LegalTextPage(title: Int, asset: String, navigator: SettingsNavigator) {
    val context = LocalContext.current
    val unreadable = stringResource(R.string.feature_settings_legal_unreadable)
    val paragraphs by produceState<List<String>?>(null, asset) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(asset).bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n"))
                    .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() }.trim() }
                    .filter { it.isNotEmpty() }
            }.getOrElse { listOf(unreadable) }
        }
    }
    Page(title, navigator, loaded = paragraphs != null) {
        val shown = paragraphs.orEmpty()
        shown.forEachIndexed { index, text ->
            item(key = "p$index", contentType = if (index == shown.size - 1) CARD_END else "paragraph") {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .animateItem()
                        .groupedItem(roundTop = index == 0, roundBottom = index == shown.size - 1)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
    }
}
