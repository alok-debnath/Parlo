package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.mms.MmsBox
import io.github.alokdebnath.parlo.core.mms.PduPersister
import io.github.alokdebnath.parlo.core.mms.pdu.NotificationInd
import io.github.alokdebnath.parlo.core.mms.pdu.NotifyRespInd
import io.github.alokdebnath.parlo.core.mms.pdu.PduHeaders
import io.github.alokdebnath.parlo.core.mms.pdu.PduParser
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A picture message is first only announced, by WAP push: where to fetch it and how big it is.
 * The announcement is stored (it shows as "Tap to download"), and fetched at once unless the user
 * turned automatic download off.
 */
@AndroidEntryPoint
class MmsWapPushReceiver : BroadcastReceiver() {
    @Inject internal lateinit var sender: MmsSender

    @Inject internal lateinit var notifier: MessageNotifier

    @Inject internal lateinit var settings: SettingsRepository

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
        val pending = goAsync()
        scope.launch {
            try {
                // Delivery and read reports for sent messages arrive here too; Parlo doesn't show them yet.
                val notification = PduParser(data).parse() as? NotificationInd ?: return@launch
                if (!MmsSender.isNewAnnouncement(context, notification)) return@launch
                val stored = PduPersister(context).persist(notification, MmsBox.INBOX, subId)
                if (settings.messagingSettings.first().autoDownloadMms) {
                    sender.download(stored)
                } else {
                    notification.transactionId?.let {
                        sender.respond(NotifyRespInd(notification.mmsVersion, it, PduHeaders.STATUS_DEFERRED), subId)
                    }
                    notifier.notifyIncoming(stored)
                }
            } catch (e: Exception) {
                Log.e("MmsWapPush", "Could not handle an MMS announcement", e)
            } finally {
                pending.finish()
            }
        }
    }
}
