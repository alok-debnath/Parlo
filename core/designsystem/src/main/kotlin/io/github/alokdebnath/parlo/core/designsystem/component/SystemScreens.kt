package io.github.alokdebnath.parlo.core.designsystem.component

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.designsystem.R

/** Opens a system screen, or tells the user this phone has no such screen. */
@Composable
fun rememberIntentLauncher(): (Intent) -> Unit {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val unavailable = stringResource(R.string.core_designsystem_not_available)
    return remember(context, messenger, unavailable) {
        { intent ->
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                messenger.show(unavailable)
            } catch (_: SecurityException) {
                messenger.show(unavailable)
            }
        }
    }
}

/** The activity behind a (possibly wrapped) context, if there is one. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
