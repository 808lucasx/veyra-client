package gg.veyra.client.features

import net.minecraft.client.Minecraft

/** Re-meshes the loaded world so the "Short Plants" switch takes effect straight away. */
object ShortPlants {
    fun rebuild() {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        mc.execute {
            //? if >= 26.2 {
            mc.levelExtractor.allChanged()
            //?} else {
            /*mc.levelRenderer.allChanged()
            *///?}
        }
        //?} else {
        /*mc.executeTask(Runnable { mc.worldRenderer?.reload() })
        *///?}
    }
}
