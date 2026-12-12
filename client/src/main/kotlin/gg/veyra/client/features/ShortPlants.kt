package gg.veyra.client.features

import gg.veyra.client.VeyraShortPlantsConfig
import net.minecraft.client.Minecraft
//? if > 1.8.9 {
import net.minecraft.world.level.block.DoublePlantBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf
//?} else {
/*import net.minecraft.block.DoublePlantBlock
import net.minecraft.block.state.BlockState
*///?}

object ShortPlants {
    /** Whether [state] is the upper half of a two-block plant while the switch is on. Chunk builders ask off the main thread. */
    @JvmStatic
    fun hides(state: BlockState): Boolean {
        if (!VeyraShortPlantsConfig.enabled || state.block !is DoublePlantBlock) return false
        //? if > 1.8.9 {
        return state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER
        //?} else {
        /*return state.get(DoublePlantBlock.HALF) == DoublePlantBlock.Half.UPPER
        *///?}
    }

    /** Re-meshes the loaded world so the "Short Plants" switch takes effect straight away. */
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
