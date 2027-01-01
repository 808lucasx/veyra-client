package gg.veyra.test

import gg.veyra.client.cosmetics.fetchStorePages
import gg.veyra.client.network.http.responses.CosmeticSearchResponse
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import gg.veyra.client.network.http.responses.CosmeticType
import gg.veyra.client.network.http.responses.Pagination
import gg.veyra.client.network.http.responses.StoreVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StorePagesTest {
    private fun response(page: Int, pages: Long, items: List<CosmeticStoreInfo>) = CosmeticSearchResponse(
        results = items,
        pagination = Pagination(page = page.toLong(), totalPages = pages),
    )

    @Test
    fun `loads all sixty pages including Blackthorn beyond the old cutoff`() = runBlocking {
        val catalogue = (1..5961).map { CosmeticStoreInfo(it, "Cosmetic $it", type = CosmeticType.Cape) } +
            CosmeticStoreInfo(6180, "Blackthorn", type = CosmeticType.Cape)
        val pages = catalogue.chunked(100)
        val requested = mutableListOf<Int>()
        val result = fetchStorePages { page ->
            requested += page
            response(page, pages.size.toLong(), pages[page - 1])
        }!!
        assertFalse(result.partial)
        assertEquals((1..60).toList(), requested)
        assertEquals(catalogue, result.items)
        assertEquals("Blackthorn", result.items.single { it.id == 6180 }.name)
    }

    @Test
    fun `overlapping pages preserve order and grouped variants`() = runBlocking {
        val first = CosmeticStoreInfo(1, variants = listOf(StoreVariant(1), StoreVariant(2)))
        val second = CosmeticStoreInfo(3)
        val result = fetchStorePages { page ->
            response(page, 2, if (page == 1) listOf(first) else listOf(first, second))
        }!!
        assertFalse(result.partial)
        assertEquals(listOf(first, second), result.items)
        assertEquals(listOf(1, 2), result.items.first().variantList.map { it.id })
    }

    @Test
    fun `failure after page ten is partial rather than a successful truncated catalogue`() = runBlocking {
        val result = fetchStorePages { page ->
            if (page == 11) null else response(page, 60, listOf(CosmeticStoreInfo(page)))
        }!!
        assertTrue(result.partial)
        assertEquals((1..10).toList(), result.items.map { it.id })
    }

    @Test
    fun `a first-page failure leaves the existing cache alone`() = runBlocking {
        assertNull(fetchStorePages { null })
    }

    @Test
    fun `an empty catalogue completes after one request`() = runBlocking {
        var requests = 0
        val result = fetchStorePages { page ->
            requests++
            response(page, 0, emptyList())
        }!!
        assertFalse(result.partial)
        assertTrue(result.items.isEmpty())
        assertEquals(1, requests)
    }

    @Test
    fun `an unexpectedly empty intermediate page is not marked complete`() = runBlocking {
        val requested = mutableListOf<Int>()
        val result = fetchStorePages { page ->
            requested += page
            response(page, 60, if (page == 1) listOf(CosmeticStoreInfo(1)) else emptyList())
        }!!
        assertTrue(result.partial)
        assertEquals(listOf(1, 2), requested)
    }

    @Test
    fun `closing the screen can cancel pagination`() {
        assertThrows(CancellationException::class.java) {
            runBlocking { fetchStorePages { throw CancellationException("Screen closed") } }
        }
    }
}
