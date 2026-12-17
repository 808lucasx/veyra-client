package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticDefinition

private const val WARDROBE_ORIGIN = "https://89.144.42.173/veyra/dist/wardrobe/"
private val digest = Regex("[0-9a-f]{64}")

/** Only content-addressed bundles in Veyra's published collection use the larger mesh budget. */
internal fun CosmeticDefinition.isSharedWardrobe(): Boolean =
    url?.startsWith(WARDROBE_ORIGIN) == true && digest.matches(hash) && url == "$WARDROBE_ORIGIN$hash.zip"
