package io.github.alokdebnath.parlo.core.data.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The calendar day of this time in epoch milliseconds. */
fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
