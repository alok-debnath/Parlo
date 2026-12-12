package io.github.alokdebnath.parlo.core.model

/** Where call audio is playing, and whether the microphone is muted. */
data class CallAudio(
    val muted: Boolean = false,
    val route: AudioRoute = AudioRoute.Earpiece,
    val available: List<AudioRoute> = listOf(AudioRoute.Earpiece, AudioRoute.Speaker),
) {
    val hasBluetooth: Boolean get() = available.any { it is AudioRoute.Bluetooth }
}

sealed interface AudioRoute {
    data object Earpiece : AudioRoute
    data object Speaker : AudioRoute
    data object WiredHeadset : AudioRoute
    data object Streaming : AudioRoute

    /** A Bluetooth device; [id] is its address. */
    data class Bluetooth(val id: String, val name: String?) : AudioRoute
}
