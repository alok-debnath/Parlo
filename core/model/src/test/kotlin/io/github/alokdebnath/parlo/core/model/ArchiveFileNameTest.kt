package io.github.alokdebnath.parlo.core.model

import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchiveFileNameTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val at = Instant.fromEpochMilliseconds(1_797_082_402_000) // 2026-12-12 13:33:22 UTC

    @Test
    fun formatsUtcTimeNumberAndDirection() {
        val name = ArchiveFileName(at, "+91 98765-43210", CallDirection.Outgoing).format()
        assertEquals("20261212T133322Z_+919876543210_out.m4a", name)
    }

    @Test
    fun roundTripsWhateverTheZone() {
        listOf("+919876543210", "09876543210", "112", "").forEach { number ->
            CallDirection.entries.forEach { direction ->
                val original = ArchiveFileName(at, number, direction)
                assertEquals(original, ArchiveFileName.parse(original.format(), zone))
                assertEquals(original, ArchiveFileName.parse(original.format(), ZoneId.of("America/Denver")))
            }
        }
    }

    @Test
    fun hiddenNumberIsUnknown() {
        assertEquals("20261212T133322Z_unknown_in.m4a", ArchiveFileName(at, "", CallDirection.Incoming).format())
    }

    @Test
    fun parsesLegacyLocalTimeNamesInTheGivenZone() {
        val parsed = ArchiveFileName.parse("2026-12-12_19-03-22_+919876543210_out.m4a", zone)
        assertEquals(ArchiveFileName(at, "+919876543210", CallDirection.Outgoing), parsed)
        val elsewhere = ArchiveFileName.parse("2026-12-12_19-03-22_+919876543210_out.m4a", ZoneId.of("UTC"))
        assertEquals(1_797_082_402_000 + 19_800_000, elsewhere?.startedAt?.toEpochMilliseconds())
    }

    @Test
    fun sanitisingDropsEverythingButDigitsAndLeadingPlus() {
        assertEquals("+4412345", ArchiveFileName.sanitise(" +44 (12) 345"))
        assertEquals("123", ArchiveFileName.sanitise("1-2/3\\..*"))
        assertEquals("", ArchiveFileName.sanitise("+"))
        assertEquals("", ArchiveFileName.sanitise(""))
        assertEquals("12", ArchiveFileName.sanitise("1+2"))
        assertEquals("", ArchiveFileName.sanitise("*#"))
    }

    @Test
    fun parsesNamesMediaStoreRenamed() {
        val parsed = ArchiveFileName.parse("20261212T133322Z_+919876543210_in (1).m4a", zone)
        assertEquals("+919876543210", parsed?.phoneNumber)
        assertEquals(CallDirection.Incoming, parsed?.direction)
    }

    @Test
    fun rejectsOtherFiles() {
        assertNull(ArchiveFileName.parse("song.m4a", zone))
        assertNull(ArchiveFileName.parse("20261212T133322Z_+91_sideways.m4a", zone))
        assertNull(ArchiveFileName.parse("20261312T996322Z_+91_in.m4a", zone))
        assertNull(ArchiveFileName.parse("20261212T133322Z_+91_in.mp3", zone))
        assertNull(ArchiveFileName.parse("20261212T133322Z__in.m4a", zone))
        assertNull(ArchiveFileName.parse("2026-13-45_99-03-22_+91_in.m4a", zone))
    }
}
