package io.github.alokdebnath.parlo.core.designsystem.component

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a recording or voice message is heard. */
sealed interface OutputChoice {
    /** The phone's normal media output: whatever Android picks (speaker, or a connected headset). */
    data object Automatic : OutputChoice

    data object Speaker : OutputChoice

    /** The earpiece, for holding the phone to the ear. Needs the communication audio mode. */
    data object Earpiece : OutputChoice

    /** A connected headset, by the id Android gave it. */
    data class Headset(val id: Int, val name: String, val kind: Kind) : OutputChoice {
        enum class Kind { Wired, Usb, Bluetooth }
    }
}

/**
 * The output the user picked, shared by every player so one choice covers Recents, call details
 * and the recordings list. It is not saved: each launch starts on [OutputChoice.Automatic].
 */
internal object PlaybackOutput {
    private val _selected = MutableStateFlow<OutputChoice>(OutputChoice.Automatic)
    val selected: StateFlow<OutputChoice> = _selected.asStateFlow()

    fun select(choice: OutputChoice) {
        _selected.value = choice
    }

    /** Falls back to the normal output when the picked headset has been unplugged. */
    fun onAvailable(options: List<OutputChoice>) {
        if (_selected.value !in options) _selected.value = OutputChoice.Automatic
    }

    /** What can be chosen right now. Headsets come and go; see [rememberOutputOptions]. */
    fun options(context: Context): List<OutputChoice> {
        val audio = context.getSystemService(AudioManager::class.java)
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return buildList {
            add(OutputChoice.Automatic)
            add(OutputChoice.Speaker)
            if (hasEarpiece(context, audio, outputs) && !EarpieceMode.callLive(audio)) add(OutputChoice.Earpiece)
            outputs.mapNotNull(::headset).distinctBy { it.id }.forEach(::add)
        }
    }

    /** The device a media player should be aimed at, or null to let Android choose. */
    fun device(context: Context, choice: OutputChoice): AudioDeviceInfo? {
        val outputs = context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return when (choice) {
            OutputChoice.Speaker -> outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            is OutputChoice.Headset -> outputs.firstOrNull { it.id == choice.id }
            else -> null
        }
    }

    private fun hasEarpiece(context: Context, audio: AudioManager, outputs: Array<AudioDeviceInfo>): Boolean {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.availableCommunicationDevices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        } else {
            outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        }
    }

    private fun headset(device: AudioDeviceInfo): OutputChoice.Headset? {
        val kind = when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                OutputChoice.Headset.Kind.Wired

            AudioDeviceInfo.TYPE_USB_HEADSET -> OutputChoice.Headset.Kind.Usb

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID -> OutputChoice.Headset.Kind.Bluetooth

            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            ) {
                OutputChoice.Headset.Kind.Bluetooth
            } else {
                return null
            }
        }
        return OutputChoice.Headset(device.id, device.productName?.toString().orEmpty(), kind)
    }
}

/**
 * Puts the phone in the communication audio mode while the earpiece plays a clip, which is the
 * only way to reach the earpiece from a media player, and puts it back when the last clip stops.
 * Android also undoes the mode if the process dies. Main thread only.
 */
internal object EarpieceMode {
    private val owners = mutableSetOf<Any>()
    private var previousMode = AudioManager.MODE_NORMAL

    /**
     * Whether a call (or ringing) owns the audio mode. Then the mode is not ours to change, so the earpiece is not
     * offered. Our own clip also sets a mode, which does not count.
     */
    fun callLive(audio: AudioManager): Boolean = owners.isEmpty() && audio.mode != AudioManager.MODE_NORMAL

    fun acquire(context: Context, owner: Any) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (callLive(audio)) return
        if (owners.isEmpty()) {
            previousMode = audio.mode
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        owners += owner
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                ?.let(audio::setCommunicationDevice)
        } else {
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = false
        }
    }

    fun release(context: Context, owner: Any) {
        if (!owners.remove(owner) || owners.isNotEmpty()) return
        val audio = context.getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audio.clearCommunicationDevice()
        audio.mode = previousMode
    }
}

/** The current outputs, kept up to date as headsets connect and disconnect. */
@Composable
internal fun rememberOutputOptions(): List<OutputChoice> {
    val context = LocalContext.current
    var options by remember { mutableStateOf(PlaybackOutput.options(context)) }
    DisposableEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()

            fun refresh() {
                options = PlaybackOutput.options(context)
                PlaybackOutput.onAvailable(options)
            }
        }
        audio.registerAudioDeviceCallback(callback, null)
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
    return options
}

@Composable
internal fun OutputChoice.label(): String = when (this) {
    OutputChoice.Automatic -> stringResource(R.string.core_designsystem_output_automatic)

    OutputChoice.Speaker -> stringResource(R.string.core_designsystem_output_speaker)

    OutputChoice.Earpiece -> stringResource(R.string.core_designsystem_output_earpiece)

    is OutputChoice.Headset -> name.ifBlank {
        stringResource(
            when (kind) {
                OutputChoice.Headset.Kind.Bluetooth -> R.string.core_designsystem_output_bluetooth
                OutputChoice.Headset.Kind.Usb -> R.string.core_designsystem_output_usb
                OutputChoice.Headset.Kind.Wired -> R.string.core_designsystem_output_wired
            },
        )
    }
}

internal fun OutputChoice.icon(): ImageVector = when (this) {
    OutputChoice.Earpiece -> ParloIcons.Phone

    is OutputChoice.Headset -> if (kind ==
        OutputChoice.Headset.Kind.Bluetooth
    ) {
        ParloIcons.Bluetooth
    } else {
        ParloIcons.SpeakerHigh
    }

    else -> ParloIcons.SpeakerHigh
}
