package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable

/**
 * One UI's text field: a 52dp pill on a soft grey fill. The hint fades out as you type and a
 * clear button scales in. [clearDescription] is the clear button's TalkBack label.
 */
@Composable
fun ParloTextField(
    state: TextFieldState,
    hint: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = hint },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        decorator = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .padding(start = 20.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    val hintAlpha by animateFloatAsState(
                        if (state.text.isEmpty()) 1f else 0f,
                        ParloMotion.standard(),
                        label = "hint",
                    )
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        // The field carries the label, so TalkBack skips the placeholder.
                        modifier = Modifier.graphicsLayer { alpha = hintAlpha }.clearAndSetSemantics {},
                    )
                    inner()
                }
                AnimatedVisibility(
                    visible = state.text.isNotEmpty(),
                    enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f),
                    exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.6f),
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .pressable(onClick = { state.clearText() }, pressedScale = 0.86f, highlight = true),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = clearDescription,
                            modifier = Modifier.size(20.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    )
}
