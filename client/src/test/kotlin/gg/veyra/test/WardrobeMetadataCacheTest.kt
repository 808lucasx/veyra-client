package gg.veyra.test

import gg.veyra.client.cosmetics.WardrobeMetadata
import gg.veyra.client.cosmetics.WardrobeMetadataCache
import gg.veyra.client.network.http.responses.*
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class WardrobeMetadataCacheTest {
    @TempDir lateinit var directory: Path

    private fun metadata(): WardrobeMetadata {
        val groups = (1..5961).map { id ->
            CosmeticGroupResponse(id, type = CosmeticType.Cape, variants = listOf(CosmeticVariant(id, hash = "hash-$id")))
        } + CosmeticGroupResponse(6180, type = CosmeticType.Cape, name = "Blackthorn", variants = listOf(
            CosmeticVariant(6180, "Blackthorn", hash = "blackthorn", allowedSlots = listOf(BodySlot.Cape)),
        ))
        return WardrobeMetadata(CosmeticList(groups), groups, listOf(EmoteDefinition(7000, "Emote", hash = "emote")))
    }

    @Test
    fun `restart restores the entire owned catalogue including Blackthorn and emotes`() = runBlocking {
        val saved = metadata()
        WardrobeMetadataCache(directory).write("server|account", saved)
        val restored = WardrobeMetadataCache(directory).read("server|account")!!
        assertEquals(saved, restored)
        assertEquals(5962, restored.owned.size)
        assertEquals("Blackthorn", restored.owned.last().name)
        assertEquals(6180, restored.owned.last().flatten().single().id)
        assertEquals(7000, restored.emotes.single().id)
        Files.list(directory).use { assertEquals(1L, it.count()) }
    }

    @Test
    fun `account and server caches stay separate`() = runBlocking {
        val cache = WardrobeMetadataCache(directory)
        cache.write("server-a|account-a", metadata())
        assertNull(cache.read("server-a|account-b"))
        assertNull(cache.read("server-b|account-a"))
    }

    @Test
    fun `snapshot contains no equipment colour or authentication state`() = runBlocking {
        WardrobeMetadataCache(directory).write("key", metadata())
        val path = Files.list(directory).use { it.findFirst().orElseThrow() }
        val text = Files.readString(path)
        assertFalse(text.contains("\"equipped\""))
        assertFalse(text.contains("\"particle_color\""))
        assertFalse(text.contains("\"access_token\""))
    }

    @Test
    fun `damaged snapshot is ignored and can be replaced`() = runBlocking {
        val cache = WardrobeMetadataCache(directory)
        cache.write("key", metadata())
        val path = Files.list(directory).use { it.findFirst().orElseThrow() }
        Files.writeString(path, "broken")
        assertNull(cache.read("key"))
        cache.write("key", metadata())
        assertEquals("Blackthorn", cache.read("key")!!.owned.last().name)
    }

    @Test
    fun `failed disk writes do not block the live wardrobe`() = runBlocking {
        val blocked = directory.resolve("file")
        Files.writeString(blocked, "file")
        val cache = WardrobeMetadataCache(blocked)
        cache.write("key", metadata())
        assertNull(cache.read("key"))
    }
}
