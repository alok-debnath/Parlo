package io.github.alokdebnath.parlo.core.model

import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.time.Instant

/** What the kept copy of a recording or voice message is called, and what that name says. */
data class ArchiveFileName(val startedAt: Instant, val phoneNumber: String, val direction: CallDirection) {
    /** The name as stored: `20261212T140322Z_+919876543210_out.m4a`, the time in UTC. */
    fun format(): String {
        val moment = FORMAT.format(java.time.Instant.ofEpochMilli(startedAt.toEpochMilliseconds()))
        val tag = if (direction == CallDirection.Incoming) INCOMING else OUTGOING
        return "${moment}_${sanitise(phoneNumber).ifEmpty { UNKNOWN }}_$tag.$EXTENSION"
    }

    companion object {
        const val EXTENSION = "m4a"
        private const val INCOMING = "in"
        private const val OUTGOING = "out"
        private const val UNKNOWN = "unknown"
        private val FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

        // Earlier builds wrote local time without an offset: 2026-12-12_14-03-22.
        private val LEGACY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

        // Time (UTC, or legacy local), number (or "unknown"), direction; then an optional " (1)"
        // that MediaStore adds when two clips share a name, and the extension.
        private val PATTERN = Regex(
            """^(\d{8}T\d{6}Z|\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2})_(\+?\d+|unknown)_(in|out)""" +
                """(?: \(\d+\))?\.$EXTENSION$""",
        )

        /** Keeps a leading "+" and the digits, so the name is safe in every file system. */
        fun sanitise(number: String): String {
            val digits = number.filter(Char::isDigit)
            return if (number.trimStart().startsWith("+") && digits.isNotEmpty()) "+$digits" else digits
        }

        /**
         * Reads a name made by [format] back; null for any other file. [zone] only matters for
         * the legacy names, whose time has no offset.
         */
        fun parse(name: String, zone: ZoneId = ZoneId.systemDefault()): ArchiveFileName? {
            val match = PATTERN.matchEntire(name) ?: return null
            val (moment, number, tag) = match.destructured
            val millis = try {
                if (moment.endsWith("Z")) {
                    java.time.Instant.from(FORMAT.parse(moment)).toEpochMilli()
                } else {
                    java.time.LocalDateTime.parse(moment, LEGACY_FORMAT).atZone(zone).toInstant().toEpochMilli()
                }
            } catch (_: DateTimeParseException) {
                return null
            }
            return ArchiveFileName(
                startedAt = Instant.fromEpochMilliseconds(millis),
                phoneNumber = if (number == UNKNOWN) "" else number,
                direction = if (tag == INCOMING) CallDirection.Incoming else CallDirection.Outgoing,
            )
        }
    }
}

/** The two things kept in shared storage, each in its own folder. */
enum class ArchiveKind { Call, Voicemail }
