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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.callBackdrop
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallStyle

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

/** A tiny drawing of an incoming call screen in the chosen design. */
@Composable
internal fun CallStylePreview(style: CallStyle) {
    val white = Color.White.copy(alpha = 0.9f)
    val grey = Color.White.copy(alpha = 0.4f)
    Box(Modifier.fillMaxSize().callBackdrop(animate = false)) {
        when (style) {
            CallStyle.OneUi -> Column(
                Modifier.fillMaxSize().padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Line(18.dp, grey)
                Spacer(Modifier.height(10.dp))
                Line(32.dp, white, height = 5.dp)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(30.dp).clip(CircleShape).background(grey))
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Dot(AnswerGreen, 14.dp)
                    Dot(EndRed, 14.dp)
                }
            }

            CallStyle.Classic -> Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
                Line(34.dp, white, height = 6.dp)
                Spacer(Modifier.height(4.dp))
                Line(26.dp, white, height = 6.dp)
                Spacer(Modifier.height(6.dp))
                Line(18.dp, grey)
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = null,
                        tint = AnswerGreen,
                        modifier = Modifier.size(14.dp),
                    )
                    Dot(white, 16.dp)
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = EndRed,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dot(grey, 4.dp)
                    Dot(grey, 4.dp)
                }
            }
        }
    }
}
