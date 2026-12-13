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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.recorder.UsbStart
import kotlinx.coroutines.delay

private const val COPIED_MILLIS = 2_000L
private const val PLATFORM_TOOLS_URL = "https://developer.android.com/tools/releases/platform-tools"

/**
 * What the computer needs for the Computer way: a link to Android's platform tools, then the two
 * commands to run, each copyable. The setup guide watches for the recorder, so there is no Check
 * button: the step ticks itself off once the command has run.
 */
@Composable
internal fun ComputerCommands(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val openLink = rememberIntentLauncher()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ParloButton(
            text = stringResource(R.string.feature_recorder_computer_tools_link),
            onClick = { openLink(Intent(Intent.ACTION_VIEW, Uri.parse(PLATFORM_TOOLS_URL))) },
            style = ButtonStyle.Text,
            icon = ParloIcons.ArrowSquareOut,
            contentPadding = QuietButtonPadding,
        )
        CommandBlock("adb devices")
        CommandBlock(UsbStart.command(context.packageName))
    }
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
    Column(Modifier.fillMaxWidth().animateContentSize(ParloMotion.standard())) {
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
