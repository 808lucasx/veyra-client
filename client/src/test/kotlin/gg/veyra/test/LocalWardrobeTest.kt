package gg.veyra.test

import gg.veyra.client.cosmetics.LocalWardrobe
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.network.http.responses.CosmeticType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class LocalWardrobeTest {
    @TempDir
    lateinit var dir: Path

    @Test
    fun `local ids are stable and never contain remote endpoints`() {
        val path = dir.resolve("index.tsv")
        assertEquals(0, LocalWardrobe.readIndex(path).size)
        Files.writeString(path, "17\tleft_hand\t${"a".repeat(64)}\tShield\n")
        val item = LocalWardrobe.readIndex(path).getValue(1_900_000_017)
        assertEquals(BodySlot.LeftHand, item.preferredSlot())
        assertEquals(CosmeticType.Glove, item.type)
        assertNull(item.url)
    }

    @Test
    fun `invalid index entries reject the whole pack`() {
        val good = "1\tcape\t${"b".repeat(64)}\tOcean\n"
        for (bad in listOf(good, "12\that\t../secret\tHat", good.replace("cape", "unknown"), "-1" + good)) {
            val path = Files.writeString(dir.resolve("index.tsv"), good + bad)
            assertThrows(RuntimeException::class.java) { LocalWardrobe.readIndex(path) }
        }
    }
}
