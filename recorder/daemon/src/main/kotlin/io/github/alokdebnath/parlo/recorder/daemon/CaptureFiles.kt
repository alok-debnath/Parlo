package io.github.alokdebnath.parlo.recorder.daemon

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/** Only one writer or recovery may own an id. A LIST never consumes an active stream. */
internal object CaptureFiles {
    private val busy = ConcurrentHashMap.newKeySet<String>()
    private const val RESERVE = 2L * 1024 * 1024

    fun hasSpace(directory: File) = directory.usableSpace >= RESERVE

    fun open(directory: File, id: String): FileOutputStream {
        check(busy.add(id))
        try {
            val stream = File(directory, "$id.adts")
            check(!File(directory, "$id.m4a").exists() && stream.createNewFile())
            return stream.outputStream()
        } catch (e: Throwable) {
            busy.remove(id)
            throw e
        }
    }

    fun finish(directory: File, id: String, packageAudio: (File, File) -> Unit = ::remux): Boolean = try {
        val source = File(directory, "$id.adts")
        val target = File(directory, "$id.m4a")
        val part = File(directory, "$id.part")
        try {
            check(source.isFile)
            if (!target.exists()) {
                part.delete()
                check(directory.usableSpace > source.length())
                check(part.createNewFile())
                packageAudio(source, part)
                check(part.length() > 0)
                check(part.renameTo(target))
            }
            source.delete()
            true
        } catch (e: Exception) {
            part.delete()
            if (source.length() == 0L) source.delete()
            DaemonLog.error("Could not finalize $id", e)
            false
        }
    } finally {
        busy.remove(id)
    }

    @Synchronized
    fun recover(directory: File, packageAudio: (File, File) -> Unit = ::remux) {
        for (stream in directory.listFiles().orEmpty()) {
            if (stream.extension != "adts" || !stream.isFile) continue
            val id = stream.nameWithoutExtension
            if (Protocol.isValidId(id) && busy.add(id)) finish(directory, id, packageAudio)
        }
    }

    fun discard(directory: File, id: String) {
        if (!busy.add(id)) return
        try {
            File(directory, "$id.adts").delete()
            File(directory, "$id.m4a").delete()
        } finally {
            busy.remove(id)
        }
    }

    /** Remux only complete frames, keeping the original stream through close and atomic publication. */
    private fun remux(source: File, part: File) {
        val muxer = MediaMuxer(part.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val buffer = ByteBuffer.allocateDirect(Adts.MAX_PAYLOAD)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var bytes = 0L
        try {
            source.inputStream().buffered().use { input ->
                Adts.read(input) { format, data, size, pts ->
                    if (track < 0) {
                        val audio = MediaFormat.createAudioFormat(
                            MediaFormat.MIMETYPE_AUDIO_AAC,
                            format.rate,
                            format.channels,
                        )
                        audio.setByteBuffer("csd-0", ByteBuffer.wrap(format.config))
                        track = muxer.addTrack(audio)
                        muxer.start()
                    }
                    buffer.clear()
                    buffer.put(data, 0, size)
                    buffer.flip()
                    info.set(0, size, pts, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(track, buffer, info)
                    bytes += size
                }
            }
            check(bytes > 0)
            muxer.stop()
        } finally {
            muxer.release()
        }
        check(part.length() > bytes)
        FileOutputStream(part, true).use { it.fd.sync() }
        // A full volume can leave data but no readable MP4 index.
        val extractor = MediaExtractor()
        try {
            part.inputStream().use { extractor.setDataSource(it.fd) }
            check(extractor.trackCount == 1)
            extractor.selectTrack(0)
            check(extractor.sampleSize > 0)
        } finally {
            extractor.release()
        }
    }
}
