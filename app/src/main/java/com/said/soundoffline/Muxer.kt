package com.said.soundoffline

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * YouTube serves picture and sound as two files above 360p.
 * This joins them into one normal MP4 without re-encoding (no quality loss, fast).
 */
object Muxer {

    private class Source(file: File, mimePrefix: String) {
        val extractor = MediaExtractor()
        val format: MediaFormat
        var outTrack = -1
        var finished = false

        init {
            try {
                extractor.setDataSource(file.absolutePath)
                val index = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(mimePrefix) == true
                } ?: throw ScException("الملف اللي نزل ناقص. جرب تاني")
                format = extractor.getTrackFormat(index)
                extractor.selectTrack(index)
            } catch (e: Exception) {
                extractor.release()
                throw e
            }
        }

        val maxInput: Int
            get() = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
    }

    fun mux(video: File, audio: File, out: File) {
        out.delete()
        val v = Source(video, "video/")
        val a = try {
            Source(audio, "audio/")
        } catch (e: Exception) {
            v.extractor.release()
            throw e
        }
        var muxer: MediaMuxer? = null
        var ok = false
        try {
            val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            v.outTrack = m.addTrack(v.format)
            a.outTrack = m.addTrack(a.format)
            m.start()
            val buffer = ByteBuffer.allocateDirect(maxOf(v.maxInput, a.maxInput, 4 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            while (!v.finished || !a.finished) {
                // Always write whichever side is behind, so playback never has to jump around the file.
                val s = when {
                    v.finished -> a
                    a.finished -> v
                    v.extractor.sampleTime <= a.extractor.sampleTime -> v
                    else -> a
                }
                val size = s.extractor.readSampleData(buffer, 0)
                if (size < 0) {
                    s.finished = true
                    continue
                }
                val key = s.extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(0, size, s.extractor.sampleTime, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                m.writeSampleData(s.outTrack, buffer, info)
                if (!s.extractor.advance()) s.finished = true
            }
            m.stop()
            ok = true
        } finally {
            runCatching { muxer?.release() }
            v.extractor.release()
            a.extractor.release()
            if (!ok) out.delete()
        }
    }
}
