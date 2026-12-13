package io.github.alokdebnath.parlo.core.telecom

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

/** The country numbers are dialled in: the SIM's, then the network's, then the language setting's. */
fun phoneCountry(context: Context): String {
    val telephony = context.getSystemService(TelephonyManager::class.java)
    return pickCountry(telephony?.simCountryIso, telephony?.networkCountryIso, Locale.getDefault().country)
}

/** The first non-blank country code, upper-cased; "US" when there is none. */
fun pickCountry(vararg candidates: String?): String =
    candidates.firstOrNull { !it.isNullOrBlank() }?.uppercase(Locale.ROOT) ?: "US"
