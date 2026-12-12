package io.github.alokdebnath.parlo.core.telecom

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.annotation.RequiresPermission
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Places calls, and handles the special codes typed on the keypad. */
@Singleton
class CallPlacer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accounts: PhoneAccounts,
) {
    /**
     * Places a call to [number]. With [accountId], the call goes through that SIM; without it,
     * Android uses the default SIM or asks.
     */
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun placeCall(number: String, accountId: String? = null) {
        val telecom = context.getSystemService<TelecomManager>() ?: return
        val extras = Bundle()
        accountId?.let(accounts::handle)?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        telecom.placeCall(Uri.fromParts("tel", number, null), extras)
    }

    /** Calls the voicemail number of the default SIM. */
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun placeVoicemailCall() {
        val telecom = context.getSystemService<TelecomManager>() ?: return
        telecom.placeCall(Uri.fromParts("voicemail", "", null), Bundle())
    }

    /**
     * Handles a code such as `*#*#4636#*#*` the moment it is typed, as phone apps do.
     * Returns true when the code was handled and the keypad should clear.
     */
    fun handleSecretCode(input: String): Boolean {
        val match = SECRET_CODE.matchEntire(input) ?: return false
        val telephony = context.getSystemService<TelephonyManager>() ?: return false
        return runCatching { telephony.sendDialerSpecialCode(match.groupValues[1]) }.isSuccess
    }

    private companion object {
        val SECRET_CODE = Regex("""\*#\*#(\d+)#\*#\*""")
    }
}
