package gg.veyra.mixin.client;

//? if = 1.8.9 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.WorldSettings;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import gg.veyra.mixin.client.access.MinecraftServerAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraftStartGame {
    @Unique
    private static final Logger veyra$LOGGER = LogManager.getLogger("Veyra");

    @Unique
    private static final long veyra$STOP_WAIT_MILLIS = 10_000L;

    @Shadow
    private IntegratedServer server;

    @Unique
    private Thread veyra$stoppingServer;

    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At("HEAD"))
    private void veyra$rememberStoppingServer(ClientWorld world, String message, CallbackInfo ci) {
        if (world == null && server != null) veyra$stoppingServer = ((MinecraftServerAccessor) server).veyra$getThread();
    }

    @Inject(method = "startGame(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/WorldSettings;)V", at = @At("HEAD"))
    private void veyra$waitForStoppingServer(String folder, String name, WorldSettings settings, CallbackInfo ci) {
        Thread previous = veyra$stoppingServer;
        veyra$stoppingServer = null;
        if (previous == null || !previous.isAlive() || previous == Thread.currentThread()) return;
        try {
            previous.join(veyra$STOP_WAIT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (previous.isAlive()) veyra$LOGGER.debug("Previous integrated server is still stopping after {} ms; starting the new one anyway", veyra$STOP_WAIT_MILLIS);
    }
}
*///?}
