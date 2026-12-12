package io.github.alokdebnath.parlo.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/** One saved call recording. */
data class Recording(
    val id: Long,
    val phoneNumber: String,
    val contactName: String?,
    val direction: CallDirection,
    val startedAt: Instant,
    val duration: Duration,
    val filePath: String,
    val sizeBytes: Long,
)

enum class CallDirection { Incoming, Outgoing }
