package io.github.alokdebnath.parlo.feature.incall

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.telecom.CallRegistry
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Full-screen call UI. Shown over the lock screen and closed when the last call ends. */
@AndroidEntryPoint
class InCallActivity : ComponentActivity() {
    @Inject lateinit var callRegistry: CallRegistry

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        answerIfAsked(intent)
        setContent {
            ParloTheme { InCallScreen() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                callRegistry.calls.collect { if (it.isEmpty()) finish() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answerIfAsked(intent)
    }

    /** The notification's Answer button opens this screen with the call to answer. */
    private fun answerIfAsked(intent: Intent) {
        intent.getStringExtra(EXTRA_ANSWER_CALL_ID)?.let(callRegistry::answer)
        intent.removeExtra(EXTRA_ANSWER_CALL_ID)
    }

    companion object {
        private const val EXTRA_ANSWER_CALL_ID = "answer_call_id"

        fun intent(context: Context, answerCallId: String? = null): Intent = Intent(context, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .apply { answerCallId?.let { putExtra(EXTRA_ANSWER_CALL_ID, it) } }
    }
}
