package gg.veyra.client.cosmetics.render

import net.minecraft.client.Minecraft
import java.util.UUID
import kotlin.math.abs

//? if > 1.8.9 {
import net.minecraft.client.renderer.BiomeColors
import net.minecraft.world.entity.player.Player
//?} else {
/*import net.minecraft.client.world.color.BiomeColors
import net.minecraft.entity.living.player.PlayerEntity as Player
*///?}

/** What Lunar's cape shaders know about their wearer. */
internal object CapeInputs {
    /** Lunar's own colours for a cape without a wearer. Veyra has no Lunar+ colours, so that one is for everybody. */
    private const val PLUS_COLOR = 0x00E519
    private const val FOLIAGE = 0x77AB2F
    private const val FULL_GLOW_SPEED = 8.0
    private const val TICKS_PER_SECOND = 20.0
    private const val HISTORY = 20
    private const val MAX_HISTORIES = 128

    private val start = System.nanoTime()
    private val histories = HashMap<UUID, History>()

    /** The wearer's speed over the last second. */
    private class History {
        private val x = DoubleArray(HISTORY)
        private val y = DoubleArray(HISTORY)
        private val z = DoubleArray(HISTORY)
        private var size = 0
        private var next = 0
        private var tick = -1

        fun add(tick: Int, dx: Double, dy: Double, dz: Double) {
            if (tick == this.tick) return
            this.tick = tick
            x[next] = dx
            y[next] = dy
            z[next] = dz
            next = (next + 1) % HISTORY
            if (size < HISTORY) size++
        }

        fun speed(): Double = (abs(x.sum()) + abs(y.sum()) + abs(z.sum())) / size.coerceAtLeast(1) * TICKS_PER_SECOND
    }

    fun millis(): Int = ((System.nanoTime() - start) / 1_000_000L).toInt()

    /** How much the Lunar+ cape glows, from 0 to 1. */
    fun glow(player: Player?): Float {
        if (player == null) return 0f
        if (histories.size > MAX_HISTORIES) histories.clear()
        val history = histories.getOrPut(player.uuid, ::History)
        //? if > 1.8.9 {
        history.add(player.tickCount, player.x - player.xOld, player.y - player.yOld, player.z - player.zOld)
        //?} else {
        /*history.add(player.ticks, player.x - player.lastX, player.y - player.lastY, player.z - player.lastZ)
        *///?}
        return (history.speed() / FULL_GLOW_SPEED).coerceIn(0.0, 1.0).toFloat()
    }

    /** The wearer's colour for [shader] as 0xRRGGBB. */
    fun color(shader: CapeShader, player: Player?): Int {
        if (shader.input != CapeShader.Input.BIOME) return PLUS_COLOR
        //? if > 1.8.9 {
        val level = Minecraft.getInstance().level
        //?} else {
        /*val level = Minecraft.getInstance().world
        *///?}
        if (player == null || level == null) return FOLIAGE
        //? if > 1.8.9 {
        return BiomeColors.getAverageFoliageColor(level, player.blockPosition()) and 0xFFFFFF
        //?} else {
        /*return BiomeColors.getFoliageColor(level, net.minecraft.util.math.BlockPos(player)) and 0xFFFFFF
        *///?}
    }
}
