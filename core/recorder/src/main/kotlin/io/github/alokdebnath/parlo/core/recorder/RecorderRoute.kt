package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.recording.ResumeAction

/**
 * How the recorder reaches the shell user's rights (or root's), in the order Parlo recommends them:
 * the first ones start by themselves, the last ones need the most from the user.
 */
enum class RecorderRoute {
    /** A rooted phone runs it through `su`. Starts by itself, also after a restart. */
    Root,

    /** The Shizuku app runs it. Starts by itself whenever Shizuku is running. */
    Shizuku,

    /** Parlo pairs with the phone's own wireless debugging. Needs Wi-Fi to start. */
    WirelessDebugging,

    /** A computer starts it over a USB cable. */
    Computer,
}

/** What Parlo found about root on this phone. */
enum class RootState {
    /** No `su` and no root app. */
    Absent,

    /** `su` or a root app is there, but Parlo has not asked for it yet. */
    Present,

    /** The root app allowed Parlo. */
    Granted,

    /** The root app said no, or did not answer in time. */
    Denied,
}

/** What Parlo found about Shizuku. */
enum class ShizukuState {
    NotInstalled,

    /** Installed, but its service isn't running (it stops when the phone restarts). */
    NotRunning,

    /** Running, but Parlo is not allowed to use it yet. */
    NoPermission,

    /** Running and Parlo may use it. */
    Ready,

    /** A Shizuku from before version 11, which Parlo can't use. */
    TooOld,
}

/** Everything the setup guide decides from, read fresh every few seconds while it is on screen. */
data class SetupFacts(
    val developerOptionsOn: Boolean = false,
    val usbDebuggingOn: Boolean = false,
    val wirelessDebuggingOn: Boolean = false,
    val wifiConnected: Boolean = false,
    /** Wireless debugging exists from Android 11. */
    val wirelessDebuggingSupported: Boolean = true,
    val paired: Boolean = false,
    val root: RootState = RootState.Absent,
    val shizuku: ShizukuState = ShizukuState.NotInstalled,
    /** The recorder answers right now. */
    val running: Boolean = false,
)

/** Why a route can't be used on this phone. */
enum class Unavailable {
    NoRoot,
    AndroidTooOld,
    ShizukuTooOld,
}

/** One route as the chooser shows it. */
data class RouteOption(
    val route: RecorderRoute,
    /** Null when it can be used; else why not. */
    val unavailable: Unavailable?,
    val recommended: Boolean,
)

/** The routes in the order they are offered, each marked usable or not, the best one recommended. */
fun routeOptions(facts: SetupFacts): List<RouteOption> {
    val best = recommendedRoute(facts)
    return RecorderRoute.entries.map { route ->
        RouteOption(route, unavailableReason(route, facts), recommended = route == best)
    }
}

/**
 * The route that asks least of the user here: root, then Shizuku once it is installed, then wireless
 * debugging, then a computer, which always works.
 */
fun recommendedRoute(facts: SetupFacts): RecorderRoute = when {
    facts.root == RootState.Present || facts.root == RootState.Granted -> RecorderRoute.Root
    facts.shizuku != ShizukuState.NotInstalled && facts.shizuku != ShizukuState.TooOld -> RecorderRoute.Shizuku
    facts.wirelessDebuggingSupported -> RecorderRoute.WirelessDebugging
    else -> RecorderRoute.Computer
}

private fun unavailableReason(route: RecorderRoute, facts: SetupFacts): Unavailable? = when (route) {
    RecorderRoute.Root -> Unavailable.NoRoot.takeIf { facts.root == RootState.Absent }
    RecorderRoute.Shizuku -> Unavailable.ShizukuTooOld.takeIf { facts.shizuku == ShizukuState.TooOld }
    RecorderRoute.WirelessDebugging -> Unavailable.AndroidTooOld.takeUnless { facts.wirelessDebuggingSupported }
    RecorderRoute.Computer -> null
}

/** One thing the user (or Parlo) does to set a route up. */
enum class SetupStep {
    AllowRoot,
    InstallShizuku,
    StartShizuku,
    AllowShizuku,
    DeveloperOptions,
    WirelessDebugging,
    Pair,
    UsbDebugging,
    RunFromComputer,

    /** Parlo starts the recorder; no action from the user unless it fails. */
    StartRecorder,
}

/** The steps of [route], in order. */
fun stepsFor(route: RecorderRoute): List<SetupStep> = when (route) {
    RecorderRoute.Root -> listOf(SetupStep.AllowRoot, SetupStep.StartRecorder)

    RecorderRoute.Shizuku -> listOf(
        SetupStep.InstallShizuku,
        SetupStep.StartShizuku,
        SetupStep.AllowShizuku,
        SetupStep.StartRecorder,
    )

    RecorderRoute.WirelessDebugging -> listOf(
        SetupStep.DeveloperOptions,
        SetupStep.WirelessDebugging,
        SetupStep.Pair,
        SetupStep.StartRecorder,
    )

    RecorderRoute.Computer -> listOf(SetupStep.DeveloperOptions, SetupStep.UsbDebugging, SetupStep.RunFromComputer)
}

/** Whether [step] is done, judged only from what can be seen now. */
fun isDone(step: SetupStep, facts: SetupFacts): Boolean = facts.running || when (step) {
    SetupStep.AllowRoot -> facts.root == RootState.Granted
    SetupStep.InstallShizuku -> facts.shizuku != ShizukuState.NotInstalled
    SetupStep.StartShizuku -> facts.shizuku == ShizukuState.NoPermission || facts.shizuku == ShizukuState.Ready
    SetupStep.AllowShizuku -> facts.shizuku == ShizukuState.Ready
    SetupStep.DeveloperOptions -> facts.developerOptionsOn
    SetupStep.WirelessDebugging -> facts.wirelessDebuggingOn
    SetupStep.Pair -> facts.paired
    SetupStep.UsbDebugging -> facts.usbDebuggingOn
    SetupStep.RunFromComputer, SetupStep.StartRecorder -> false
}

enum class StepStatus { Done, Current, Upcoming }

data class StepProgress(val step: SetupStep, val status: StepStatus)

/**
 * Each step of [route] with its status. The current step is the first one not done; a later step
 * already done (paired before, say) stays ticked, so the list shows what is left at a glance.
 */
fun setupProgress(route: RecorderRoute, facts: SetupFacts): List<StepProgress> {
    val steps = stepsFor(route)
    val current = steps.firstOrNull { !isDone(it, facts) }
    return steps.map { step ->
        val status = when {
            step == current -> StepStatus.Current
            isDone(step, facts) -> StepStatus.Done
            else -> StepStatus.Upcoming
        }
        StepProgress(step, status)
    }
}

/** What the Record calls page shows at the top. */
sealed interface SetupPhase {
    /** No route chosen yet: pick one. */
    data object ChooseRoute : SetupPhase

    /** Working through [route]'s steps. */
    data class Steps(val route: RecorderRoute, val progress: List<StepProgress>) : SetupPhase {
        /** The step to do now; null only when every step is done. */
        val current: SetupStep? get() = progress.firstOrNull { it.status == StepStatus.Current }?.step
    }

    /** The recorder runs. */
    data class Ready(val route: RecorderRoute) : SetupPhase
}

fun setupPhase(route: RecorderRoute?, facts: SetupFacts): SetupPhase = when {
    route == null -> SetupPhase.ChooseRoute
    facts.running -> SetupPhase.Ready(route)
    else -> SetupPhase.Steps(route, setupProgress(route, facts))
}

/**
 * Whether the guide should start the recorder without a tap: only when starting is all that is
 * left and the last try didn't fail (a failure waits for the user, so it never loops).
 */
fun shouldAutoStart(phase: SetupPhase, starting: Boolean, failed: Boolean): Boolean = phase is SetupPhase.Steps &&
    phase.current == SetupStep.StartRecorder &&
    !starting &&
    !failed

/** Whether the route brings the recorder back by itself after a restart, with no tap, with nothing more than its own setup. */
fun RecorderRoute.startsByItself(): Boolean = this == RecorderRoute.Root || this == RecorderRoute.Shizuku

/**
 * What a "recording is paused" notice offers for [route]: root (and Shizuku while it runs) start by
 * themselves; wireless debugging starts by itself once Parlo may switch it on, else needs a tap; a computer, or Shizuku stopped, needs the setup page.
 */
fun resumeAction(route: RecorderRoute?, shizukuRunning: Boolean, selfRecovers: Boolean = false): ResumeAction =
    when (route) {
        RecorderRoute.Root -> ResumeAction.StartsItself
        RecorderRoute.Shizuku -> if (shizukuRunning) ResumeAction.StartsItself else ResumeAction.OpenSetup
        RecorderRoute.WirelessDebugging -> if (selfRecovers) ResumeAction.StartsItself else ResumeAction.TurnOn
        RecorderRoute.Computer -> if (selfRecovers) ResumeAction.StartsItself else ResumeAction.OpenSetup
        null -> ResumeAction.OpenSetup
    }
