package gg.veyra.test

import gg.veyra.client.emotes.playback.PartTransform
import gg.veyra.client.lunar.LunarEmote
import org.joml.Matrix4f
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class LunarEmoteTest {
    private val fresh = LunarEmote.find("fresh", 5.05f)!!

    private fun posed(emote: LunarEmote, seconds: Double) = FloatArray(LunarEmote.poseFloats()).also { emote.pose(seconds, it) }

    @Test
    fun `is found by name and length only`() {
        assertNotNull(LunarEmote.find("squat_kick", SQUAT_KICK_SECONDS))
        assertNull(LunarEmote.find("fresh", 2f))
        assertNull(LunarEmote.find("wave_of_veyra", 5.05f))
        assertNull(LunarEmote.find(null, 5.05f))
    }

    @Test
    fun `the resting body is the size of the vanilla player`() {
        val rest = FloatArray(LunarEmote.poseFloats())
        for (bone in 0 until rest.size / 12) for (axis in 0 until 3) rest[bone * 12 + axis * 5] = 1f
        for ((slim, width) in listOf(false to 0.5f, true to 0.4375f)) {
            val body = LunarEmote.body(slim)
            val points = FloatArray(body.vertices() * 3)
            body.skin(rest, points, FloatArray(points.size))
            val x = points.filterIndexed { i, _ -> i % 3 == 0 }
            val y = points.filterIndexed { i, _ -> i % 3 == 1 }
            assertTrue(x.max() in width..width + 0.04f && x.min() in -width - 0.04f..-width, "$slim ${x.min()} ${x.max()}")
            assertTrue(y.max() in 1.5f..1.54f && y.min() in -0.54f..-0.5f, "$slim ${y.min()} ${y.max()}")
        }
    }

    @Test
    fun `a looping emote repeats`() {
        val first = posed(fresh, 1.0)
        val second = posed(fresh, 1.0 + 5.05)
        for (i in first.indices) assertEquals(first[i], second[i], 1e-3f)
    }

    @Test
    fun `limbs bend`() {
        val pose = posed(LunarEmote.find("squat_kick", SQUAT_KICK_SECONDS)!!, 1.0)
        val upper = 10 * 12
        val lower = LunarEmote.RIGHT_ANKLE * 12
        assertTrue((0 until 12).any { abs(pose[upper + it] - pose[lower + it]) > 0.2f })
    }

    @Test
    fun `an unmoved bone leaves its part at rest`() {
        val rest = FloatArray(LunarEmote.poseFloats())
        for (bone in 0 until rest.size / 12) for (axis in 0 until 3) rest[bone * 12 + axis * 5] = 1f
        val part = PartTransform().decompose(LunarEmote.part(rest, LunarEmote.LEFT_WRIST, 5f, 2f, 0f, Matrix4f()))
        assertEquals(listOf(5f, 2f, 0f), listOf(part.x, part.y, part.z))
        assertEquals(0f, abs(part.xRot) + abs(part.yRot) + abs(part.zRot), 1e-6f)
    }

    @Test
    fun `a prop comes out when its emote says so`() {
        val skating = LunarEmote.find("ice_skating", 4f)!!
        assertEquals(5, skating.props())
        val pose = posed(skating, 1.5)
        assertEquals(listOf(false, false, true, true, true), List(5) { skating.prop(it, 1.5, pose, Matrix4f()) })
        assertTrue(skating.prop(0, 2.0, posed(skating, 2.0), Matrix4f()))
    }

    @Test
    fun `a prop with several textures shows one at a time`() {
        val breath = LunarEmote.find("lava_chicken", 18f)!!
        assertEquals(8, breath.props())
        for (tick in 1 until 60) {
            val pose = posed(breath, tick / 20.0)
            assertEquals(listOf(tick / 2 % 8), (0 until 8).filter { breath.prop(it, tick / 20.0 + 1e-4, pose, Matrix4f()) })
        }
    }

    @Test
    fun `few emotes take the cape off`() {
        assertTrue(fresh.cape())
        assertTrue(!LunarEmote.find("twerk", 0.7f)!!.cape())
    }

    private companion object {
        const val SQUAT_KICK_SECONDS = 232 / 20f
    }
}
