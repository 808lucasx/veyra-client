package gg.veyra.mixin.client.lobby;

import java.io.File;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Minecraft appends "screenshots" itself. Only redirect the screenshot call, never gameDirectory. */
@Mixin(Screenshot.class)
abstract class MixinScreenshotDirectory {
    //? if = 1.8.9 {
    /*@ModifyVariable(method = "take(Ljava/io/File;Ljava/lang/String;IILnet/minecraft/client/render/pipeline/RenderTarget;)Lnet/minecraft/text/Text;", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    *///?} elif = 1.21.1 {
    /*@ModifyVariable(method = "grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    *///?} else {
    @ModifyVariable(method = "grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    //?}
    private static File veyra$screenshotRoot(File gameDirectory) {
        String path = System.getProperty("veyra.screenshotRoot");
        if (path == null || path.isEmpty()) return gameDirectory;
        File root = new File(path);
        return root.isAbsolute() && root.isDirectory() ? root : gameDirectory;
    }
}
