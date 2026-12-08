package gg.veyra.client.cosmetics

//? if > 1.8.9 {
import net.minecraft.client.player.AbstractClientPlayer
//?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity as AbstractClientPlayer
*///?}
import gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess
import gg.veyra.client.cosmetics.runtime.AttachedCosmetic
import gg.veyra.client.network.http.responses.BodySlot

object CosmeticApi {
    fun equippedSlot(player: AbstractClientPlayer, slot: BodySlot): CosmeticEquipment.EquippedEntry? =
        (player as PlayerCosmeticsAccess).`veyra$cosmeticEquipment`().get(slot)

    fun equipLocal(player: AbstractClientPlayer, cosmetic: AttachedCosmetic): Boolean =
        (player as PlayerCosmeticsAccess).`veyra$cosmeticEquipment`().equip(cosmetic)

    fun unequipSlot(player: AbstractClientPlayer, slot: BodySlot): Boolean =
        (player as PlayerCosmeticsAccess).`veyra$cosmeticEquipment`().unequip(slot)
}
