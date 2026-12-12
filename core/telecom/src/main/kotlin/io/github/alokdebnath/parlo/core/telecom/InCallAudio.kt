package io.github.alokdebnath.parlo.core.telecom

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallAudio

/**
 * Audio routing and mute for an [InCallService], over both Telecom APIs: call endpoints on
 * Android 14+, `CallAudioState` before that.
 *
 * The service forwards its audio callbacks here; each returns the new [CallAudio] to publish.
 */
class InCallAudio(private val service: InCallService) : InCallBridge {
    private var bluetoothDevices: Map<String, BluetoothDevice> = emptyMap()
    private var endpoints: Map<AudioRoute, Any> = emptyMap()
    private var current = CallAudio()

    override fun setMuted(muted: Boolean) = service.setMuted(muted)

    @SuppressLint("MissingPermission") // BLUETOOTH_CONNECT is only needed for device names.
    override fun setRoute(route: AudioRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            requestEndpoint(route)
            return
        }
        @Suppress("DEPRECATION")
        when (route) {
            AudioRoute.Earpiece -> service.setAudioRoute(CallAudioState.ROUTE_EARPIECE)

            AudioRoute.Speaker -> service.setAudioRoute(CallAudioState.ROUTE_SPEAKER)

            AudioRoute.WiredHeadset -> service.setAudioRoute(CallAudioState.ROUTE_WIRED_HEADSET)

            AudioRoute.Streaming -> Unit

            is AudioRoute.Bluetooth -> bluetoothDevices[route.id]?.let(service::requestBluetoothAudio)
                ?: service.setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
        }
    }

    /** Android 13 and below. */
    @SuppressLint("MissingPermission", "SwitchIntDef") // ROUTE_STREAMING is missing from the route IntDef.
    @Suppress("DEPRECATION")
    fun onCallAudioStateChanged(state: CallAudioState): CallAudio {
        val devices = state.supportedBluetoothDevices.orEmpty()
        bluetoothDevices = devices.associateBy { it.address }
        val routes = buildList {
            if (state.supports(CallAudioState.ROUTE_EARPIECE)) add(AudioRoute.Earpiece)
            if (state.supports(CallAudioState.ROUTE_WIRED_HEADSET)) add(AudioRoute.WiredHeadset)
            if (state.supports(CallAudioState.ROUTE_SPEAKER)) add(AudioRoute.Speaker)
            devices.forEach { add(AudioRoute.Bluetooth(it.address, runCatching { it.name }.getOrNull())) }
        }
        val active = when (state.route) {
            CallAudioState.ROUTE_SPEAKER -> AudioRoute.Speaker

            CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.WiredHeadset

            CallAudioState.ROUTE_STREAMING -> AudioRoute.Streaming

            CallAudioState.ROUTE_BLUETOOTH ->
                state.activeBluetoothDevice
                    ?.let { AudioRoute.Bluetooth(it.address, runCatching { it.name }.getOrNull()) }
                    ?: routes.firstOrNull { it is AudioRoute.Bluetooth }
                    ?: AudioRoute.Earpiece

            else -> AudioRoute.Earpiece
        }
        current = CallAudio(muted = state.isMuted, route = active, available = routes)
        return current
    }

    /** Android 14+. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onAvailableEndpointsChanged(available: List<CallEndpoint>): CallAudio {
        endpoints = available.associateBy { it.toRoute() }
        current = current.copy(available = endpoints.keys.toList())
        return current
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onEndpointChanged(endpoint: CallEndpoint): CallAudio {
        current = current.copy(route = endpoint.toRoute())
        return current
    }

    fun onMuteChanged(muted: Boolean): CallAudio {
        current = current.copy(muted = muted)
        return current
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun requestEndpoint(route: AudioRoute) {
        val endpoint = endpoints[route] as? CallEndpoint ?: return
        service.requestCallEndpointChange(
            endpoint,
            service.mainExecutor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) = Unit
                override fun onError(error: CallEndpointException) = Unit
            },
        )
    }
}

@Suppress("DEPRECATION")
private fun CallAudioState.supports(route: Int) = (supportedRouteMask and route) == route

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun CallEndpoint.toRoute(): AudioRoute = when (endpointType) {
    CallEndpoint.TYPE_SPEAKER -> AudioRoute.Speaker
    CallEndpoint.TYPE_WIRED_HEADSET -> AudioRoute.WiredHeadset
    CallEndpoint.TYPE_STREAMING -> AudioRoute.Streaming
    CallEndpoint.TYPE_BLUETOOTH -> AudioRoute.Bluetooth(identifier.toString(), endpointName.toString())
    else -> AudioRoute.Earpiece
}
