package io.github.alokdebnath.parlo.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/** A message a caller left with the call assistant. */
data class VoiceMessage(
    val id: Long,
    val phoneNumber: String,
    val contactName: String?,
    val receivedAt: Instant,
    val duration: Duration,
    /** A `content://` URI of the copy in shared storage, or a file path if it could not be published. */
    val location: String,
    val sizeBytes: Long,
    val isNew: Boolean,
)
