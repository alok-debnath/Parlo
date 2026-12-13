package io.github.alokdebnath.parlo.feature.recorder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.recorder.VoiceLanguages
import java.util.Locale

/** The name a person reads for a language tag; blank is the phone's own language. */
internal fun languageName(tag: String): String =
    (if (tag.isBlank()) Locale.getDefault() else Locale.forLanguageTag(tag)).getDisplayName(Locale.getDefault())

/**
 * The languages the text-to-speech engine can speak, as a bottom sheet. The first choice follows
 * the phone's language. [voices] is null while the engine has not answered, or if it never does.
 */
@Composable
internal fun VoiceLanguageSheet(
    voices: VoiceLanguages?,
    selectedTag: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ParloSheet(onDismiss) { close ->
        SectionHeader(stringResource(R.string.feature_recorder_assistant_voice_language))
        LazyColumn(Modifier.weight(1f, fill = false)) {
            item(key = "phone") {
                RadioRow(
                    title = stringResource(R.string.feature_recorder_assistant_voice_phone, languageName("")),
                    selected = selectedTag.isBlank(),
                    onSelect = { close { onSelect("") } },
                    subtitle = notInstalled(voices?.followsPhone == false),
                )
            }
            items(voices?.languages.orEmpty(), key = { it.tag }) { language ->
                RadioRow(
                    title = languageName(language.tag),
                    selected = language.tag == selectedTag,
                    onSelect = { close { onSelect(language.tag) } },
                    subtitle = notInstalled(!language.installed),
                )
            }
            if (voices == null) {
                item(key = "none") {
                    Text(
                        text = stringResource(R.string.feature_recorder_assistant_voice_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
        Box(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
    }
}

@Composable
private fun notInstalled(missing: Boolean): String? =
    if (missing) stringResource(R.string.feature_recorder_assistant_voice_not_installed) else null
