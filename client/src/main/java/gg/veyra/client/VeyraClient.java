package gg.veyra.client;

import gg.veyra.client.cosmetics.CapeTextures;
import gg.veyra.client.cosmetics.Cosmetics;
import net.fabricmc.api.ClientModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class VeyraClient implements ClientModInitializer {
    public static final String MOD_ID = "veyra";
    public static final Logger LOGGER = LogManager.getLogger("Veyra");

    @Override
    public void onInitializeClient() {
        CapeTextures.bindRenderThread();
        Cosmetics.start();
    }
}
