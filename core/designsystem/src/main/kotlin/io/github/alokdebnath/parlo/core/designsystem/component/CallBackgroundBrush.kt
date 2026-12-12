package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.alokdebnath.parlo.core.model.CallBackground

/** The gradients behind the call screen, chosen in Settings → Call display. */
object CallBackgroundBrush {
    fun of(background: CallBackground, plain: Color): Brush = when (background) {
        CallBackground.Plain -> Brush.verticalGradient(listOf(plain, plain))
        CallBackground.Dusk -> Brush.verticalGradient(listOf(Color(0xFF2B1D4E), Color(0xFF8E4A7C), Color(0xFFE6866A)))
        CallBackground.Ocean -> Brush.verticalGradient(listOf(Color(0xFF06213F), Color(0xFF0E5C8C), Color(0xFF3FA7C9)))
        CallBackground.Forest -> Brush.verticalGradient(listOf(Color(0xFF0E2A1E), Color(0xFF1F5B3F), Color(0xFF6E9E5A)))
        CallBackground.Ember -> Brush.verticalGradient(listOf(Color(0xFF240B08), Color(0xFF7A1E12), Color(0xFFD7462A)))
    }

    /** Text on the gradients is always light; on Plain it follows the theme. */
    fun isDark(background: CallBackground): Boolean = background != CallBackground.Plain
}
