package io.github.alokdebnath.parlo.feature.recordings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.alokdebnath.parlo.core.designsystem.component.Messenger
import io.github.alokdebnath.parlo.core.designsystem.component.show

/** Shares the clips that are in shared storage (content URIs); paths can't be shared. */
internal fun shareClips(context: Context, locations: List<String>, messenger: Messenger, cantShare: String) {
    val uris = locations.filter { it.startsWith("content://") }.map(Uri::parse)
    if (uris.isEmpty()) {
        messenger.show(cantShare)
        return
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The read grant travels with the clip data, so every target the chooser offers can open it.
    intent.clipData =
        ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        messenger.show(cantShare)
    }
}
