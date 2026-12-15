package io.github.alokdebnath.parlo.core.messaging

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Reply with a message" when declining a call: Android hands the text to the default SMS app,
 * which sends it without showing anything.
 */
@AndroidEntryPoint
class RespondViaMessageService : Service() {
    @Inject internal lateinit var sending: MessageSending

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        val addresses = intent?.data?.let(MessageAddresses::fromUri).orEmpty()
        if (intent?.action != ACTION || text.isNullOrEmpty() || addresses.isEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scope.launch {
            try {
                sending.send(null, addresses, text)
            } catch (e: Exception) {
                Log.w("RespondViaMessage", "Could not send the reply", e)
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private companion object {
        const val ACTION = "android.intent.action.RESPOND_VIA_MESSAGE"
    }
}
