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
    val filePath: String,
    val sizeBytes: Long,
    val isNew: Boolean,
)
