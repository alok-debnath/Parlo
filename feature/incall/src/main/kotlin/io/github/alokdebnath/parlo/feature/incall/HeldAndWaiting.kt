package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.OngoingCall

@Composable
internal fun HeldBanner(held: OngoingCall, state: InCallUiState, onSwap: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(shape).callGlass(shape),
        shape = shape,
        color = callGlassFill(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.feature_incall_on_hold_banner),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(callTitle(held, state.caller(held)), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            }
            ParloButton(
                text = stringResource(R.string.feature_incall_swap),
                onClick = onSwap,
                style = ButtonStyle.Text,
            )
        }
    }
}

@Composable
internal fun CallWaitingCard(waiting: OngoingCall, state: InCallUiState, viewModel: CallActions) {
    val caller = state.caller(waiting)
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp).clip(shape).callGlass(shape),
        shape = shape,
        color = callGlassFill(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name = caller.name, photoUri = caller.photoUri)
                Column {
                    Text(
                        stringResource(R.string.feature_incall_waiting_title),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(callTitle(waiting, caller), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            ParloButton(
                text = stringResource(R.string.feature_incall_hold_and_answer),
                onClick = { viewModel.answer(waiting) },
                modifier = Modifier.fillMaxWidth(),
            )
            ParloButton(
                text = stringResource(R.string.feature_incall_end_and_answer),
                onClick = { viewModel.endAndAnswer(waiting) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Tonal,
                // The overlay fill is opaque on the call screen, so it reads on this glass card.
                backdrop = Backdrop.Overlay,
            )
            ParloButton(
                text = stringResource(R.string.feature_incall_decline),
                onClick = { viewModel.decline(waiting) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Text,
                contentColor = ParloRed,
            )
        }
    }
}
