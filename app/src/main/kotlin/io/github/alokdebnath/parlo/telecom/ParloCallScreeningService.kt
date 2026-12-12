package io.github.alokdebnath.parlo.telecom

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Screens incoming calls for the default phone app: blocks hidden numbers and numbers that are
 * not in contacts, when the user turned those on. Numbers on Android's block list never reach
 * here; the system rejects them first. Blocked calls still appear in Recents as blocked.
 */
@AndroidEntryPoint
class ParloCallScreeningService : CallScreeningService() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var callerInfo: CallerInfoRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, allow())
            return
        }
        scope.launch {
            // Telecom waits only a few seconds for an answer; fail open if anything is slow.
            val block = withTimeoutOrNull(SCREEN_TIMEOUT_MILLIS) { shouldBlock(callDetails) } ?: false
            respondToCall(callDetails, if (block) reject() else allow())
        }
    }

    private suspend fun shouldBlock(details: Call.Details): Boolean {
        val settings = settings.callSettings.first()
        val number = details.handle?.schemeSpecificPart.orEmpty()
        val hidden = details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED || number.isBlank()
        return when {
            hidden -> settings.blockHidden
            settings.blockUnknown -> callerInfo.lookup(number).contactId == null
            else -> false
        }
    }

    private fun allow() = CallResponse.Builder().build()

    private fun reject() = CallResponse.Builder()
        .setDisallowCall(true)
        .setRejectCall(true)
        .setSkipNotification(true)
        .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val SCREEN_TIMEOUT_MILLIS = 3_000L
    }
}
