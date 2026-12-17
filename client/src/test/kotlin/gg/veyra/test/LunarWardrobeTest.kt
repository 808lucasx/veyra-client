package gg.veyra.test

import gg.veyra.client.cosmetics.CosmeticGroupView
import gg.veyra.client.gui.wardrobe.WardrobeEntry
import gg.veyra.client.gui.wardrobe.lunarEntries
import gg.veyra.client.gui.wardrobe.wardrobeItems
import gg.veyra.client.network.http.responses.CosmeticDefinition
import gg.veyra.client.network.http.responses.CosmeticType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LunarWardrobeTest {
    private fun definition(id: Int, type: CosmeticType, name: String): CosmeticDefinition {
        val hash = id.toString(16).padStart(64, '0')
        return CosmeticDefinition(id, type, name, "https://89.144.42.173/veyra/dist/wardrobe/$hash.zip", hash)
    }

    private fun items(definitions: List<CosmeticDefinition>, owned: Set<Int>) = wardrobeItems(
        definitions.filter { it.type != CosmeticType.Emote }.map {
            CosmeticGroupView(it.id, it.type, it.name, emptyList(), listOf(it))
        },
        definitions.filter { it.type == CosmeticType.Emote }, owned, emptySet(), null,
    )

    @Test
    fun `both pet slots are browsable without duplicate grid keys or changing equipment slots`() {
        val all = listOf(
            definition(1, CosmeticType.Shoulder, "Cockatiel"),
            definition(2, CosmeticType.Pet, "Neon Snake"),
            definition(3, CosmeticType.Aura, "Embers"),
            definition(4, CosmeticType.Emote, "Dance"),
            definition(5, CosmeticType.Pet, "Other").copy(url = null),
            definition(6, CosmeticType.Pet, "Unowned"),
        )
        val list = items(all, (1..5).toSet())
        val entries = lunarEntries(list, "lunar")
        assertEquals(entries.size, entries.map { it.key }.distinct().size)
        val owned = entries.filterIsInstance<WardrobeEntry.Owned>().map { it.item }
        assertEquals(listOf(1, 2, 3, 4), owned.map { it.id })
        assertEquals(2, owned.count { it.inCategory(CosmeticType.Pet) })
        assertEquals(CosmeticType.Shoulder, owned.first().type)
        assertTrue(owned.first().matchesSearch("Lunar pet cockatiel"))
        assertTrue(owned.last().matchesSearch("emotes"))
    }

    @Test
    fun `large collections keep the last entries including emotes`() {
        val types = mapOf(CosmeticType.Shoulder to 457, CosmeticType.Pet to 39,
            CosmeticType.Aura to 65, CosmeticType.Emote to 183)
        var id = 100
        val defs = types.flatMap { (type, count) -> List(count) { definition(++id, type, "Item $id") } }
        val list = items(defs, defs.map { it.id }.toSet())
        val owned = lunarEntries(list, "").filterIsInstance<WardrobeEntry.Owned>()
        assertEquals(744, owned.map { it.key }.distinct().size)
        assertEquals(496, owned.count { it.item.category == CosmeticType.Pet })
        assertEquals(65, owned.count { it.item.category == CosmeticType.Aura })
        assertEquals(183, owned.count { it.item.category == CosmeticType.Emote })
    }
}

