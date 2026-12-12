package io.github.alokdebnath.parlo.feature.search

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether search can read contacts and calls, and the action that fixes it when it cannot. */
internal class SearchAccess(val granted: Boolean, val needsSettings: Boolean, val request: () -> Unit)

private val PERMISSIONS = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)

/**
 * Asks for the permissions; once Android stops showing its dialog (the user chose "don't ask
 * again"), the action opens the app's settings instead. Re-checked when the screen resumes, as
 * the user may grant access in settings.
 */
@Composable
internal fun rememberSearchAccess(): SearchAccess {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasSearchPermissions()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.hasSearchPermissions()
        val activity = context.findActivity()
        blocked = !granted && activity != null && PERMISSIONS.none {
            context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED &&
                activity.shouldShowRequestPermissionRationale(it)
        }
    }
    LifecycleResumeEffect(Unit) {
        granted = context.hasSearchPermissions()
        onPauseOrDispose {}
    }
    return SearchAccess(granted, needsSettings = asked && blocked) {
        if (asked && blocked) {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        } else {
            asked = true
            launcher.launch(PERMISSIONS)
        }
    }
}

private fun Context.hasSearchPermissions() = PERMISSIONS.all {
    checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
