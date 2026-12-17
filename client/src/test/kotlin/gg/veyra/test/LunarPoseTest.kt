package gg.veyra.test

import com.google.gson.JsonParser
import gg.veyra.client.lunar.LunarPose
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.PI

class LunarPoseTest {
    private val parts = 8

    /** A program with its wearer's input row: the parts at rest, then the queries, then the pose. */
    private inner class Rig(program: String, vararg val queries: String, geometry: String = ROOT, mesh: FloatArray? = null) {
        val pose = LunarPose(JsonParser.parseString(program).asJsonObject)
        val shape = if (mesh != null) pose.shape(mesh, FloatArray(mesh.size), FloatArray(mesh.size / 3 * 2), arrayOf(*queries)) else pose.shape(geometry, 1, 16, 16, arrayOf(*queries))
        val queriesAt = parts * 12
        val poseAt = queriesAt + queries.size
        val row = FloatArray(poseAt + pose.poseFloats()).also { row ->
            for (part in 0 until parts) row.fill(1f, part * 12 + 9, part * 12 + 12)
        }

        fun sample(id: Long, time: Double, preview: Boolean = false, continuous: Boolean = false): Rig = apply {
            pose.sample(id, time, preview, row, queriesAt, poseAt, continuous)
        }

        /** Degrees as a definition writes them. */
        fun turn(axis: Int) = row[poseAt + 1 + axis] * (180 / PI).toFloat() * if (axis == 2) 1 else -1
        fun rise() = row[poseAt + 5]

        fun matrices(armor: Int = 0, scale: Float = 1f): FloatArray =
            FloatArray(shape.boneCount() * 12).also { pose.matrices(row, 0, parts, poseAt, armor, scale, it, 0) }
    }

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
        val rig = Rig(
            """{"controllers":[[{"anim":"gui","plays_when":"q.is_in_gui"},{"anim":"main"}]],
                "animations":{
                  "gui":{"loop":true,"animation_length":2,"bones":{"root":{"position":[0,1,0],"rotation":[0,0,"q.anim_time"]}}},
                  "main":{"loop":true,"animation_length":2,"bones":{"root":{"rotation":[0,0,"q.anim_time"]}}}}}""",
        )
        fun check(id: Long, time: Double, preview: Boolean) {
            rig.sample(id, time, preview, continuous = true)
            assertEquals((time % 2).toFloat(), rig.turn(2), 0.001f)
            // a preview shows the cosmetic as it is in the world
            assertEquals(0f, rig.rise())
        }
        check(1, 0.125, false)
        check(1, 0.125, true)
        check(2, 0.25, true)
        check(1, 65.75, false)
        check(1, 0.0, false)
    }

    @Test
    fun `controllers keep independent clocks for each wearer`() {
        val rig = Rig(
            """{"controllers":[[{"anim":"move","plays_when":"q.is_moving"},{"anim":"idle"}]],
                "animations":{
                  "idle":{"loop":true,"bones":{"root":{"rotation":[0,0,-1]}}},
                  "move":{"loop":true,"animation_length":2,"bones":{"root":{"rotation":[0,0,"q.anim_time"]}}}}}""",
            "ground_speed", "is_moving", "local_x_velocity_smoothed", "local_z_velocity_smoothed",
        )
        fun turn(id: Long, time: Double, moving: Boolean): Float {
            for (query in 0 until 4) rig.row[rig.queriesAt + query] = if (moving) 4f else 0f
            return rig.sample(id, time).turn(2)
        }
        assertEquals(-1f, turn(1, 10.0, false), 0.001f)
        assertEquals(0f, turn(1, 11.0, true), 0.001f)
        assertEquals(0f, turn(2, 11.25, true), 0.001f)
        assertEquals(0.5f, turn(1, 13.5, true), 0.001f)
        assertEquals(-1f, turn(1, 14.0, false), 0.001f)
    }

    @Test
    fun `a transition blends from the last pose over its ticks`() {
        val rig = Rig(
            """{"controllers":[[{"anim":"up","plays_when":"q.is_sneaking","ticks":10},{"anim":"down","ticks":10}]],
                "animations":{"up":{"loop":true,"bones":{"root":{"position":[0,8,0]}}},"down":{"loop":true,"bones":{"root":{"position":[0,0,0]}}}}}""",
            "is_sneaking",
        )
        rig.sample(1, 0.0)
        rig.sample(1, 1.0)
        assertEquals(0f, rig.rise(), 0.001f)
        rig.row[rig.queriesAt] = 1f
        rig.sample(1, 1.01)
        rig.sample(1, 1.25)
        assertTrue(rig.rise() > 0.5f && rig.rise() < 7.5f, "half way it is ${rig.rise()}")
        rig.sample(1, 2.0)
        assertEquals(8f, rig.rise(), 0.001f)
    }

    @Test
    fun `a model in part space follows its part without being mirrored`() {
        val rig = Rig("""{"attached":"HEAD","mesh":true,"controllers":[]}""", mesh = floatArrayOf(1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 0f, 0f, 0f, 0f))
        rig.sample(1, 0.0)
        val out = rig.matrices()
        assertEquals(1f, out[0], 1e-5f)
        assertEquals(1f, out[5], 1e-5f)
        assertEquals(1f, out[10], 1e-5f)
    }

    @Test
    fun `classic wings flap once every two seconds and mirror each other`() {
        val wings = LunarPose.find(BLACK_WINGS)
        assertNotNull(wings)
        val queries = arrayOf("life_time")
        val shape = wings.shape("{}", 1, 256, 256, queries)
        val poseAt = parts * 12 + 1
        val row = FloatArray(poseAt + wings.poseFloats())
        for (part in 0 until parts) row.fill(1f, part * 12 + 9, part * 12 + 12)
        fun at(time: Float): FloatArray {
            row[parts * 12] = time
            wings.sample(1, time.toDouble(), false, row, parts * 12, poseAt, false)
            val bones = FloatArray(shape.boneCount() * 12)
            wings.matrices(row, 0, parts, poseAt, 0, 1f, bones, 0)
            return FloatArray(shape.positions.size) {
                val vertex = it - it % 3
                val m = shape.vertexBones[it / 3] * 12 + it % 3 * 4
                bones[m] * shape.positions[vertex] + bones[m + 1] * shape.positions[vertex + 1] + bones[m + 2] * shape.positions[vertex + 2] + bones[m + 3]
            }
        }
        val start = at(0f)
        assertFalse(start.contentEquals(at(0.5f)))
        assertArrayEquals(start, at(2f), 0.001f)
        val x = start.filterIndexed { i, _ -> i % 3 == 0 }
        assertEquals(x.max(), -x.min(), 1e-4f)
        assertTrue(start.filterIndexed { i, _ -> i % 3 == 2 }.max() > 0.5f, "the membranes reach behind the player")
    }

    @Test
    fun `every program is known by its bundle`() {
        assertNotNull(LunarPose.find("7d5b7d60a96ce7af13b94efe4afb9dcbecbf7dd61f0bbc2343542f7183061b40"))
        assertNull(LunarPose.find("unknown"))
    }

    private companion object {
        const val BLACK_WINGS = "c97ddeb83a1408af28950e416a46570a1c2920480e8a848e31f807f7304d7478"
        const val ROOT = """{"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":16,"texture_height":16},
            "bones":[{"name":"root","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]}]}]}"""
    }
}
