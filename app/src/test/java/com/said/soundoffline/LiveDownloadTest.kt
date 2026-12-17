package com.said.soundoffline

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Real network checks, run on the build server. YouTube sometimes blocks servers, so failures do not stop the build. */
class LiveDownloadTest {
    private val dir = File("build/live").apply { mkdirs() }

    private fun firstShort(q: String, sc: Boolean) =
        Media.search(q, sc).filter { !it.isPlaylist && it.durationMs in 20_000..400_000 }

    @Test
    fun soundCloudAudio() {
        val s = firstShort("قصة قصيرة", true).first()
        val p = Media.resolve(s.url, Choice(video = true)).single()
        assertTrue(!p.isVideo && p.key.startsWith("sc:"))
        val f = p.fetch(dir) {}
        println("LIVE SC ${s.url} -> ${f.file.name} ${f.file.length()}")
        assertTrue(f.file.length() > 50_000)
    }

    @Test
    fun youTubeAudio() {
        val s = firstShort("قصة قصيرة مسموعة", false).first()
        val f = Media.resolve(s.url, Choice()).single().fetch(dir) {}
        println("LIVE YT audio ${s.url} -> ${f.file.name} ${f.file.length()}")
        assertTrue(f.file.length() > 50_000)
    }
}
