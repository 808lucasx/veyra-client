package gg.veyra.mixin.client.cosmetics;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.veyra.client.emotes.playback.EmotePoser;
import net.minecraft.client.render.platform.GlStateManager;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerRenderer;
import net.minecraft.client.render.entity.layer.CapeLayer;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.resources.Identifier;
import gg.veyra.client.cosmetics.render.CapeLayers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(CapeLayer.class)
public abstract class MixinLegacyCapeLayer {
    @Shadow
    @Final
    private PlayerRenderer parent;

    @Unique
    private Identifier veyra$texture;

    // Wrap the whole layer so LegacyWaveyCapes' early render inherits the same attachment.
    @WrapMethod(method = "render(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFFFFFF)V")
    private void veyra$followTorso(ClientPlayerEntity player, float walk, float speed, float delta, float age, float yaw, float pitch, float scale, Operation<Void> original) {
        PlayerModel model = parent.getModel();
        if (!EmotePoser.isPosed(model, player)) {
            original.call(player, walk, speed, delta, age, yaw, pitch, scale);
            return;
        }
        GlStateManager.pushMatrix();
        try {
            model.body.transform(scale);
            original.call(player, walk, speed, delta, age, yaw, pitch, scale);
        } finally {
            GlStateManager.popMatrix();
        }
    }

    @ModifyArg(method = "render(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/PlayerRenderer;bindTexture(Lnet/minecraft/resource/Identifier;)V"))
    private Identifier veyra$captureTexture(Identifier texture) {
        veyra$texture = texture;
        return texture;
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/entity/PlayerModel;renderCape(F)V"))
    private void veyra$capeLayers(PlayerModel model, float scale, Operation<Void> original, @Local(argsOnly = true) ClientPlayerEntity player, @Local(argsOnly = true, ordinal = 2) float tickDelta) {
        Identifier texture = veyra$texture;
        veyra$texture = null;
        CapeLayers.renderLegacy(texture, parent, player, tickDelta, () -> original.call(model, scale));
    }
}
*///?}
