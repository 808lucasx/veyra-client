package gg.veyra.test

import gg.veyra.client.cosmetics.*
import gg.veyra.client.network.http.responses.*
import java.nio.file.Path
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class WardrobeStoreLoaderTest {
    @TempDir lateinit var directory: Path
    private val catalogue get() = (1..5961).map { CosmeticStoreInfo(it, type = CosmeticType.Cape) } +
        CosmeticStoreInfo(6180, "Blackthorn", type = CosmeticType.Cape)

    @Test
    fun `wardrobe publishes early then saves all sixty pages including Blackthorn`() = runBlocking {
        val disk = StoreDiskCache(directory)
        val items = catalogue
        val pages = items.chunked(100)
        val first = CompletableDeferred<List<CosmeticStoreInfo>>()
        val release = CompletableDeferred<Unit>()
        val load = async {
            loadWardrobeStoreCatalogue("key", disk, null, publish = { shown, _ -> first.complete(shown) }) { page ->
                if (page > 1) release.await()
                CosmeticSearchResponse(pages[page - 1], Pagination(totalPages = 60))
            }
        }
        try {
            assertEquals(pages.first(), withTimeout(5_000) { first.await() })
            assertFalse(load.isCompleted)
            assertNull(disk.read("key"))
        } finally { release.complete(Unit) }
        assertFalse(load.await()!!.partial)
        assertEquals(items, StoreDiskCache(directory).read("key"))
    }

    @Test
    fun `complete saved Blackthorn stays visible throughout a failed refresh`() = runBlocking {
        val disk = StoreDiskCache(directory)
        val saved = catalogue
        disk.write("key", StorePageResults(saved, false))
        val shown = mutableListOf<List<CosmeticStoreInfo>>()
        val result = loadWardrobeStoreCatalogue("key", disk, null, publish = { items, complete ->
            assertTrue(complete)
            shown += items
        }) { page ->
            if (page == 1) CosmeticSearchResponse(saved.take(100), Pagination(totalPages = 60)) else null
        }
        assertTrue(result!!.partial)
        assertEquals(listOf(saved), shown)
        assertEquals(saved, disk.read("key"))
    }

    @Test
    fun `other account cannot receive a cached wardrobe store catalogue`() = runBlocking {
        val disk = StoreDiskCache(directory)
        disk.write("first-account", StorePageResults(catalogue, false))
        val shown = mutableListOf<List<CosmeticStoreInfo>>()
        val result = loadWardrobeStoreCatalogue("other-account", disk, null, publish = { items, _ -> shown += items }) { null }
        assertNull(result)
        assertTrue(shown.isEmpty())
    }
}
