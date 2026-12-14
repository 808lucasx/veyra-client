package gg.veyra.test

import com.google.gson.JsonParser
import gg.veyra.client.lunar.LunarPose
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.polyfrost.plusrenderer.Renderer

class LunarPoseTest {
    @Test
    fun `aura keeps root heading and crouch while filtering attack twist and arm pivots`() {
        val parts = FloatArray(60) { it.toFloat() }
        val original = parts.copyOf()
        val body = 36
        parts[body + 6] = 0.45f
        parts[body + 7] = -0.2f
        LunarPose.stabilizeAura(parts, body, 24, 48)
        assertEquals(0f, parts[body + 7])
        assertEquals(0.45f, parts[body + 6])
        assertTrue(original.copyOfRange(0, 24).contentEquals(parts.copyOfRange(0, 24)))
        for (arm in listOf(24, 48)) {
            for (axis in 0..2) {
                assertEquals(original[arm + axis], parts[arm + 3 + axis])
                assertEquals(0f, parts[arm + 6 + axis])
                assertEquals(original[arm + 9 + axis], parts[arm + 9 + axis])
            }
        }
    }

    @Test
    fun `aura loops retain phase across preview slot churn and long gaps`() {
        val pose = LunarPose(JsonParser.parseString("""
            {"controllers":[[{"anim":"gui","plays_when":"q.is_in_gui"},{"anim":"main"}]],
             "animations":{
               "gui":{"loop":true,"animation_length":2,"bones":{"root":{"position":["q.anim_time",1,0]}}},
               "main":{"loop":true,"animation_length":2,"bones":{"root":{"position":["q.anim_time",0,0]}}}
             }}
        """).asJsonObject)
        val input = FloatArray(3)
        fun check(id: Long, time: Double, preview: Boolean) {
            pose.write(id, time, preview, emptyArray(), intArrayOf(), intArrayOf(0, 1, 2), input, 0, true)
            assertEquals((time % 2).toFloat(), input[0], 0.0001f)
            assertEquals(if (preview) 1f else 0f, input[1])
        }
        check(1, 0.125, false)
        check(1, 0.125, true)
        check(2, 0.25, true)
        check(1, 65.75, false)
        check(1, 0.0, false)
    }

    @Test
    fun `shoulder pet follows torso lean and ignores arm rotation and pivot movement`() {
        val geometry = """{"format_version":"1.12.0","minecraft:geometry":[{
            "description":{"identifier":"geometry.pet","texture_width":16,"texture_height":16},
            "bones":[{"name":"bipedBody","parent":"body","pivot":[0,24,0]},
                {"name":"bipedRightArm","parent":"rightArm","pivot":[5,22,0]},
                {"name":"pet","parent":"bipedBody","pivot":[5,24,0],
                 "cubes":[{"origin":[4,24,0],"size":[2,2,2],"uv":[0,0]}]}]}]}"""
        Renderer().use { renderer ->
            LunarPose.loadShoulder(renderer, 0, geometry, 16, 16)
            fun pose(swing: Float, lean: Float): FloatArray {
                renderer.clearGameParts()
                renderer.setGamePart("body", 0f, 0f, 0f, 0f, 0f, 0f, lean, 0f, 0f, 1f, 1f, 1f)
                for (side in listOf(-1f, 1f)) {
                    val arm = if (side < 0) "rightArm" else "leftArm"
                    renderer.setGamePart(arm, side * 5, 2f, 0f, side * (5 + swing), 2 + swing, swing,
                        side * swing, swing, swing, 1f, 1f, 1f)
                }
                renderer.pose(0.1f)
                renderer.buildMesh(Renderer.JAVA_MODEL_SPACE)
                return renderer.meshPositions().copyOf()
            }
            val idle = pose(0f, 0f)
            assertTrue(idle.isNotEmpty())
            assertTrue(idle.contentEquals(pose(1f, 0f)))
            val leaning = pose(0f, 0.4f)
            assertTrue(!idle.contentEquals(leaning))
            assertTrue(leaning.contentEquals(pose(1f, 0.4f)))
        }
    }

    @Test
    fun `controllers keep independent clocks for each wearer and layer`() {
        val pose = LunarPose(JsonParser.parseString("""
            {
              "controllers":[
                [{"anim":"move","plays_when":"q.is_moving"},{"anim":"idle"}],
                [{"anim":"eyes","plays_when":"q.is_in_gui"}]
              ],
              "animations":{
                "idle":{"loop":true,"bones":{"root":{"rotation":[-1,0,0]}}},
                "move":{"loop":true,"animation_length":2,"bones":{"root":{"rotation":["q.anim_time",0,0]}}},
                "eyes":{"loop":true,"bones":{"root":{"position":[0,"q.anim_time",0]}}}
              }
            }
        """).asJsonObject)
        val input = FloatArray(7)
        fun sample(id: Long, time: Double, speed: Float) {
            input[0] = speed
            pose.write(id, time, true, arrayOf("ground_speed"), intArrayOf(0), IntArray(6) { it + 1 }, input, 0)
        }
        sample(1, 10.0, 0f)
        assertEquals(-1f, input[1])
        sample(1, 11.0, 4f)
        assertEquals(0f, input[1])
        assertEquals(1f, input[5])
        sample(2, 11.25, 4f)
        assertEquals(0f, input[1])
        sample(1, 13.5, 4f)
        assertEquals(0.5f, input[1])
        assertEquals(3.5f, input[5])
        sample(1, 14.0, 0f)
        assertEquals(-1f, input[1])
    }

    @Test
    fun `the real bat flaps and reacts to a jump with its original script`() {
        val bat = LunarPose.find("7d5b7d60a96ce7af13b94efe4afb9dcbecbf7dd61f0bbc2343542f7183061b40")
        assertNotNull(bat)
        assertNull(LunarPose.find("unknown"))
        Renderer().use { renderer ->
            val names = arrayOf("ground_speed", "vertical_speed", "local_z_velocity_smoothed")
            val sources = IntArray(names.size) { renderer.queryId(names[it]) }
            val ids = bat.bind(renderer)
            val row = FloatArray(ids.max() + 1)
            fun sample(player: Long, t: Double, up: Float): FloatArray {
                row[sources[1]] = up
                bat.write(player, t, false, names, sources, ids, row, 0)
                return FloatArray(ids.size) { row[ids[it]] }
            }
            val start = sample(1, 0.0, 0f)
            sample(2, 0.0, 0f)
            val flap = sample(1, 0.11, 0f)
            sample(2, 0.11, 0f)
            val standing = sample(1, 0.16, 0f)
            val jump = sample(2, 0.16, 6f)
            assertTrue(start.indices.any { kotlin.math.abs(start[it] - flap[it]) > 5f })
            assertTrue(jump.all { it.isFinite() })
            // The Bat subtracts lunar.sigmoid(smoothed Y velocity, 6, 1.2) from its root height.
            val smoothed = 6.0 * 0.25
            val offset = 12.0 / (1.0 + Math.pow(1.2, -smoothed)) - 6.0
            assertEquals(offset.toFloat(), standing[4] - jump[4], 0.0001f)
        }
    }
}
