package com.said.soundoffline

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val dir = File(inst.targetContext.filesDir, "t").apply { mkdirs() }

    private fun asset(n: String) = File(dir, n).also { f ->
        inst.context.assets.open(n).use { i -> f.outputStream().use { i.copyTo(it) } }
    }

    private fun samples(f: File, prefix: String): List<Long> {
        val e = MediaExtractor()
        e.setDataSource(f.path)
        val i = (0 until e.trackCount).first {
            e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith(prefix)
        }
        e.selectTrack(i)
        val out = ArrayList<Long>()
        while (e.sampleTime >= 0) { out += e.sampleTime; e.advance() }
        e.release()
        return out
    }

    /** Fragmented H.264 (with B-frames) + AAC, the same shape YouTube serves. */
    @Test
    fun muxKeepsEverySample() {
        val v = asset("v.mp4"); val a = asset("a.m4a"); val o = File(dir, "o.mp4")
        Muxer.mux(v, a, o)
        val sv = samples(v, "video/"); val so = samples(o, "video/")
        assertEquals(sv.size, so.size)
        assertEquals(samples(a, "audio/").size, samples(o, "audio/").size)
        val shift = so.first() - sv.first()
        sv.zip(so).forEach { (x, y) -> assertTrue("$x $y", kotlin.math.abs(y - x - shift) < 2000) }
    }

    /** Live YouTube download at 480p; only meaningful when YouTube does not block this machine. */
    @Test
    fun liveYouTubeVideo() {
        val s = Media.search("short story animated", false)
            .first { !it.isPlaylist && it.durationMs in 30_000..300_000 }
        val f = Media.resolve(s.url, Choice(true, 480)).single().fetch(dir) {}
        assertTrue(samples(f.file, "video/").size > 100 && samples(f.file, "audio/").size > 100)
    }
}
