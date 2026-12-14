package io.github.alokdebnath.parlo.core.recorder

/** The ways that can restart the recorder through wireless debugging: it, and a computer's once the phone is paired. */
fun RecorderRoute?.canRestartByItself() = this == RecorderRoute.WirelessDebugging || this == RecorderRoute.Computer

/** What "Restart recording by itself" is when the user hasn't chosen: on for wireless debugging, off for a computer. */
fun restartByItselfDefault(route: RecorderRoute?) = route == RecorderRoute.WirelessDebugging

/**
 * Whether Parlo should hold `WRITE_SECURE_SETTINGS`: only while the user allows restarting by
 * itself ([setting], null for the default), on a way that can use it, a paired phone and Android 11+.
 * Root and Shizuku never need it.
 */
fun wantsSecureSettings(route: RecorderRoute?, setting: Boolean?, supported: Boolean, paired: Boolean) =
    route.canRestartByItself() && supported && paired && (setting ?: restartByItselfDefault(route))

/**
 * Whether Parlo can bring the recorder back by itself: it may ([wantsSecureSettings]), holds the
 * permission, and USB debugging is on, so that wireless debugging can be closed again at once
 * without ending the recorder with adbd.
 */
fun selfRecovers(wants: Boolean, holdsPermission: Boolean, usbDebuggingOn: Boolean) =
    wants && holdsPermission && usbDebuggingOn

/** What a background recovery does now. */
enum class RecoveryStep {
    /** Nothing Parlo can do alone. */
    Unavailable,

    /** Wireless debugging needs Wi-Fi: wait for it. */
    WaitForWifi,

    /** Switch wireless debugging on if needed, and start the recorder. */
    Go,
}

fun recoveryStep(selfRecovers: Boolean, wifiConnected: Boolean): RecoveryStep = when {
    !selfRecovers -> RecoveryStep.Unavailable
    !wifiConnected -> RecoveryStep.WaitForWifi
    else -> RecoveryStep.Go
}

/** What to do with wireless debugging once a start attempt is over. */
enum class WirelessDebuggingAfter {
    LeaveOn,

    /** Parlo switched it on: it closes it again whatever happened, so the window never outlives the attempt. */
    CloseItself,

    /** The user had it on and the recorder keeps running on USB debugging: the recorder switches it off. */
    OffThroughRecorder,
}

fun wirelessDebuggingAfter(turnedOnByParlo: Boolean, keepRunning: Boolean) = when {
    turnedOnByParlo -> WirelessDebuggingAfter.CloseItself
    keepRunning -> WirelessDebuggingAfter.OffThroughRecorder
    else -> WirelessDebuggingAfter.LeaveOn
}

/**
 * Whether a wireless debugging window that [Parlo opened][turnedOnByParlo] earlier and is still
 * open is a leftover to close now: no start is under way, and closing can't end a running
 * recorder (none runs, or USB debugging keeps adbd alive).
 */
fun isLeftoverWindow(
    turnedOnByParlo: Boolean,
    launchInFlight: Boolean,
    recorderRuns: Boolean,
    usbDebuggingOn: Boolean,
) = turnedOnByParlo && !launchInFlight && (!recorderRuns || usbDebuggingOn)

/** Whether a failed background start is worth another try: only timeouts and connection failures are. */
fun RecorderProblem?.worthRetrying() =
    this == RecorderProblem.DaemonDidNotStart || this == RecorderProblem.WirelessDebuggingOff

/** How many times background recovery tries before it waits for the next trigger (restart, app start, Wi-Fi). */
const val MAX_RECOVERY_ATTEMPTS = 4

/** Whether a failed background attempt number [attempt] (0 for the first) is retried, with WorkManager's growing delay. */
fun shouldRetryRecovery(attempt: Int): Boolean = attempt + 1 < MAX_RECOVERY_ATTEMPTS
