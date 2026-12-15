package io.github.alokdebnath.parlo.feature.messages

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.location.LocationManagerCompat
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Where the phone is right now, from the system's own location service (no Google Play Services). */
internal object LocationFinder {
    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasPermission(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
        granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** The current location, or null when no provider is on or none answers within a short wait. */
    @SuppressLint("MissingPermission") // Checked by [hasPermission] before this is called.
    suspend fun current(context: Context): Location? {
        val manager = context.getSystemService<LocationManager>() ?: return null
        // GPS needs the precise permission; with only approximate location it throws.
        val precise = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add("fused")
            if (precise) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        for (provider in providers) {
            val found = try {
                withTimeoutOrNull(WAIT_MILLIS) {
                    suspendCancellableCoroutine<Location?> { continuation ->
                        val signal = CancellationSignal()
                        continuation.invokeOnCancellation { signal.cancel() }
                        LocationManagerCompat.getCurrentLocation(
                            manager,
                            provider,
                            signal,
                            ContextCompat.getMainExecutor(context),
                        ) { continuation.resume(it) }
                    }
                }
            } catch (_: SecurityException) {
                null
            }
            if (found != null) return found
        }
        return null
    }

    /** The message text for [location]: a map link that opens in any phone's maps app or browser. */
    fun message(location: Location): String =
        String.format(Locale.US, "📍 https://maps.google.com/?q=%.6f,%.6f", location.latitude, location.longitude)

    private const val WAIT_MILLIS = 12_000L
}
