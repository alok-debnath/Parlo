package io.github.alokdebnath.parlo.feature.recorder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.recorder.UsbStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val COPIED_MILLIS = 2_000L
private const val PLATFORM_TOOLS_URL = "https://developer.android.com/tools/releases/platform-tools"

/** The Check button's outcome: nothing asked yet, asking, or the answer. */
private enum class CheckResult { None, Checking, Running, NotRunning }

/**
 * How to start the recorder from a computer over USB debugging: steps, two copyable commands,
 * and a check that the recorder answered. For people who cannot or do not want to use wireless
 * debugging, so the Record calls page keeps it as a secondary row.
 */
@Composable
internal fun StartFromComputerSheet(viewModel: RecordingSettingsViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openLink = rememberIntentLauncher()
    var result by remember { mutableStateOf(CheckResult.None) }
    ParloSheet(onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(stringResource(R.string.feature_recorder_computer))
            Body(stringResource(R.string.feature_recorder_computer_intro))
            Body(
                stringResource(
                    R.string.feature_recorder_computer_step,
                    1,
                    stringResource(R.string.feature_recorder_computer_step_tools),
                ),
            )
            ParloButton(
                text = stringResource(R.string.feature_recorder_computer_tools_link),
                onClick = { openLink(Intent(Intent.ACTION_VIEW, Uri.parse(PLATFORM_TOOLS_URL))) },
                style = ButtonStyle.Text,
                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
            )
            Body(
                stringResource(
                    R.string.feature_recorder_computer_step,
                    2,
                    stringResource(R.string.feature_recorder_computer_step_usb),
                ),
            )
            Body(
                stringResource(
                    R.string.feature_recorder_computer_step,
                    3,
                    stringResource(R.string.feature_recorder_computer_step_connect),
                ),
            )
            Body(
                stringResource(
                    R.string.feature_recorder_computer_step,
                    4,
                    stringResource(R.string.feature_recorder_computer_step_run),
                ),
            )
            CommandBlock("adb devices")
            CommandBlock(UsbStart.command(context.packageName))
            // One main action across the width; its answer sits centred under it.
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ParloButton(
                    text = stringResource(R.string.feature_recorder_computer_check),
                    onClick = {
                        result = CheckResult.Checking
                        scope.launch {
                            result = if (viewModel.check()) CheckResult.Running else CheckResult.NotRunning
                        }
                    },
                    style = ButtonStyle.Tonal,
                    enabled = result != CheckResult.Checking,
                    icon = ParloIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedContent(
                    targetState = result,
                    transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                    label = "usb check",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) { shown ->
                    val text = when (shown) {
                        CheckResult.None -> null
                        CheckResult.Checking -> R.string.feature_recorder_computer_checking
                        CheckResult.Running -> R.string.feature_recorder_computer_running
                        CheckResult.NotRunning -> R.string.feature_recorder_computer_not_running
                    }
                    if (text != null) {
                        Text(
                            stringResource(text),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = if (shown == CheckResult.Running) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            Body(stringResource(R.string.feature_recorder_computer_note), muted = true)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Body(text: String, muted: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

/** One command in a monospace, selectable block, with a Copy button under it. */
@Composable
private fun CommandBlock(command: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MILLIS)
            copied = false
        }
    }
    Column(Modifier.padding(horizontal = 20.dp).animateContentSize(ParloMotion.standard())) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SelectionContainer {
                Text(
                    command,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
        AnimatedContent(
            targetState = copied,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "copy",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) { done ->
            ParloButton(
                text = stringResource(
                    if (done) R.string.feature_recorder_computer_copied else R.string.feature_recorder_computer_copy,
                ),
                onClick = {
                    copyCommand(context, command)
                    copied = true
                },
                style = ButtonStyle.Text,
                modifier = Modifier.heightIn(min = 48.dp),
                icon = if (done) ParloIcons.Check else ParloIcons.Copy,
            )
        }
    }
}

/** Android 13 and newer confirm a copy themselves; older versions say nothing, so say it. */
private fun copyCommand(context: Context, command: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("command", command))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.feature_recorder_computer_copied, Toast.LENGTH_SHORT).show()
    }
}
