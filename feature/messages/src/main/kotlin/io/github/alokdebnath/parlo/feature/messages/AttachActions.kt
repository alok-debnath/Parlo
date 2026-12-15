package io.github.alokdebnath.parlo.feature.messages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.messaging.CaptureFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the + menu's Camera, Contact and Location entries do. */
@Stable
internal class AttachActions(val camera: () -> Unit, val contact: () -> Unit, val location: () -> Unit)

/**
 * The camera, contact picker and location behind the + menu. A photo or a contact card is handed
 * to [onAttach] as a file to attach; the location is added to the end of [draft] as a map link
 * that opens on any phone. The location rationale dialog is shown from here too.
 */
@Composable
internal fun rememberAttachActions(draft: TextFieldState, onAttach: (List<Uri>) -> Unit): AttachActions {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val scope = rememberCoroutineScope()
    val attach by rememberUpdatedState(onAttach)
    val contactUnreadable = stringResource(R.string.feature_messages_attach_contact_unreadable)
    val locationFinding = stringResource(R.string.feature_messages_location_finding)
    val locationFailed = stringResource(R.string.feature_messages_location_failed)
    val locationDenied = stringResource(R.string.feature_messages_location_denied)
    val settingsLabel = stringResource(R.string.feature_messages_permission_open_settings)
    val cameraUnavailable = stringResource(R.string.feature_messages_attach_camera_unavailable)

    // Survives the camera app taking the screen, and the phone ending the process meanwhile.
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val target = photo
        photo = null
        if (taken && target != null) attach(listOf(target))
    }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { picked ->
        if (picked != null) {
            scope.launch {
                val card = withContext(Dispatchers.IO) { ContactCards.fileFor(context, picked) }
                if (card != null) {
                    attach(listOf(card))
                } else {
                    messenger.show(contactUnreadable)
                }
            }
        }
    }

    var explaining by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    fun findLocation() {
        if (finding) return
        finding = true
        messenger.show(locationFinding)
        scope.launch {
            val found = try {
                LocationFinder.current(context)
            } finally {
                finding = false
            }
            if (found == null) {
                messenger.show(locationFailed)
            } else {
                draft.edit {
                    if (length > 0 && asCharSequence().last() != '\n') append('\n')
                    append(LocationFinder.message(found))
                }
            }
        }
    }
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { it }) {
                findLocation()
            } else {
                messenger.show(locationDenied, settingsLabel) { openAppSettings(context) }
            }
        }

    ParloDialog(
        visible = explaining,
        onDismiss = { explaining = false },
        confirmLabel = stringResource(R.string.feature_messages_location_allow),
        onConfirm = {
            askLocation.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        },
        title = stringResource(R.string.feature_messages_location_title),
        text = stringResource(R.string.feature_messages_location_message),
    )

    return remember(context) {
        AttachActions(
            camera = {
                val file = CaptureFiles.create(context, "photo", "jpg")
                val target = CaptureFiles.uriOf(context, file)
                photo = target
                try {
                    takePicture.launch(target)
                } catch (_: ActivityNotFoundException) {
                    photo = null
                    messenger.show(cameraUnavailable)
                }
            },
            contact = {
                try {
                    pickContact.launch(null)
                } catch (_: ActivityNotFoundException) {
                    messenger.show(contactUnreadable)
                }
            },
            location = { if (LocationFinder.hasPermission(context)) findLocation() else explaining = true },
        )
    }
}

/** Opens this app's page in the phone's settings, where a refused permission can be turned on. */
internal fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No settings app to open; the message already says where to look.
    }
}
