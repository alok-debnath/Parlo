package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.Protocol

/** What a running daemon said when pinged. */
internal data class DaemonProbe(val version: Int, val build: String) {
    /** Running, but not this build of the app: left over from before an update. */
    fun isStale(buildId: String) = version != Protocol.VERSION || build != buildId
}

/** How a daemon took [DaemonClient.handoff]. */
internal enum class HandoffResult {
    /** The new daemon is starting and the old one is leaving. */
    Started,

    /** A recording is in progress; leaving would cut it off. */
    Busy,

    /** A daemon from before handoffs existed. */
    Unsupported,

    /** The daemon said no. */
    Failed,

    /** The connection broke before an answer: the daemon may have started its successor anyway. */
    Lost,
}

internal enum class UpgradeOutcome {
    /** No daemon answers, or it is this build's: nothing to replace. */
    NotStale,

    /** The new daemon answers. */
    Upgraded,

    /** A recording is in progress on the old daemon; try again later and don't kill it. */
    Busy,

    /** The old daemon could not hand over; the route's own start has to replace it. */
    Unavailable,
}

/**
 * Replaces a daemon left over from before an app update with this build's, by asking it to start
 * its successor (it already has the rights, which is what no route can get without the user).
 * Nothing is asked of a daemon that is current or absent. [awaitNew] waits for the new daemon.
 */
internal suspend fun upgradeStaleDaemon(
    probe: () -> DaemonProbe?,
    buildId: String,
    handOff: () -> HandoffResult,
    awaitNew: suspend () -> Boolean,
): UpgradeOutcome {
    if (probe()?.isStale(buildId) != true) return UpgradeOutcome.NotStale
    return when (handOff()) {
        // Lost: the successor may have started anyway, so wait for it before giving up.
        HandoffResult.Started, HandoffResult.Lost ->
            if (awaitNew()) UpgradeOutcome.Upgraded else UpgradeOutcome.Unavailable

        HandoffResult.Busy -> UpgradeOutcome.Busy

        HandoffResult.Unsupported, HandoffResult.Failed -> UpgradeOutcome.Unavailable
    }
}
