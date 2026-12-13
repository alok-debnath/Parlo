package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.callBackdrop
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallStyle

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
                Dot(ActionGreen, 14.dp)
                Dot(ParloRed, 14.dp)
            }
        }

        CallDisplay.PopUp -> Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 16.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(Color.White.copy(alpha = 0.5f), 10.dp)
                Spacer(Modifier.width(5.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Line(18.dp, Color.White.copy(alpha = 0.8f))
                    Line(12.dp, Color.White.copy(alpha = 0.4f), height = 3.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Dot(ActionGreen, 7.dp)
                    Dot(ParloRed, 7.dp)
                }
            }
        }
    }
}

/** A tiny drawing of an incoming call screen in the chosen design. */
@Composable
internal fun CallStylePreview(style: CallStyle) {
    val white = Color.White.copy(alpha = 0.9f)
    val grey = Color.White.copy(alpha = 0.4f)
    if (style == CallStyle.Poster) {
        PosterPreview()
        return
    }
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
                    Dot(ActionGreen, 14.dp)
                    Dot(ParloRed, 14.dp)
                }
            }

            CallStyle.Poster -> Unit

            CallStyle.Classic -> Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
                Line(34.dp, white, height = 6.dp)
                Spacer(Modifier.height(4.dp))
                Line(26.dp, white, height = 6.dp)
                Spacer(Modifier.height(6.dp))
                Line(18.dp, grey)
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        ParloIcons.CaretUp,
                        contentDescription = null,
                        tint = ActionGreen,
                        modifier = Modifier.size(14.dp),
                    )
                    Dot(white, 16.dp)
                    Icon(
                        ParloIcons.CaretDown,
                        contentDescription = null,
                        tint = ParloRed,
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

/** A tiny poster call screen: a photo-like gradient, the name on top, a blurred foot with glass dots. */
@Composable
private fun PosterPreview() {
    val white = Color.White.copy(alpha = 0.9f)
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFFE8935C), Color(0xFFB85C8A), Color(0xFF4A5DA8)))),
    ) {
        // The photo's face, a soft light blob.
        Box(
            Modifier
                .align(Alignment.Center)
                .padding(bottom = 22.dp)
                .size(34.dp)
                .background(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)),
                    CircleShape,
                ),
        )
        Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Line(34.dp, white, height = 6.dp)
            Spacer(Modifier.height(5.dp))
            Line(18.dp, Color.White.copy(alpha = 0.55f))
        }
        // The blur builds up from clear to strong towards the bottom.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF1B1530).copy(alpha = 0.55f),
                            Color(0xFF1B1530).copy(alpha = 0.88f),
                        ),
                    ),
                ),
        )
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            repeat(3) { GlassDot(Color.White.copy(alpha = 0.28f), 11.dp) }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Dot(ParloRed, 13.dp)
        }
    }
}

@Composable
private fun GlassDot(color: Color, size: Dp) {
    Box(
        Modifier.size(
            size,
        ).clip(CircleShape).background(color).border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
    )
}
