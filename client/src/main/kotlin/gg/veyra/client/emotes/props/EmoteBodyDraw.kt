package gg.veyra.client.emotes.props

import org.joml.Matrix4f
import org.joml.Vector3f
import gg.veyra.client.lunar.LunarEmote
import gg.veyra.client.render.Pose
import gg.veyra.client.render.VertexConsumer

/** The player as a Lunar emote bends it, drawn in place of the vanilla model. */
internal class EmoteBodyDraw(val emote: LunarEmote) {
    val pose = FloatArray(LunarEmote.poseFloats())

    fun emit(slim: Boolean, pose: Pose, buffer: VertexConsumer, lightCoords: Int, overlayCoords: Int, correction: Matrix4f?) {
        val body = LunarEmote.body(slim)
        if (points.size < body.vertices() * 3) {
            points = FloatArray(body.vertices() * 3)
            directions = FloatArray(body.vertices() * 3)
        }
        body.skin(this.pose, points, directions)
        matrix.set(pose.pose())
        if (correction != null) matrix.mul(correction)
        for (vertex in body.quads) {
            val i = vertex * 3
            matrix.transformPosition(points[i], points[i + 1], points[i + 2], position)
            normal.set(directions[i], directions[i + 1], directions[i + 2])
            correction?.transformDirection(normal)
            pose.transformNormal(normal.x, normal.y, normal.z, normal)
            buffer.addVertex(
                position.x, position.y, position.z, WHITE,
                body.uvs[vertex * 2], body.uvs[vertex * 2 + 1],
                overlayCoords, lightCoords, normal.x, normal.y, normal.z,
            )
        }
    }

    private companion object {
        const val WHITE = -1
        val matrix = Matrix4f()
        val position = Vector3f()
        val normal = Vector3f()
        var points = FloatArray(0)
        var directions = FloatArray(0)
    }
}
