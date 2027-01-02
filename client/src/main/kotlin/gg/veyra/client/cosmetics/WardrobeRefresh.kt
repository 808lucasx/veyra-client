package gg.veyra.client.cosmetics

import gg.veyra.client.VeyraConfig
import gg.veyra.client.utils.ClientPlatform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal fun cosmeticCatalogueKey(): String = "${VeyraConfig.apiUrl.url.trimEnd('/')}|${ClientPlatform.localPlayerUuid()}"

/** Fetch both independent responses together, but apply player data after the catalogue. */
internal suspend fun refreshWardrobeMetadata(
    catalogue: suspend () -> Unit,
    player: suspend (suspend () -> Unit) -> Unit,
) = coroutineScope {
    val catalogueApplied = CompletableDeferred<Unit>()
    val playerRefresh = async { player { catalogueApplied.await() } }
    try { catalogue() } finally { catalogueApplied.complete(Unit) }
    playerRefresh.await()
}
