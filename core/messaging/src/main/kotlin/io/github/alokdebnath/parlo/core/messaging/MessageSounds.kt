package io.github.alokdebnath.parlo.core.messaging

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The soft sounds of a chat: a swoosh as a message goes, a pop as one arrives in the open chat.
 * Silent when "Sounds" is off in the message settings, and while the phone is on silent or vibrate.
 * The clips are short, so they are loaded once, on first use, and kept.
 */
@Singleton
class MessageSounds @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ready = ConcurrentHashMap.newKeySet<Int>()

    /** A clip asked for while it was still loading, played the moment it is ready. */
    @Volatile private var waiting = 0
    private var pool: SoundPool? = null
    private var sent = 0
    private var received = 0

    fun playSent() = play { sent }

    fun playReceived() = play { received }

    private fun play(sound: () -> Int) {
        scope.launch {
            if (!settings.messagingSettings.first().sounds) return@launch
            val audio = context.getSystemService(AudioManager::class.java)
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@launch
            val pool = poolOrNull() ?: return@launch
            val id = sound()
            if (id in ready) pool.play(id, VOLUME, VOLUME, 1, 0, 1f) else waiting = id
        }
    }

    @Synchronized
    private fun poolOrNull(): SoundPool? {
        pool?.let { return it }
        return runCatching {
            SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
                .also { created ->
                    created.setOnLoadCompleteListener { _, id, status ->
                        if (status != 0) return@setOnLoadCompleteListener
                        ready += id
                        if (waiting == id) {
                            waiting = 0
                            created.play(id, VOLUME, VOLUME, 1, 0, 1f)
                        }
                    }
                    sent = created.load(context, R.raw.message_sent, 1)
                    received = created.load(context, R.raw.message_received, 1)
                    pool = created
                }
        }.getOrNull()
    }

    private companion object {
        const val VOLUME = 0.7f
    }
}
