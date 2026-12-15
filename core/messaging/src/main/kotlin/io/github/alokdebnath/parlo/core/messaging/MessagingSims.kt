package io.github.alokdebnath.parlo.core.messaging

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** A SIM messages can go out from. */
data class MessagingSim(
    val subscriptionId: Int,
    /** The name the user gave the SIM, or the carrier's. */
    val label: String,
    /** 0 for SIM 1, 1 for SIM 2. */
    val slot: Int,
    /** ARGB colour Android assigns the SIM. */
    val color: Int?,
)

/** The phone's active SIMs. Needs READ_PHONE_STATE, which the default phone app holds; empty without it. */
@Singleton
class MessagingSims @Inject constructor(@ApplicationContext private val context: Context) {
    @SuppressLint("MissingPermission")
    fun active(): List<MessagingSim> = runCatching {
        context.getSystemService<SubscriptionManager>()?.activeSubscriptionInfoList.orEmpty().map {
            MessagingSim(
                subscriptionId = it.subscriptionId,
                label = it.displayName?.toString()?.takeIf(String::isNotBlank) ?: it.carrierName?.toString().orEmpty(),
                slot = it.simSlotIndex,
                color = it.iconTint.takeIf { tint -> tint != 0 },
            )
        }.sortedBy { it.slot }
    }.getOrDefault(emptyList())

    /** The phone's own numbers, as far as its SIMs say; many SIMs don't, so this is often empty. */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun ownNumbers(): List<String> = runCatching {
        val manager = context.getSystemService<SubscriptionManager>() ?: return@runCatching emptyList()
        manager.activeSubscriptionInfoList.orEmpty().mapNotNull { info ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getPhoneNumber(info.subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                info.number
            }
        }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    /** The SIM Android sends texts from unless told otherwise; null when it asks every time. */
    fun defaultForSms(): Int? = SubscriptionManager.getDefaultSmsSubscriptionId()
        .takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
}
