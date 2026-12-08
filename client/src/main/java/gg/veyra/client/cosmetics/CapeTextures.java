package gg.veyra.client.cosmetics;

import gg.veyra.client.VeyraClient;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

//? if >=1.21 {
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
//?} else {
/*import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.DynamicTexture;
*///?}

/**
 * Uploads verified Veyra cape assets as GPU textures and hands out their texture ids.
 * Texture work is confined to the render thread; other threads always get {@code null}.
 */
public final class CapeTextures {
    //? if >=1.21 {
    private record Registered(String sha1, Identifier location) {}
    //?} else {
    /*private record Registered(String sha1, net.minecraft.resource.Identifier location) {}
    *///?}

    private static final Map<String, Registered> registered = new HashMap<>();
    private static volatile Thread renderThread;

    private CapeTextures() {}

    /** Called once from the client initializer, which runs on the render thread. */
    public static void bindRenderThread() {
        renderThread = Thread.currentThread();
    }

    //? if >=1.21 {
    public static Identifier cape(UUID player) {
    //?} else {
    /*public static net.minecraft.resource.Identifier cape(UUID player) {
    *///?}
        if (Thread.currentThread() != renderThread) return null;
        Cosmetics.Asset asset = Cosmetics.equippedAsset(player, "cape");
        if (asset == null) return null;

        Registered known = registered.get(asset.id());
        if (known != null && known.sha1().equals(asset.sha1())) return known.location();

        //? if >=1.21 {
        Identifier location = Identifier.fromNamespaceAndPath(VeyraClient.MOD_ID, "cosmetics/" + asset.id());
        //?} else {
        /*net.minecraft.resource.Identifier location = new net.minecraft.resource.Identifier(VeyraClient.MOD_ID, "cosmetics/" + asset.id());
        *///?}
        try {
            //? if >=1.21.9 {
            Minecraft.getInstance().getTextureManager().register(location,
                    new DynamicTexture(() -> "Veyra cosmetic " + asset.id(), NativeImage.read(asset.png())));
            //?} else if >=1.21 {
            /*Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(NativeImage.read(asset.png())));
            *///?} else {
            /*Minecraft.getInstance().getTextureManager().register(location,
                    new DynamicTexture(ImageIO.read(new ByteArrayInputStream(asset.png()))));
            *///?}
        } catch (Exception e) {
            VeyraClient.LOGGER.warn("Could not load cosmetic texture {}: {}", asset.id(), e.toString());
            location = null;
        }
        // A failed upload is remembered too, so it is not retried every frame
        registered.put(asset.id(), new Registered(asset.sha1(), location));
        return location;
    }
}
