package gg.veyra.test

import gg.veyra.client.cosmetics.refreshWardrobeMetadata
import kotlinx.coroutines.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WardrobeRefreshTest {
    @Test
    fun `player request overlaps catalogue request but applies only after catalogue`() = runBlocking {
        val fetched = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        withTimeout(5_000) {
            refreshWardrobeMetadata(
                catalogue = { fetched.await(); order += "catalogue" },
                player = { afterCatalogue ->
                    fetched.complete(Unit)
                    afterCatalogue()
                    order += "player"
                },
            )
        }
        assertEquals(listOf("catalogue", "player"), order)
    }

    @Test
    fun `cancellation stops both metadata requests`() = runBlocking {
        val catalogueStarted = CompletableDeferred<Unit>()
        val playerStarted = CompletableDeferred<Unit>()
        var catalogueStopped = false
        var playerStopped = false
        val loading = async {
            refreshWardrobeMetadata(
                catalogue = { try { catalogueStarted.complete(Unit); awaitCancellation() } finally { catalogueStopped = true } },
                player = { try { playerStarted.complete(Unit); awaitCancellation() } finally { playerStopped = true } },
            )
        }
        try { withTimeout(5_000) { catalogueStarted.await(); playerStarted.await() } } finally { loading.cancelAndJoin() }
        assertTrue(catalogueStopped)
        assertTrue(playerStopped)
    }
}
