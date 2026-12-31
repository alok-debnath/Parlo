package io.github.alokdebnath.parlo.feature.incall

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.HazeSourceHost
import io.github.alokdebnath.parlo.core.designsystem.component.KeyboardDismissOnTapOutside
import io.github.alokdebnath.parlo.core.designsystem.component.ProvideBlurEffects
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.telecom.CallController
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Full-screen call UI. Shows over the lock screen, keeps the screen on, turns it off near the
 * ear, and handles the volume keys while a call rings.
 */
@AndroidEntryPoint
class InCallActivity : ComponentActivity() {
    @Inject lateinit var callController: CallController

    @Inject lateinit var settingsRepository: SettingsRepository

    private val viewModel: InCallViewModel by viewModels()
    private var callSettings = CallSettings()
    private var appearance = AppearanceSettings()
    private val proximity by lazy { ProximityLock(this) }

    /** The user went elsewhere (home, another app) while the phone stayed on. */
    private var left = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The call screen is always dark, so its system bars use light icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        answerIfAsked(intent)

        setContent {
            val look = produceState(appearance) {
                settingsRepository.appearance.collect { value = it }
            }.value
            ParloTheme(style = look.themeStyle, darkMode = DarkMode.Dark) {
                ProvideBlurEffects(userEnabled = look.blurEffects) {
                    // What the ⋮ menu blurs behind itself. It costs nothing while the menu is closed.
                    HazeSourceHost(Modifier.fillMaxSize()) {
                        KeyboardDismissOnTapOutside(Modifier.fillMaxSize()) {
                            InCallScreen(onFinished = ::finishAndRemoveTask, viewModel = viewModel)
                        }
                    }
                }
            }
        }

        lifecycleScope.launch { callController.state.collect { closeIfLeft() } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { settingsRepository.callSettings.collect { callSettings = it } }
                launch { viewModel.addCallRequests.collect { openKeypadForNewCall() } }
                launch {
                    combine(callController.state, settingsRepository.callSettings) { calls, settings ->
                        val call = calls.foreground
                        settings.proximityScreenOff &&
                            call != null &&
                            (call.state == CallState.Active || call.state == CallState.Dialing) &&
                            calls.audio.route == AudioRoute.Earpiece
                    }.collect(proximity::hold)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answerIfAsked(intent)
    }

    override fun onStart() {
        super.onStart()
        left = false
        callController.setCallScreenVisible(true)
    }

    override fun onStop() {
        super.onStop()
        callController.setCallScreenVisible(false)
        proximity.hold(false)
        left = !isChangingConfigurations && getSystemService<PowerManager>()?.isInteractive == true
        closeIfLeft()
    }

    /**
     * Closes a call screen the user left once its calls are over. It would otherwise wait in the
     * background and show its last caller for a moment when the next call opens it.
     */
    private fun closeIfLeft() {
        if (left && callController.state.value.calls.isEmpty()) finishAndRemoveTask()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val ringing = callController.state.value.incoming
        if (ringing != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && callSettings.volumeUpAnswers) {
                callController.answer(ringing.id)
            } else {
                silenceRinger()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Suppress("MissingPermission") // The default dialer may silence the ringer.
    private fun silenceRinger() {
        runCatching { getSystemService<TelecomManager>()?.silenceRinger() }
    }

    private fun openKeypadForNewCall() {
        startActivity(Intent(Intent.ACTION_DIAL).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The notification's Answer button opens this screen with the call to answer. */
    private fun answerIfAsked(intent: Intent) {
        intent.getStringExtra(EXTRA_ANSWER_CALL_ID)?.let(callController::answer)
        intent.removeExtra(EXTRA_ANSWER_CALL_ID)
    }

    companion object {
        private const val EXTRA_ANSWER_CALL_ID = "answer_call_id"

        fun intent(context: Context, answerCallId: String? = null): Intent = Intent(context, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .apply { answerCallId?.let { putExtra(EXTRA_ANSWER_CALL_ID, it) } }
    }
}
