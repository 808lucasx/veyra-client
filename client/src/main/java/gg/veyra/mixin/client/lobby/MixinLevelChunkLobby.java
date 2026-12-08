package gg.veyra.mixin.client.lobby;

//? if >= 26.1 {
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import gg.veyra.client.lobby.LobbyRegistries;
import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class MixinLevelChunkLobby {
    @Shadow
    @Final
    Level level;

    @Inject(method = "createBlockEntity", at = @At("HEAD"), cancellable = true)
    private void veyra$noLobbyBlockEntitiesUnbound(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (!LobbyRegistries.componentsBound() && LobbyScene.INSTANCE.isSceneLevel(this.level)) cir.setReturnValue(null);
    }
}
//?}
