package io.github.alokdebnath.parlo.core.telecom

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Opens a WhatsApp chat with a phone number. Offered only when a WhatsApp app is installed and
 * the number can be written the way WhatsApp wants it.
 */
object WhatsApp {
    /** WhatsApp, then WhatsApp Business: the order they are offered in and the first one a single button uses. */
    val PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** The installed WhatsApp apps, in [PACKAGES] order. Needs the `<queries>` entry in the manifest on Android 11+. */
    fun installed(context: Context): List<String> = PACKAGES.filter { isInstalled(context.packageManager, it) }

    /** True for WhatsApp Business, so a single button can name the app it opens. */
    fun isBusiness(pkg: String): Boolean = pkg == PACKAGES[1]

    // One shared answer for every row and screen, refreshed at most once per resume burst. Read
    // and refreshed from the main thread (composition, resume and click handlers); the package
    // manager is asked in the background.
    private val state = MutableStateFlow<List<String>?>(null)
    private var checkedAt = 0L
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The installed apps as a flow every screen shares; [refresh] keeps it current. */
    internal fun installedFlow(context: Context): StateFlow<List<String>?> {
        // The very first answer is worked out at once, so a button that belongs there never
        // pops in a moment after its screen; later checks run in the background.
        if (state.value == null) {
            checkedAt = SystemClock.elapsedRealtime()
            state.value = installed(context)
        }
        return state
    }

    /** Checks the installed apps again, unless that was done a moment ago (several rows resume together). */
    internal fun refresh(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (state.value != null && now - checkedAt < REFRESH_GAP_MILLIS) return
        checkedAt = now
        val app = context.applicationContext
        background.launch { state.value = installed(app) }
    }

    // Whether each number has an international form, by number: worked out once per number for
    // the whole app instead of on every row that shows it. Main thread only.
    private val chattable = LruCache<String, Boolean>(CHATTABLE_CACHE_SIZE)

    /** True when [number] can open a chat; remembered per number. */
    internal fun canChat(context: Context, number: String): Boolean {
        chattable.get(number)?.let { return it }
        return (chatNumber(number, phoneCountry(context)) != null).also { chattable.put(number, it) }
    }

    private const val CHATTABLE_CACHE_SIZE = 200

    // A disabled app counts as missing: it can't open a chat.
    private fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
        info.applicationInfo?.enabled == true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private const val REFRESH_GAP_MILLIS = 1_000L

    /**
     * The digits of [number] in international format without "+" or separators ("919876543210"),
     * which is what wa.me links take, or null when [number] isn't a valid phone number: a short
     * code, a hidden number, a dial string with pauses or codes, or one that fits no country.
     * [region] is the country a number without a country code is dialled in.
     */
    fun chatNumber(number: String, region: String): String? {
        if (number.isBlank() || number.any { it in ",;*#" }) return null
        val util = PhoneNumberUtil.getInstance()
        // "00" is the international prefix almost everywhere, but not in every region's rules
        // (the US dials out with 011), so it is read as "+" before parsing.
        val normalised = number.trim().let { if (it.startsWith("00")) "+" + it.drop(2) else it }
        return try {
            val parsed = util.parse(normalised, region)
            if (!util.isValidNumber(parsed)) return null
            util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164).removePrefix("+")
        } catch (_: NumberParseException) {
            null
        }
    }

    /** The wa.me link for [digits], from [chatNumber]. */
    fun chatUri(digits: String): Uri = Uri.parse("https://wa.me/$digits")

    /**
     * Opens the chat in [pkg] (one of [installed]). If it can't (the app was removed or disabled
     * since the button showed), it says so and the buttons are checked again.
     */
    fun open(context: Context, number: String, pkg: String): Boolean {
        val digits = chatNumber(number, phoneCountry(context))
        val opened = digits != null &&
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, chatUri(digits)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        if (!opened) {
            Toast.makeText(context, R.string.core_telecom_whatsapp_unavailable, Toast.LENGTH_SHORT).show()
            checkedAt = 0L
            refresh(context)
        }
        return opened
    }
}

/**
 * The installed WhatsApp apps, checked again each time the screen resumes so installing or
 * removing one while Parlo is in the background shows up when the user returns.
 */
@Composable
fun rememberWhatsAppInstalled(): List<String> {
    val context = LocalContext.current.applicationContext
    val installed by remember { WhatsApp.installedFlow(context) }.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        WhatsApp.refresh(context)
        onPauseOrDispose {}
    }
    return installed.orEmpty()
}

/**
 * The installed WhatsApp apps that can chat with [number]: empty when none is installed or the
 * number has no international form, so the caller shows nothing.
 */
@Composable
fun rememberWhatsAppFor(number: String): List<String> {
    val context = LocalContext.current
    val installed = rememberWhatsAppInstalled()
    // Without WhatsApp there is nothing to offer, so the number isn't even parsed.
    if (installed.isEmpty()) return installed
    val chattable = remember(number) { WhatsApp.canChat(context, number) }
    return if (chattable) installed else emptyList()
}
