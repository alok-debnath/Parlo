package io.github.alokdebnath.parlo.feature.recorder.autopair

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Parlo's pairing helper. While a pairing the user asked for is under way it opens Developer
 * options, taps through to Wireless debugging (switching it on, and allowing the Wi-Fi network,
 * when needed), opens "Pair device with pairing code", reads the code and pairs. A small card at
 * the bottom says what it is doing and offers Stop.
 *
 * It only receives events from Settings and System UI (see its configuration), acts only during a
 * pairing, and switches itself off when the pairing is done, or after [AutoPair.IDLE_OFF_MILLIS]
 * with nothing to do.
 */
@AndroidEntryPoint
class AutoPairService : AccessibilityService() {
    @Inject lateinit var autoPair: AutoPair

    @Inject lateinit var recorder: RecorderManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val labels by lazy { SettingsLabels.load(this) }
    private val overlay by lazy { AutoPairOverlay(this) { stop(AutoPairFailure.Stopped) } }

    private var session: Session? = null
    private var idleOff: Job? = null

    /** One pairing, from [begin] to its end. */
    private class Session {
        val startedAt = SystemClock.elapsedRealtime()
        var stage = AutoPairStage.OpeningSettings
        var progressAt = startedAt
        var taps = 0
        var lastTap: String? = null
        var lastTapAt = 0L
        var waitsWithoutMove = 0
        var codeSeenAt = 0L
        var sawDialog = false

        /** Wireless debugging's port, as the page last showed it. */
        var connectPort: Int? = null
        var scannedAt = 0L

        /** Pairing or starting: the screen no longer matters. */
        var busy = false
        var loop: Job? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        autoPair.attach(this)
        if (autoPair.takeRequest()) begin() else switchOffWhenIdle()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val session = session ?: return
        // Settings sends bursts of events; one look per burst is enough, and the loop catches the rest.
        val now = SystemClock.elapsedRealtime()
        if (session.busy || now - session.scannedAt < MIN_SCAN_GAP_MILLIS) return
        scan(session)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        autoPair.detach(this)
        overlay.hide()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        autoPair.detach(this)
        overlay.hide()
        scope.cancel()
        super.onDestroy()
    }

    /** Starts a pairing, unless one is under way. */
    fun begin() {
        if (session != null) return
        idleOff?.cancel()
        val session = Session()
        this.session = session
        report(session, AutoPairStage.OpeningSettings)
        val opened = runCatching { startActivity(wirelessDebuggingInDeveloperOptions()) }
            .onFailure { Log.w(AutoPair.TAG, "Could not open Developer options", it) }
            .isSuccess
        if (!opened) {
            stop(AutoPairFailure.SettingsNotRecognised)
            return
        }
        // Events drive the helper; the loop also looks now and then, for screens that change quietly.
        session.loop = scope.launch {
            delay(FIRST_LOOK_MILLIS)
            while (isActive && this@AutoPairService.session === session) {
                if (!session.busy) {
                    scan(session)
                    checkTimeouts(session)
                }
                delay(LOOK_MILLIS)
            }
        }
    }

    /** Ends the pairing under way with [reason]; the helper stays on a while, so trying again is one tap. */
    fun stop(reason: AutoPairFailure) {
        val session = session ?: return
        end(session)
        autoPair.report(AutoPairStatus.Failed(reason))
        overlay.show(OverlayState.Failed(reason))
        scope.launch {
            delay(if (reason == AutoPairFailure.Stopped) STOPPED_CARD_MILLIS else FAILED_CARD_MILLIS)
            if (this@AutoPairService.session == null) overlay.hide()
            backToParlo()
        }
        switchOffWhenIdle()
    }

    private fun succeed(session: Session) {
        end(session)
        autoPair.report(AutoPairStatus.Done)
        overlay.show(OverlayState.Done)
        scope.launch {
            delay(DONE_CARD_MILLIS)
            overlay.hide()
            backToParlo()
            // Paired: nothing left for the helper to do, so it goes.
            disableSelf()
        }
    }

    private fun end(session: Session) {
        session.loop?.cancel()
        if (this.session === session) this.session = null
    }

    private fun scan(session: Session) {
        session.scannedAt = SystemClock.elapsedRealtime()
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        val packageName = root.packageName?.toString()
        // Only Settings and the network prompt; anything else (the user left) waits for the timeout.
        if (packageName != SETTINGS_PACKAGE && packageName != SYSTEM_UI_PACKAGE) return
        val nodes = ArrayList<AccessibilityNodeInfo>()
        val screen = Screen(packageName, flatten(root, nodes))
        val move = nextMove(screen, labels)
        connectPortOn(screen, labels)?.let { session.connectPort = it }
        // The network prompt ignores touches while another window covers part of the screen, so
        // the card steps aside while it shows, in case the user taps Allow themselves.
        overlay.stepAside(packageName == SYSTEM_UI_PACKAGE && move is Move.Tap)
        when (move) {
            is Move.Tap -> tap(session, nodes[move.index], screen.nodes[move.index], move.stage)

            is Move.Pair -> {
                session.sawDialog = true
                val now = SystemClock.elapsedRealtime()
                if (session.codeSeenAt == 0L) session.codeSeenAt = now
                // The address shows a moment after the code; wait for it briefly, then pair without it.
                if (move.port == null && now - session.codeSeenAt < PORT_WAIT_MILLIS) {
                    report(session, AutoPairStage.ReadingCode)
                    return
                }
                pair(session, move.code, move.port)
            }

            is Move.Wait -> {
                if (move.stage == AutoPairStage.ReadingCode) session.sawDialog = true
                move.stage?.let { if (it.ordinal > session.stage.ordinal) report(session, it) }
                session.waitsWithoutMove++
                // Developer options didn't scroll to the row: look further down the list.
                if (move.stage == AutoPairStage.OpeningSettings && session.waitsWithoutMove >= SCROLL_AFTER_WAITS) {
                    session.waitsWithoutMove = 0
                    nodes.firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                }
            }
        }
    }

    private fun tap(session: Session, node: AccessibilityNodeInfo, seen: ScreenNode, stage: AutoPairStage) {
        val now = SystemClock.elapsedRealtime()
        val key = "${seen.id}|${seen.text}|${seen.checked}"
        // The screen hasn't caught up with the last tap yet.
        if (key == session.lastTap && now - session.lastTapAt < SAME_TAP_MILLIS) return
        if (++session.taps > MAX_TAPS) {
            stop(AutoPairFailure.SettingsNotRecognised)
            return
        }
        session.lastTap = key
        session.lastTapAt = now
        session.waitsWithoutMove = 0
        report(session, stage)
        if (!click(node)) gesture(node)
    }

    /** Clicks [node], or its nearest ancestor that takes clicks. */
    private fun click(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < MAX_CLICK_DEPTH) {
            if (current.isClickable &&
                current.isEnabled
            ) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return false
    }

    /**
     * Taps the middle of [node] like a finger would (some phones' rows ignore a click action),
     * never on Parlo's card.
     */
    private fun gesture(node: AccessibilityNodeInfo) {
        val bounds = Rect().also(node::getBoundsInScreen)
        if (bounds.isEmpty) return
        val card = overlay.bounds()
        if (card != null && card.contains(bounds.centerX(), bounds.centerY())) return
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, TAP_MILLIS)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun pair(session: Session, code: String, port: Int?) {
        session.busy = true
        report(session, AutoPairStage.Pairing)
        scope.launch {
            if (!recorder.pair(code, port)) {
                stop(AutoPairFailure.PairingFailed)
                return@launch
            }
            // Wireless debugging is on right now, so this is the moment to start the recorder.
            // If it fails, the setup guide's last step says why and offers to try again.
            report(session, AutoPairStage.StartingRecorder)
            recorder.startForSetup(session.connectPort)
            succeed(session)
        }
    }

    private fun checkTimeouts(session: Session) {
        val now = SystemClock.elapsedRealtime()
        val stalled = now - session.progressAt > STALL_MILLIS
        val tooLong = now - session.startedAt > SESSION_MILLIS
        if (stalled || tooLong) {
            stop(if (session.sawDialog) AutoPairFailure.CodeNotFound else AutoPairFailure.SettingsNotRecognised)
        }
    }

    private fun report(session: Session, stage: AutoPairStage) {
        if (stage != session.stage) session.progressAt = SystemClock.elapsedRealtime()
        session.stage = stage
        autoPair.report(AutoPairStatus.Running(stage))
        overlay.show(OverlayState.Working(stage))
    }

    /** Switches the helper off once it has had nothing to do for a while. */
    private fun switchOffWhenIdle() {
        idleOff?.cancel()
        idleOff = scope.launch {
            delay(AutoPair.IDLE_OFF_MILLIS)
            if (session == null) disableSelf()
        }
    }

    /**
     * Brings Parlo's own task back exactly as it was, on the setup screen. Opening it through its
     * launch intent would go through the launcher alias, which may open another tab.
     */
    private fun backToParlo() {
        val task = runCatching {
            getSystemService(ActivityManager::class.java).appTasks.firstOrNull { task ->
                task.taskInfo?.baseActivity?.className?.endsWith(MAIN_ACTIVITY) == true
            }
        }.getOrNull()
        if (task != null && runCatching { task.moveToFront() }.isSuccess) return
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(launch) }.onFailure { Log.w(AutoPair.TAG, "Could not return to Parlo", it) }
    }

    /** Developer options, scrolled to and highlighting the Wireless debugging row, in Settings' own task. */
    private fun wirelessDebuggingInDeveloperOptions(): Intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(FRAGMENT_ARGS_KEY, WIRELESS_DEBUGGING_KEY)
        .putExtra(SHOW_FRAGMENT_ARGS, Bundle().apply { putString(FRAGMENT_ARGS_KEY, WIRELESS_DEBUGGING_KEY) })

    private companion object {
        const val FRAGMENT_ARGS_KEY = ":settings:fragment_args_key"
        const val SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"
        const val WIRELESS_DEBUGGING_KEY = "toggle_adb_wireless"
        const val MAIN_ACTIVITY = ".MainActivity"

        const val FIRST_LOOK_MILLIS = 600L
        const val LOOK_MILLIS = 700L
        const val MIN_SCAN_GAP_MILLIS = 200L
        const val PORT_WAIT_MILLIS = 1_500L
        const val SAME_TAP_MILLIS = 1_500L
        const val MAX_TAPS = 24
        const val MAX_CLICK_DEPTH = 6
        const val TAP_MILLIS = 60L
        const val SCROLL_AFTER_WAITS = 6

        /** No new stage for this long: Settings isn't what the helper expects. */
        const val STALL_MILLIS = 20_000L
        const val SESSION_MILLIS = 90_000L

        const val DONE_CARD_MILLIS = 1_100L
        const val FAILED_CARD_MILLIS = 2_600L
        const val STOPPED_CARD_MILLIS = 600L
    }
}

/**
 * The window's views in order, as [ScreenNode]s, with the matching [AccessibilityNodeInfo] at the
 * same index in [into]. Stops at [MAX_NODES], deep enough for any Settings screen.
 */
private fun flatten(root: AccessibilityNodeInfo, into: MutableList<AccessibilityNodeInfo>): List<ScreenNode> {
    val out = ArrayList<ScreenNode>()

    fun visit(node: AccessibilityNodeInfo, clickableAbove: Boolean, depth: Int) {
        if (out.size >= MAX_NODES || depth > MAX_DEPTH || !node.isVisibleToUser) return
        val clickable = clickableAbove || node.isClickable
        out += ScreenNode(
            id = node.viewIdResourceName,
            text = node.text?.toString() ?: node.contentDescription?.toString(),
            className = node.className?.toString(),
            checkable = node.isCheckable,
            checked = node.isChecked,
            enabled = node.isEnabled,
            clickable = clickable,
        )
        into += node
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            visit(child, clickable, depth + 1)
        }
    }
    visit(root, clickableAbove = false, depth = 0)
    return out
}

private const val MAX_NODES = 600
private const val MAX_DEPTH = 40
