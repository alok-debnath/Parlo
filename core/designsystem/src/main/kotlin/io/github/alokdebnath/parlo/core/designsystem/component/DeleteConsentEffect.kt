package io.github.alokdebnath.parlo.core.designsystem.component

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Asks Android's question about deleting a clip from an earlier install: shows the system dialog
 * for [request] (once, also across rotation) and reports the answer. When [onAnswer] has dealt
 * with it, the caller moves on to the next request, or null.
 */
@Composable
fun DeleteConsentEffect(request: IntentSender?, onAnswer: (granted: Boolean) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val answer by rememberUpdatedState(onAnswer)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        asking = false
        answer(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(request, asking) {
        if (request != null && !asking) {
            asking = true
            launcher.launch(IntentSenderRequest.Builder(request).build())
        }
    }
}
