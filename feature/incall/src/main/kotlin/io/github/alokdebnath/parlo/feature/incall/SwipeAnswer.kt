package io.github.alokdebnath.parlo.feature.incall

import kotlinx.coroutines.Job

/** How long an answer or decline gesture stays spent before the control comes back, if Telecom didn't act. */
internal const val RETRY_AFTER_MILLIS = 4_000L

/** Holds the running spring-home animation, so a new drag can stop it. */
internal class SpringBack {
    var job: Job? = null
}
