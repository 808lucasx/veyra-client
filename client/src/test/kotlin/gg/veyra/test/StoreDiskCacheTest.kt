package gg.veyra.test

import gg.veyra.client.cosmetics.StoreDiskCache
import gg.veyra.client.cosmetics.StorePageResults
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class StoreDiskCacheTest {
    @TempDir
    lateinit var directory: Path

    private val blackthorn = listOf(CosmeticStoreInfo(6180, "Blackthorn"))

    @Test
    fun `new cache instance can read a complete saved catalogue including Blackthorn`() = runBlocking {
        StoreDiskCache(directory).write("server|account", StorePageResults(blackthorn, partial = false))
        assertEquals(blackthorn, StoreDiskCache(directory).read("server|account"))
        Files.list(directory).use { assertEquals(1, it.count()) }
    }

    @Test
    fun `partial refresh cannot replace a complete cache`() = runBlocking {
        val cache = StoreDiskCache(directory)
        cache.write("key", StorePageResults(blackthorn, partial = false))
        cache.write("key", StorePageResults(listOf(CosmeticStoreInfo(1)), partial = true))
        assertEquals(blackthorn, cache.read("key"))
    }

    @Test
    fun `first partial load is not persisted as a complete catalogue`() = runBlocking {
        val cache = StoreDiskCache(directory)
        cache.write("key", StorePageResults(blackthorn, partial = true))
        assertNull(cache.read("key"))
        Files.list(directory).use { assertEquals(0, it.count()) }
    }

    @Test
    fun `different accounts and server endpoints do not share cached prices`() = runBlocking {
        val cache = StoreDiskCache(directory)
        cache.write("server-a|account-a", StorePageResults(blackthorn, partial = false))
        assertNull(cache.read("server-a|account-b"))
        assertNull(cache.read("server-b|account-a"))
        assertEquals(blackthorn, cache.read("server-a|account-a"))
    }

    @Test
    fun `damaged or future format cache is ignored and can be replaced`() = runBlocking {
        val cache = StoreDiskCache(directory)
        cache.write("key", StorePageResults(blackthorn, partial = false))
        val file = Files.list(directory).use { it.findFirst().orElseThrow() }
        Files.writeString(file, "broken JSON")
        assertNull(cache.read("key"))
        Files.writeString(file, """{"schema":99,"key":"key","items":[]}""")
        assertNull(cache.read("key"))
        cache.write("key", StorePageResults(blackthorn, partial = false))
        assertEquals(blackthorn, cache.read("key"))
    }

    @Test
    fun `cache write failure does not interrupt the live catalogue`() = runBlocking {
        val blocked = directory.resolve("not-a-directory")
        Files.writeString(blocked, "file")
        val cache = StoreDiskCache(blocked)
        cache.write("key", StorePageResults(blackthorn, partial = false))
        assertNull(cache.read("key"))
    }
}
