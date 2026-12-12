package gg.veyra.client.cosmetics.assets

import kotlin.math.sqrt

/** A Wavefront OBJ as quads: 12 position, 12 normal and 8 UV floats each, in the file's own space with V pointing down. */
internal class ObjMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    /** The `o` or `g` name each quad was listed under. */
    val objects: List<String>,
) {
    val quads: Int get() = objects.size

    companion object {
        const val MAX_QUADS = 4096
        private const val MAX_VERTICES = MAX_QUADS * 4
        private const val CORNERS = 4

        /** Throws [IllegalArgumentException] if the file is malformed or over budget. */
        fun parse(text: String, detailed: Boolean = false): ObjMesh = Reader(if (detailed) 12_288 else MAX_QUADS).read(text)
    }

    private class Reader(private val faceLimit: Int) {
        private val points = Floats()
        private val directions = Floats()
        private val coordinates = Floats()
        private val positions = Floats()
        private val normals = Floats()
        private val uvs = Floats()
        private val objects = ArrayList<String>()
        private var name = ""

        fun read(text: String): ObjMesh {
            text.lineSequence().forEachIndexed { index, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                try {
                    statement(line.split(WHITESPACE))
                } catch (ex: IllegalArgumentException) {
                    throw IllegalArgumentException("line ${index + 1}: ${ex.message}", ex)
                }
            }
            require(objects.isNotEmpty()) { "it has no faces" }
            return ObjMesh(positions.array(), normals.array(), uvs.array(), objects)
        }

        private fun statement(words: List<String>) {
            when (words[0]) {
                "v" -> points.addAll(words, 3)
                "vn" -> directions.addAll(words, 3)
                "vt" -> coordinates.addAll(words, 2)
                "o", "g" -> name = words.drop(1).joinToString(" ")
                "f" -> face(words.drop(1).map(::corner))
            }
            require(points.size / 3 <= MAX_VERTICES) { "more than $MAX_VERTICES vertices" }
        }

        private fun face(corners: List<IntArray>) {
            require(corners.size >= 3) { "a face needs three corners" }
            if (corners.size == CORNERS) {
                quad(corners[0], corners[1], corners[2], corners[3])
                return
            }
            // a triangle is a quad whose last corner repeats
            for (i in 1 until corners.size - 1) quad(corners[0], corners[i], corners[i + 1], corners[i + 1])
        }

        private fun quad(vararg corners: IntArray) {
            require(objects.size < faceLimit) { "more than $faceLimit faces" }
            val flat = faceNormal(corners[0][0], corners[1][0], corners[2][0])
            for ((point, uv, normal) in corners) {
                for (axis in 0 until 3) {
                    positions.add(points[point * 3 + axis])
                    normals.add(if (normal >= 0) directions[normal * 3 + axis] else flat[axis])
                }
                uvs.add(if (uv >= 0) coordinates[uv * 2] else 0f)
                uvs.add(if (uv >= 0) 1f - coordinates[uv * 2 + 1] else 0f)
            }
            objects += name
        }

        private fun corner(word: String): IntArray {
            val parts = word.split('/')
            require(parts.size <= 3) { "bad corner $word" }
            return intArrayOf(
                index(parts[0], points.size / 3),
                parts.getOrNull(1)?.takeIf(String::isNotEmpty)?.let { index(it, coordinates.size / 2) } ?: -1,
                parts.getOrNull(2)?.takeIf(String::isNotEmpty)?.let { index(it, directions.size / 3) } ?: -1,
            )
        }

        // indices count from one, or back from the latest entry when negative
        private fun index(word: String, count: Int): Int {
            val value = requireNotNull(word.toIntOrNull()) { "bad index $word" }
            val index = if (value < 0) count + value else value - 1
            require(index in 0 until count) { "index $word is out of range" }
            return index
        }

        private fun faceNormal(a: Int, b: Int, c: Int): FloatArray {
            val ux = points[b * 3] - points[a * 3]
            val uy = points[b * 3 + 1] - points[a * 3 + 1]
            val uz = points[b * 3 + 2] - points[a * 3 + 2]
            val vx = points[c * 3] - points[a * 3]
            val vy = points[c * 3 + 1] - points[a * 3 + 1]
            val vz = points[c * 3 + 2] - points[a * 3 + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            val length = sqrt(x * x + y * y + z * z)
            return if (length > 0f) floatArrayOf(x / length, y / length, z / length) else floatArrayOf(0f, 1f, 0f)
        }
    }

    private class Floats {
        private var values = FloatArray(256)
        var size = 0
            private set

        operator fun get(index: Int): Float = values[index]

        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(size * 2)
            values[size++] = value
        }

        fun addAll(words: List<String>, count: Int) {
            for (i in 1..count) {
                val value = words.getOrNull(i)?.toFloatOrNull()
                require(value != null && value.isFinite()) { "bad number in ${words[0]}" }
                add(value)
            }
        }

        fun array(): FloatArray = values.copyOf(size)
    }
}

private val WHITESPACE = Regex("\\s+")
