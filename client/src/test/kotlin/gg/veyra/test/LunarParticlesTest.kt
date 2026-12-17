package gg.veyra.test

import gg.veyra.client.lunar.LunarEmote
import gg.veyra.client.lunar.LunarParticles
import org.joml.Matrix4f
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.polyfrost.plusrenderer.Renderer
import kotlin.math.abs

class LunarParticlesTest {
    private val still = LunarParticles.Bones { _, into -> into.translation(0f, 2f, 0f) }
    private val floor = LunarParticles.World { _, y, _, radius, motion ->
        if (y - radius + motion[1] < 0) motion[1] = radius - y
        true
    }
    private val view = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f)

    /** Plays [effect] and returns the most quads it showed at once. */
    private fun run(particles: LunarParticles, effect: LunarParticles.Effect, seconds: Double, cycle: Int = 0): Int {
        var most = 0
        for (frame in 0..(seconds * 60).toInt()) {
            particles.play(effect, frame / 3.0, cycle, cycle > 0, frame / 60.0, still, floor)
            particles.build(0.0, 1.0, 10.0, view, 3, still, 0x7CBD6B, false)
            most = maxOf(most, particles.count())
            for (at in 0 until particles.count() * Renderer.QUAD_FLOATS) assertTrue(particles.quads()[at].isFinite(), "at $frame")
            for (quad in 0 until particles.count()) assertTrue(particles.quads()[quad * Renderer.QUAD_FLOATS].toInt() in LunarParticles.TEXTURES.indices)
        }
        return most
    }

    @Test
    fun `every emote effect shows particles that fade out after it`() {
        for (name in EMOTES) {
            val effect = requireNotNull(LunarParticles.emote(name)) { name }
            val particles = LunarParticles()
            assertTrue(run(particles, effect, 20.0) > 0, "$name shows nothing")
            for (tick in 0..20 * 60) particles.fade(20 + tick / 20.0, floor)
            assertTrue(particles.finished(), "$name never ends")
        }
    }

    @Test
    fun `cosmetic effects repeat`() {
        for (name in listOf("easter_petals", "sparkleaura", "heart_aura", "jetpack_fire")) {
            val effect = requireNotNull(LunarParticles.effect(name)) { name }
            assertTrue(run(LunarParticles(), effect, 9.0, 60) > 0, name)
        }
    }

    @Test
    fun `particles stay above the floor`() {
        val particles = LunarParticles()
        val effect = LunarParticles.emote("popcorn")!!
        run(particles, effect, 4.0)
        particles.build(0.0, 0.0, 10.0, view, 3, still, 0, false)
        assertTrue(particles.count() > 0)
        for (quad in 0 until particles.count()) {
            val at = quad * Renderer.QUAD_FLOATS + Renderer.QUAD_CORNERS
            val y = (0..3).map { particles.quads()[at + it * Renderer.CORNER_FLOATS + 1] }.average()
            assertTrue(y > -0.01, "$y")
        }
    }

    @Test
    fun `a resting bone is where the model has it`() {
        val bone = LunarEmote.bone("body")
        val pose = FloatArray(LunarEmote.poseFloats())
        for (i in pose.indices) pose[i] = if (i % 12 == 0 || i % 12 == 5 || i % 12 == 10) 1f else 0f
        val placed = LunarEmote.bone(pose, bone, Matrix4f())
        assertEquals(0.75f, placed.m31(), 0.01f)
        assertTrue(abs(placed.m30()) < 0.01f)
        assertEquals(-1f, placed.m00(), 0.01f)
        assertEquals(1f, placed.m11(), 0.01f)
    }

    private companion object {
        val EMOTES = listOf(
            "disgusted", "sneeze", "crying", "popcorn", "pure_salt", "make_it_rain", "avatar_air", "avatar_earth",
            "avatar_fire", "avatar_water", "bubbles", "cold", "fireworks", "rainbow", "sparkles", "spit",
            "around", "brewing", "candies", "candy_puke", "pandoras_box", "cup_of_joe", "ice_skating", "iceberg",
            "snowball_fight", "cobra_kick", "pwr", "blow_kiss", "charge_up", "high_five", "breathing", "karate_chop",
            "zen", "wand", "tip_hat", "lucky_day", "instruments_guitar", "instruments_keys", "instruments_sax", "instruments_trombone",
            "jakura",
        )
    }
}
