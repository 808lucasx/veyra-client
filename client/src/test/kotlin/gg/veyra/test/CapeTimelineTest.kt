package gg.veyra.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import gg.veyra.client.cosmetics.CapeTimeline
import java.io.File

class CapeTimelineTest {
    @Test
    fun `wearable sheet uses source ticks and falls back on invalid metadata`() {
        val dir = java.nio.file.Files.createTempDirectory("wearable").toFile()
        val texture = File(dir, "skin.png")
        val meta = File(dir, "skin.png.mcmeta")
        try {
            assertNull(CapeTimeline.forSheet(texture, 64, 128))
            meta.writeText("""{"animation":{"width":64,"height":32,"frametime":2}}""")
            val timeline = CapeTimeline.forSheet(texture, 64, 128)!!
            assertEquals(0f, timeline.offsetAt(0.099))
            assertEquals(0.25f, timeline.offsetAt(0.100))
            assertEquals(0.75f, timeline.offsetAt(0.350))
            assertEquals(0f, timeline.offsetAt(0.400))
            assertNull(CapeTimeline.forSheet(texture, 64, 129))
        } finally {
            meta.delete()
            dir.delete()
        }
    }

    @Test
    fun `frames default to a cape's two to one shape and one tick each`() {
        val timeline = CapeTimeline.parse("""{"animation":{}}""", 64, 128)!!
        assertEquals(4, timeline.frames)
        assertEquals(32, timeline.frameHeight)
        assertEquals(listOf(0, 0, 1, 3, 0), listOf(0L, 49L, 50L, 199L, 200L).map(timeline::frameAt))
        assertEquals(3, timeline.frameAt(-1L), "a monotonic clock may start negative")
    }

    @Test
    fun `listed frames set the order and their own times`() {
        val timeline = CapeTimeline.parse("""{"animation":{"frametime":2,"height":32,"frames":[1,{"index":0,"time":4},{"index":1}]}}""", 64, 64)!!
        assertEquals(listOf(1, 0, 0, 1, 1), listOf(0L, 100L, 299L, 300L, 400L).map(timeline::frameAt))
    }

    @Test
    fun `a file with no animation is ignored and one that doesn't fit the sheet is rejected`() {
        assertNull(CapeTimeline.parse("{}", 64, 64))
        for (bad in listOf("""{"height":48}""", """{"width":32}""", """{"frametime":0}""", """{"frames":[2]}""", """{"height":0}""")) {
            assertThrows(IllegalArgumentException::class.java, { CapeTimeline.parse("""{"animation":$bad}""", 64, 64) }, bad)
        }
    }

    @Test
    fun `the file must sit beside the cape it names`() {
        val cape = File("a/cape.png")
        val mate = File("a/cape.png.mcmeta")
        assertEquals(mate, CapeTimeline.fileFor(cape, listOf(File("b/cape.png.mcmeta"), mate)))
        assertNull(CapeTimeline.fileFor(cape, listOf(File("a/other.png.mcmeta"))))
    }
}
