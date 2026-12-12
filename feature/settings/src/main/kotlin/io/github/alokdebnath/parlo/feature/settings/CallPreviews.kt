package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.callBackdrop
import io.github.alokdebnath.parlo.core.model.CallBackground
import io.github.alokdebnath.parlo.core.model.CallDisplay

private val AnswerGreen = Color(0xFF3DBE6B)
private val EndRed = Color(0xFFE5484D)

@Composable
private fun Line(width: Dp, color: Color, height: Dp = 4.dp) {
    Box(Modifier.width(width).height(height).clip(CircleShape).background(color))
}

@Composable
private fun Dot(color: Color, size: Dp = 12.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** A tiny drawing of how an incoming call shows while another app is open. */
@Composable
internal fun CallDisplayPreview(display: CallDisplay) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val faint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    when (display) {
        CallDisplay.FullScreen -> Column(
            Modifier.fillMaxSize().padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Line(36.dp, ink, height = 5.dp)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.size(32.dp).clip(CircleShape).background(faint))
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Dot(AnswerGreen, 14.dp)
                Dot(EndRed, 14.dp)
            }
        }

        CallDisplay.PopUp -> Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Line(18.dp, ink)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Dot(AnswerGreen, 8.dp)
                    Dot(EndRed, 8.dp)
                }
            }
            Line(24.dp, faint)
            Line(32.dp, faint)
        }
    }
}

/** A tiny call screen drawn on [background], as it looks during a call. */
@Composable
internal fun CallBackgroundPreview(background: CallBackground) {
    val plain = MaterialTheme.colorScheme.surfaceContainerHighest
    val line = if (background == CallBackground.Plain) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    } else {
        Color.White.copy(alpha = 0.9f)
    }
    Column(
        Modifier.fillMaxSize().callBackdrop(background, plain, animate = false).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Line(32.dp, line, height = 5.dp)
        Spacer(Modifier.height(6.dp))
        Line(20.dp, line.copy(alpha = line.alpha * 0.6f))
        Spacer(Modifier.weight(1f))
        Dot(EndRed, 14.dp)
    }
}
