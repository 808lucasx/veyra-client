package gg.veyra.mixin.client.cosmetics;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import gg.veyra.client.cosmetics.CosmeticEquipment;
import gg.veyra.client.cosmetics.PlayerSkinCache;
import gg.veyra.client.cosmetics.access.PlayerCapeAccess;
import gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess;
import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import gg.veyra.client.cosmetics.capes.CapeCache;
import gg.veyra.client.emotes.playback.EmoteController;
import gg.veyra.compat.LinkedModOutfits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

//? if >= 1.21.10 {
import net.minecraft.world.entity.player.PlayerSkin;
//?}

//? if < 1.21.10 {
/*import net.minecraft.client.resources.PlayerSkin;
*///?}

@Mixin(value = AbstractClientPlayer.class, priority = 1500)
public abstract class MixinAbstractClientPlayer implements PlayerEmotesAccess, PlayerCosmeticsAccess, PlayerCapeAccess {
    @Shadow
    private PlayerInfo playerInfo;

    @Unique
    private EmoteController veyra$emoteController;

    @Unique
    private CosmeticEquipment veyra$cosmeticEquipment;

    @Unique
    private final PlayerSkinCache veyra$skinCache = new PlayerSkinCache();

    @Override
    public EmoteController veyra$emoteController() {
        EmoteController controller = veyra$emoteController;
        if (controller == null) {
            controller = new EmoteController();
            veyra$emoteController = controller;
        }
        return controller;
    }

    @Override
    public CosmeticEquipment veyra$cosmeticEquipment() {
        CosmeticEquipment equipment = veyra$cosmeticEquipment;
        if (equipment == null) {
            equipment = new CosmeticEquipment();
            veyra$cosmeticEquipment = equipment;
        }
        return equipment;
    }

    @Override
    public CapeCache veyra$capeCache() {
        return veyra$skinCache.getCapes();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void veyra$tickEmote(CallbackInfo ci) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        veyra$emoteController().tick(self);
        LinkedModOutfits.tick(self, self.getUUID(), self.tickCount);
    }

    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin veyra$replaceCapeTexture(PlayerSkin original) {
        if (this.playerInfo == null) {
            return original;
        }

        GameProfile profile = this.playerInfo.getProfile();
        //~ if >= 1.21.10 'getId' -> 'id'
        UUID player = profile.id();
        return veyra$skinCache.apply(player, profile, original);
    }
}
//?} else {
/*import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.world.World;
import gg.veyra.client.VeyraConfig;
import gg.veyra.client.cosmetics.CapeResolver;
import gg.veyra.client.cosmetics.CosmeticEquipment;
import gg.veyra.client.cosmetics.LocalSkinOverride;
import gg.veyra.client.cosmetics.MojangSkinService;
import gg.veyra.client.cosmetics.access.PlayerCapeAccess;
import gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess;
import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import gg.veyra.client.cosmetics.access.VanillaCapeLookup;
import gg.veyra.client.cosmetics.capes.CapeCache;
import gg.veyra.client.cosmetics.capes.CapeLook;
import gg.veyra.client.emotes.playback.EmoteController;
import gg.veyra.client.gui.preview.PreviewSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = ClientPlayerEntity.class, priority = 1500)
public abstract class MixinAbstractClientPlayer extends PlayerEntity implements PlayerEmotesAccess, PlayerCosmeticsAccess, PlayerCapeAccess, VanillaCapeLookup {
    @Unique
    private EmoteController veyra$emoteController;

    @Unique
    private CosmeticEquipment veyra$cosmeticEquipment;

    @Unique
    private final CapeCache veyra$capeCache = new CapeCache();

    private MixinAbstractClientPlayer(World world, GameProfile profile) {
        super(world, profile);
    }

    @Shadow
    protected abstract PlayerInfo getInfo();

    @Override
    public EmoteController veyra$emoteController() {
        EmoteController controller = veyra$emoteController;
        if (controller == null) {
            controller = new EmoteController();
            veyra$emoteController = controller;
        }
        return controller;
    }

    @Override
    public CosmeticEquipment veyra$cosmeticEquipment() {
        CosmeticEquipment equipment = veyra$cosmeticEquipment;
        if (equipment == null) {
            equipment = new CosmeticEquipment();
            veyra$cosmeticEquipment = equipment;
        }
        return equipment;
    }

    @Override
    public CapeCache veyra$capeCache() {
        return veyra$capeCache;
    }

    @Override
    public Object veyra$vanillaCape() {
        PlayerInfo info = getInfo();
        return info == null ? null : info.getCapeTexture();
    }

    @Override
    public void tick() {
        super.tick();
        veyra$emoteController().tick((ClientPlayerEntity) (Object) this);
    }

    @WrapMethod(method = "getCapeTextureLocation")
    private Identifier veyra$replaceCapeTexture(Operation<Identifier> operation) {
        Identifier original = operation.call();
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        String namespace = original == null ? null : original.getNamespace();
        CapeLook look = veyra$capeCache.resolve(self.getUuid(), self.getGameProfile().getName(), namespace, this);
        return CapeResolver.legacyCape(look, original, this);
    }

    @ModifyReturnValue(method = "getSkinTextureLocation()Lnet/minecraft/resource/Identifier;", at = @At("RETURN"))
    private Identifier veyra$replaceSkinTexture(Identifier original) {
        PreviewSkin skin = veyra$localSkin();
        return skin != null ? skin.getTexture() : original;
    }

    @ModifyReturnValue(method = "getModelType", at = @At("RETURN"))
    private String veyra$replaceSkinModel(String original) {
        PreviewSkin skin = veyra$localSkin();
        if (skin == null) return original;
        return skin.getSlim() ? "slim" : "default";
    }

    @Unique
    private PreviewSkin veyra$localSkin() {
        UUID playerId = ((ClientPlayerEntity) (Object) this).getUuid();
        PreviewSkin skin = LocalSkinOverride.forPlayer(playerId);
        if (skin == null) return null;
        PlayerInfo info = getInfo();
        return info == null || MojangSkinService.isStaleLocalSkin(playerId, info.getSkinTexture().toString()) ? skin : null;
    }

    @Inject(method = "getFovModifier", at = @At("HEAD"), cancellable = true)
    private void veyra$disableDynamicFov(CallbackInfoReturnable<Float> cir) {
        if (!VeyraConfig.getDynamicFov()) cir.setReturnValue(1.0F);
    }
}
*///?}
