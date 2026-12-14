package gg.veyra.client.cosmetics

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** Frame order and timing of a vertical Minecraft texture sheet. */
class CapeTimeline internal constructor(val frameWidth: Int, val frameHeight: Int, val frames: Int, private val order: IntArray, private val ends: LongArray) {
    fun frameAt(millis: Long): Int {
        val at = Math.floorMod(millis, ends.last())
        val found = ends.binarySearch(at + 1)
        return order[if (found >= 0) found else -found - 1]
    }

    internal fun offsetAt(seconds: Double): Float = frameAt((seconds * 1000).toLong()).toFloat() / frames

    internal companion object {
        /** Legacy wearables declare their exact frame dimensions beside the texture. */
        fun forSheet(texture: File, width: Int, height: Int): CapeTimeline? {
            val file = File(texture.parentFile, texture.name + SUFFIX)
            if (!file.isFile) return null
            return runCatching { read(file, width, height) }.getOrNull()?.takeIf { it.frames > 1 }
        }

        private const val SUFFIX = ".mcmeta"
        private const val MAX_BYTES = 256L * 1024
        private const val MAX_STEPS = 4096
        private const val MILLIS_PER_TICK = 50L
        private const val MAX_TICKS = 20 * 60 * 60

        fun fileFor(texture: File, files: List<File>): File? =
            files.firstOrNull { it.parentFile == texture.parentFile && it.name.equals(texture.name + SUFFIX, ignoreCase = true) }

        fun read(file: File, width: Int, height: Int): CapeTimeline? {
            require(file.length() <= MAX_BYTES) { "it is too big" }
            return parse(file.readText(), width, height)
        }

        /** Null if it describes no animation. Throws if it doesn't fit a [width]x[height] sheet. */
        fun parse(json: String, width: Int, height: Int): CapeTimeline? {
            val animation = JsonParser.parseString(json).asJsonObject.get("animation") as? JsonObject ?: return null
            // a cape is twice as wide as it is tall
            val frameWidth = animation.get("width")?.asInt ?: width
            val frameHeight = animation.get("height")?.asInt ?: (frameWidth / 2)
            require(frameWidth == width) { "its frames must be as wide as the $width pixel sheet" }
            require(frameHeight > 0 && height % frameHeight == 0) { "$height pixels is not a whole number of $frameHeight pixel frames" }
            val frames = height / frameHeight
            val ticks = ticks(animation.get("frametime")?.asInt ?: 1)
            val listed = animation.get("frames")?.asJsonArray?.takeIf { it.size() > 0 }
            require(frames > 0 && (listed?.size() ?: frames) <= MAX_STEPS) { "invalid animation frame count" }
            val steps = listed?.map { step ->
                if (step is JsonObject) step.get("index").asInt to (step.get("time")?.asInt?.let(::ticks) ?: ticks) else step.asInt to ticks
            } ?: (0 until frames).map { it to ticks }
            require(steps.all { it.first in 0 until frames }) { "it lists a frame the sheet doesn't have" }
            var end = 0L
            val ends = LongArray(steps.size) {
                end += steps[it].second * MILLIS_PER_TICK
                end
            }
            return CapeTimeline(frameWidth, frameHeight, frames, IntArray(steps.size) { steps[it].first }, ends)
        }

        private fun ticks(value: Int): Int {
            require(value in 1..MAX_TICKS) { "a frame can't last $value ticks" }
            return value
        }
    }
}
