package gg.veyra.client.lobby

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Camera-plane displacement in blocks. The pivot follows the pointer independently of game ticks. */
internal class LobbyDragMotion {
    var u = 0.0
        private set
    var v = 0.0
        private set
    var swing = 0.0
        private set

    private var bobU = 0.0
    private var bobV = -ROD
    private var velocityU = 0.0
    private var velocityV = 0.0

    fun advance(targetU: Double, targetV: Double, elapsed: Double) {
        if (elapsed <= 0.0) return
        val seconds = elapsed.coerceAtMost(0.1)
        val steps = ceil(seconds * 120.0).toInt()
        val dt = seconds / steps
        val follow = 1.0 - exp(-FOLLOW_RATE * dt)
        val keep = exp(-DAMPING * dt)
        repeat(steps) {
            u += (targetU - u) * follow
            v += (targetV - v) * follow

            // Store velocity in blocks/second so alternating long and short frames don't inject energy.
            val nextU = bobU + velocityU * keep * dt
            val nextV = bobV + (velocityV * keep - GRAVITY * dt) * dt
            swing = atan2(nextU - u, v - nextV).coerceIn(-LIMIT, LIMIT)
            val constrainedU = u + sin(swing) * ROD
            val constrainedV = v - cos(swing) * ROD
            velocityU = (constrainedU - bobU) / dt
            velocityV = (constrainedV - bobV) / dt
            bobU = constrainedU
            bobV = constrainedV
        }
    }

    private companion object {
        const val FOLLOW_RATE = 36.0
        const val ROD = 0.85
        const val GRAVITY = 30.0
        const val DAMPING = 0.8
        val LIMIT = Math.toRadians(70.0)
    }
}
