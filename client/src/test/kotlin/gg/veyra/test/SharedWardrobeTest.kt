package gg.veyra.test

import gg.veyra.client.cosmetics.isSharedWardrobe
import gg.veyra.client.network.http.responses.CosmeticDefinition
import gg.veyra.client.network.http.responses.CosmeticGroupResponse
import gg.veyra.client.network.http.responses.CosmeticType
import gg.veyra.client.network.http.responses.CosmeticVariant
import gg.veyra.client.network.http.responses.BodySlot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SharedWardrobeTest {
    private val hash = "ab".repeat(32)
    private val path = "https://89.144.42.173/veyra/dist/wardrobe/$hash.zip"

    @Test
    fun `server IDs and slots survive catalog flattening and select the shared loader`() {
        val variant = CosmeticVariant(433, "Shield", allowedSlots = listOf(BodySlot.LeftHand), url = path, hash = hash)
        val definition = CosmeticGroupResponse(433, type = CosmeticType.Glove, variants = listOf(variant)).flatten().single()
        assertTrue(definition.isSharedWardrobe())
        assertEquals(433, definition.id)
        assertEquals(BodySlot.LeftHand, definition.preferredSlot())
    }

    @Test
    fun `other hosts mismatched hashes and local definitions keep standard limits`() {
        val d = CosmeticDefinition(27, CosmeticType.Hat, hash = hash)
        assertFalse(d.isSharedWardrobe())
        assertFalse(d.copy(url = path.replace("89.144.42.173", "example.org")).isSharedWardrobe())
        assertFalse(d.copy(url = path, hash = "cd".repeat(32)).isSharedWardrobe())
        assertFalse(d.copy(url = path.replace(hash, "../other"), hash = "../other").isSharedWardrobe())
    }
}
