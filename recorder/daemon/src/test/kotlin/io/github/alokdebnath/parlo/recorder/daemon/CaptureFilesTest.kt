package io.github.alokdebnath.parlo.recorder.daemon

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CaptureFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `disk failure retains source and a later recovery publishes once`() {
        val dir = folder.root
        val source = File(dir, "call_a.adts").apply { writeText("audio") }
        val target = File(dir, "call_a.m4a")
        CaptureFiles.recover(dir) { _, part ->
            part.writeText("unfinished")
            throw IOException("disk full")
        }
        assertTrue(source.exists())
        assertFalse(target.exists())
        assertFalse(File(dir, "call_a.part").exists())
        CaptureFiles.recover(dir) { input, part ->
            assertFalse(target.exists())
            part.writeText(input.readText())
        }
        assertFalse(source.exists())
        assertEquals("audio", target.readText())
        CaptureFiles.recover(dir) { _, _ -> error("published twice") }
    }

    @Test
    fun `list skips a live capture and a discarded assistant attempt can reuse the id`() {
        val dir = folder.root
        repeat(2) {
            CaptureFiles.open(dir, "vm_a").use { stream ->
                stream.write(42)
                CaptureFiles.recover(dir) { _, _ -> error("active stream") }
            }
            assertTrue(CaptureFiles.finish(dir, "vm_a") { _, part -> part.writeText("clip") })
            CaptureFiles.discard(dir, "vm_a")
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        }
    }

    @Test
    fun `death after rename preserves the published file`() {
        val dir = folder.root
        File(dir, "call_b.adts").writeText("stream")
        val target = File(dir, "call_b.m4a").apply { writeText("finished") }
        CaptureFiles.recover(dir) { _, _ -> error("already published") }
        assertEquals("finished", target.readText())
        assertEquals(1, dir.listFiles().orEmpty().size)
    }
}
