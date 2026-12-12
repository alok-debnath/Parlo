package io.github.alokdebnath.parlo.core.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The SIMs and other accounts calls can go through. Needs READ_PHONE_STATE, which the default
 * dialer holds; without it, the lists are empty and Telecom picks the account.
 */
@Singleton
class PhoneAccounts @Inject constructor(@ApplicationContext private val context: Context) {
    private val telecom get() = context.getSystemService<TelecomManager>()

    /** Accounts that can place calls, in the order Android lists them. */
    @SuppressLint("MissingPermission")
    fun callCapable(): List<PhoneAccount> = handles().mapNotNull(::describe)

    /** The account Android uses when the user has set a default, or null for "ask every time". */
    @SuppressLint("MissingPermission")
    fun defaultForCalls(): PhoneAccount? = runCatching {
        telecom?.getDefaultOutgoingPhoneAccount("tel")?.let(::describe)
    }.getOrNull()

    fun describe(handle: PhoneAccountHandle): PhoneAccount? {
        val account = runCatching { telecom?.getPhoneAccount(handle) }.getOrNull() ?: return null
        return PhoneAccount(
            id = handle.key,
            label = account.label?.toString().orEmpty(),
            simSlot = simSlot(handle),
            color = account.highlightColor.takeIf { it != 0 },
        )
    }

    fun handle(id: String): PhoneAccountHandle? = handles().firstOrNull { it.key == id }

    @SuppressLint("MissingPermission")
    private fun handles(): List<PhoneAccountHandle> = runCatching { telecom?.callCapablePhoneAccounts }
        .getOrNull()
        .orEmpty()

    @SuppressLint("MissingPermission")
    private fun simSlot(handle: PhoneAccountHandle): Int? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val subscriptionId = context.getSystemService<TelephonyManager>()?.getSubscriptionId(handle)
                ?: return@runCatching null
            context.getSystemService<SubscriptionManager>()
                ?.getActiveSubscriptionInfo(subscriptionId)
                ?.simSlotIndex
        } else {
            handles().indexOf(handle).takeIf { it >= 0 }
        }
    }.getOrNull()

    private val PhoneAccountHandle.key: String
        get() = componentName.flattenToShortString() + "/" + id
}
