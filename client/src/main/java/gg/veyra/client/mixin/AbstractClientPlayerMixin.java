package gg.veyra.client.mixin;

//? if >=1.21.9 {
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.veyra.client.cosmetics.CapeTextures;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Swaps in the player's Veyra cape; vanilla then renders it as the cape and the elytra. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
    // The composed skin is cached so the per-frame getSkin call allocates nothing
    @Unique private PlayerSkin veyra$base;
    @Unique private Identifier veyra$cape;
    @Unique private PlayerSkin veyra$skin;

    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin veyra$applyCape(PlayerSkin skin) {
        Identifier cape = CapeTextures.cape(((AbstractClientPlayer) (Object) this).getUUID());
        if (cape == null) return skin;
        if (skin != veyra$base || cape != veyra$cape) {
            ClientAsset.Texture texture = new ClientAsset.ResourceTexture(cape, cape);
            veyra$skin = new PlayerSkin(skin.body(), texture, texture, skin.model(), skin.secure());
            veyra$base = skin;
            veyra$cape = cape;
        }
        return veyra$skin;
    }
}
//?} else if >=1.21 {
/*import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.veyra.client.cosmetics.CapeTextures;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
    @Unique private PlayerSkin veyra$base;
    @Unique private Identifier veyra$cape;
    @Unique private PlayerSkin veyra$skin;

    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin veyra$applyCape(PlayerSkin skin) {
        Identifier cape = CapeTextures.cape(((AbstractClientPlayer) (Object) this).getUUID());
        if (cape == null) return skin;
        if (skin != veyra$base || cape != veyra$cape) {
            veyra$skin = new PlayerSkin(skin.texture(), skin.textureUrl(), cape, cape, skin.model(), skin.secure());
            veyra$base = skin;
            veyra$cape = cape;
        }
        return veyra$skin;
    }
}
*///?} else {
/*import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.veyra.client.cosmetics.CapeTextures;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPlayerEntity.class)
abstract class AbstractClientPlayerMixin {
    @ModifyReturnValue(method = "getCapeTextureLocation", at = @At("RETURN"))
    private net.minecraft.resource.Identifier veyra$applyCape(net.minecraft.resource.Identifier original) {
        net.minecraft.resource.Identifier cape = CapeTextures.cape(((ClientPlayerEntity) (Object) this).getUuid());
        return cape != null ? cape : original;
    }
}
*///?}
