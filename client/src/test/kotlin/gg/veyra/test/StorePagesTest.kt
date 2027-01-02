package gg.veyra.test

import gg.veyra.client.cosmetics.fetchStorePages
import gg.veyra.client.network.http.responses.CosmeticSearchResponse
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import gg.veyra.client.network.http.responses.CosmeticType
import gg.veyra.client.network.http.responses.Pagination
import gg.veyra.client.network.http.responses.StoreVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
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
        assertEquals((1..60).toList(), requested.sorted())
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
        assertTrue(2 in requested)
        assertTrue(requested.size < 60)
    }

    @Test
    fun `closing the screen can cancel pagination`() {
        assertThrows(CancellationException::class.java) {
            runBlocking { fetchStorePages { throw CancellationException("Screen closed") } }
        }
    }

    @Test
    fun `first page is visible before parallel requests finish and out of order pages retain Blackthorn`() = runBlocking {
        val firstVisible = CompletableDeferred<List<CosmeticStoreInfo>>()
        val fourInFlight = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val active = AtomicInteger()
        val maximum = AtomicInteger()
        val catalogue = (1..5961).map { CosmeticStoreInfo(it) } + CosmeticStoreInfo(6180, "Blackthorn")
        val pages = catalogue.chunked(100)
        val loading = async {
            fetchStorePages(onProgress = { firstVisible.complete(it) }) { page ->
                if (page > 1) {
                    val count = active.incrementAndGet()
                    maximum.accumulateAndGet(count, ::maxOf)
                    if (count == 4) fourInFlight.complete(Unit)
                    try {
                        release.await()
                        delay((5 - page % 4).toLong())
                    } finally { active.decrementAndGet() }
                }
                response(page, pages.size.toLong(), pages[page - 1])
            }!!
        }
        try {
            assertEquals(pages.first(), withTimeout(5_000) { firstVisible.await() })
            withTimeout(5_000) { fourInFlight.await() }
            assertFalse(loading.isCompleted)
            assertEquals(4, maximum.get())
        } finally { release.complete(Unit) }
        val loaded = loading.await()
        assertFalse(loaded.partial)
        assertEquals(catalogue, loaded.items)
        assertEquals("Blackthorn", loaded.items.last().name)
        assertEquals(pages.first(), firstVisible.await(), "Published snapshots must not mutate")
    }

    @Test
    fun `parallel request limit is shared between simultaneous catalogue loads`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val fourInFlight = CompletableDeferred<Unit>()
        val active = AtomicInteger()
        val maximum = AtomicInteger()
        suspend fun load() = fetchStorePages { page ->
            if (page > 1) {
                val count = active.incrementAndGet()
                maximum.accumulateAndGet(count, ::maxOf)
                if (count == 4) fourInFlight.complete(Unit)
                try { release.await() } finally { active.decrementAndGet() }
            }
            response(page, 5, listOf(CosmeticStoreInfo(page)))
        }
        val first = async { load() }
        val second = async { load() }
        try { withTimeout(5_000) { fourInFlight.await() } } finally { release.complete(Unit) }
        assertFalse(first.await()!!.partial)
        assertFalse(second.await()!!.partial)
        assertEquals(4, maximum.get())
    }

    @Test
    fun `cancelling a load stops its in flight page requests`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val active = AtomicInteger()
        val loading = async {
            fetchStorePages { page ->
                if (page > 1) {
                    active.incrementAndGet()
                    try {
                        started.complete(Unit)
                        awaitCancellation()
                    } finally { active.decrementAndGet() }
                }
                response(page, 60, listOf(CosmeticStoreInfo(page)))
            }
        }
        try { withTimeout(5_000) { started.await() } } finally { loading.cancelAndJoin() }
        assertEquals(0, active.get())
    }

    @Test
    fun `additional pages reported during refresh are loaded too`() = runBlocking {
        val result = fetchStorePages { page ->
            response(page, if (page == 1) 2 else 12, listOf(CosmeticStoreInfo(page)))
        }!!
        assertFalse(result.partial)
        assertEquals((1..12).toList(), result.items.map { it.id })
    }
}
