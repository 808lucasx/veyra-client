package gg.veyra.client.pets

import org.polyfrost.plusrenderer.Renderer
import gg.veyra.client.CosmeticMotion
import gg.veyra.client.cosmetics.signals.PlayerSignals
import gg.veyra.client.lunar.LunarPose
import gg.veyra.client.lunar.LunarRig

/** Poses a companion with its Lunar program, in place of the pet states of plusrenderer. */
internal class LunarCompanion private constructor(private val lunar: LunarPose, geometry: String, width: Int, height: Int) {
    val rig: LunarRig = lunar.shape(geometry, 1, width, height, QUERIES)

    private val poseAt = PARTS * Renderer.ROOT_FLOATS + QUERIES.size
    private val row = FloatArray(poseAt + lunar.poseFloats()).also { row ->
        for (part in 0 until PARTS) row.fill(1f, part * Renderer.ROOT_FLOATS + 9, (part + 1) * Renderer.ROOT_FLOATS)
    }
    private val bones = FloatArray(rig.boneCount() * Renderer.ROOT_FLOATS)

    /** Writes a matrix per bone to [out] at [at]. The root at [rootAt] and the signals at [signalsAt] are read from [input]. */
    fun pose(
        wearer: Long,
        clock: Double,
        preview: Boolean,
        motion: CosmeticMotion,
        variables: FloatArray,
        variablesAt: Int,
        input: FloatArray,
        rootAt: Int,
        signalsAt: Int,
        out: FloatArray,
        at: Int,
    ) {
        val now = when (motion) {
            CosmeticMotion.OFF -> 0.0
            CosmeticMotion.REDUCED -> clock * 0.5
            CosmeticMotion.FULL -> clock
        }
        val queries = PARTS * Renderer.ROOT_FLOATS
        val speed = variables[variablesAt + PetVariables.SPEED]
        row[queries] = if (speed > MOVING_SPEED) 1f else 0f
        row[queries + 1] = if (variables[variablesAt + PetVariables.MODE] == PetVariables.WANDERING) 1f else 0f
        row[queries + 2] = variables[variablesAt + PetVariables.DISTANCE]
        row[queries + 3] = variables[variablesAt + PetVariables.IN_WATER]
        row[queries + 4] = variables[variablesAt + PetVariables.ON_GROUND]
        row[queries + 5] = speed
        // the program takes the same speed under the names scripts use
        row[queries + 6] = speed
        row[queries + 7] = input[signalsAt + PlayerSignals.IS_SNEAKING]
        lunar.sample(wearer, now, preview, row, queries, poseAt, false)
        lunar.matrices(row, 0, PARTS, poseAt, 0, 1f, bones, 0)
        for (bone in 0 until rig.boneCount()) {
            val b = bone * Renderer.ROOT_FLOATS
            for (line in 0 until 3) {
                // the rig is in blocks with Y down and its front at -Z, the root takes pixels with Y up and the front at +Z
                val x = input[rootAt + line * 4] * PIXELS
                val y = input[rootAt + line * 4 + 1] * -PIXELS
                val z = input[rootAt + line * 4 + 2] * -PIXELS
                for (column in 0 until 4) {
                    out[at + b + line * 4 + column] = x * bones[b + column] + y * bones[b + 4 + column] + z * bones[b + 8 + column]
                }
                out[at + b + line * 4 + 3] += input[rootAt + line * 4 + 3]
            }
        }
    }

    fun forget(wearer: Long) = lunar.forget(wearer)

    companion object {
        private const val PARTS = 8
        private const val PIXELS = 16f
        private const val MOVING_SPEED = 0.25f
        private val QUERIES = arrayOf(
            "companion_moving", "companion_wandering", "owner_distance", "is_in_water", "is_on_ground",
            "ground_speed", "modified_move_speed", "is_sneaking",
        )

        /** The companion of the bundle with this [content], or null if it isn't a Lunar one. */
        fun of(content: String, geometry: String?, width: Int, height: Int): LunarCompanion? {
            if (geometry == null) return null
            return LunarCompanion(LunarPose.find(content) ?: return null, geometry, width, height)
        }
    }
}
