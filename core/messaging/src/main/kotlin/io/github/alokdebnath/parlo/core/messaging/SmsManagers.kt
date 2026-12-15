package io.github.alokdebnath.parlo.core.messaging

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/** The SMS manager for [subscriptionId], or for the phone's default SMS SIM when it is null or invalid. */
internal fun Context.smsManager(subscriptionId: Int?): SmsManager {
    val subId = subscriptionId?.takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
        ?: SubscriptionManager.getDefaultSmsSubscriptionId()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = getSystemService(SmsManager::class.java)
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) manager else manager.createForSubscriptionId(subId)
    } else {
        @Suppress("DEPRECATION")
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            SmsManager.getDefault()
        } else {
            SmsManager.getSmsManagerForSubscriptionId(subId)
        }
    }
}
