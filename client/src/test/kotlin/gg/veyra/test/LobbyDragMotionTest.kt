package gg.veyra.test

import gg.veyra.client.lobby.LobbyDragMotion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class LobbyDragMotionTest {
    @Test
    fun `drag follows every frame and covers the same distance at different refresh rates`() {
        val positions = listOf(30, 60, 120, 240).map { fps ->
            val motion = LobbyDragMotion()
            repeat(fps / 10) {
                val before = motion.u
                motion.advance(2.0, 1.0, 1.0 / fps)
                assertTrue(motion.u > before && motion.u <= 2.0)
                assertEquals(motion.u * 0.5, motion.v, 1e-10)
            }
            motion.u
        }
        assertTrue(positions.first() > 1.9)
        for (u in positions) assertEquals(positions.first(), u, 1e-9)
    }

    @Test
    fun `uneven frames and a stall keep the swing bounded and let the avatar settle`() {
        val motion = LobbyDragMotion()
        motion.advance(10.0, 3.5, 0.0)
        assertEquals(0.0, motion.u)
        repeat(60) { frame ->
            val dt = if (frame == 30) 1.0 else if (frame % 2 == 0) 0.004 else 0.024
            motion.advance(if (frame < 30) 10.0 else -10.0, 3.5, dt)
            assertTrue(abs(motion.swing) <= Math.toRadians(70.0))
        }
        repeat(1200) { motion.advance(0.0, 0.45, 1.0 / 120) }
        assertEquals(0.0, motion.u, 1e-9)
        assertEquals(0.45, motion.v, 1e-9)
        assertTrue(abs(motion.swing) < Math.toRadians(2.0))
    }
}
