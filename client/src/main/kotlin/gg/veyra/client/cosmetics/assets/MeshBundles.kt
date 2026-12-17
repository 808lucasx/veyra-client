package gg.veyra.client.cosmetics.assets

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import gg.veyra.client.cosmetics.render.CosmeticSkin
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * An OBJ model drawn through plusrenderer, which only reads Bedrock cubes. [geometry] holds the model's bones with
 * one-face marker cubes in them, so plusrenderer attaches and animates them, and [skin] then puts the model's faces
 * on those bones in place of the markers.
 *
 * `plus-backend/obj-mesh` does the same for the launcher and for covers, so change both together.
 */
internal class CosmeticMesh(private val obj: ObjMesh, private val layout: MeshLayout) {
    private class Marker(val bone: String, val left: Boolean) {
        var sum = 0f
        var quads = 0
    }

    private val bones = layout.withGlow(obj.objects)

    // a bone's halves are marked apart, since plusrenderer picks the leg or arm by the side a cube is on
    private val markers = ArrayList<Marker>()
    private val quadMarkers = IntArray(obj.quads) { quad ->
        val bone = layout.boneOf(bones, obj.objects[quad])
        val x = (0 until CORNERS).sumOf { modelX(obj.positions[(quad * CORNERS + it) * 3]).toDouble() }.toFloat() / CORNERS
        val left = x >= 0f
        var index = markers.indexOfFirst { it.bone == bone && it.left == left }
        if (index < 0) {
            index = markers.size
            markers += Marker(bone, left)
        }
        markers[index].sum += x
        markers[index].quads++
        index
    }

    /** The size one frame of the texture is declared as, which is also what makes a taller PNG an animated sheet. */
    val textureWidth: Int = layout.textureSize?.get(0) ?: UNDECLARED
    val textureHeight: Int = layout.textureSize?.get(1) ?: UNDECLARED

    val geometry: String = carrier()

    /** The model off the player, in a render layer's space. */
    val restPositions: FloatArray by lazy {
        modelPositions().also {
            for (i in it.indices step 3) {
                it[i] = it[i] / PIXELS
                it[i + 1] = LAYER_TOP - it[i + 1] / PIXELS
                it[i + 2] = -it[i + 2] / PIXELS
            }
        }
    }

    /** The model in blocks in the space of the head or body it hangs from. Its file has Y measured down from the layer's top. */
    fun partPositions(): FloatArray = FloatArray(obj.positions.size) {
        val value = (obj.positions[it] * layout.scale + layout.offset[it % 3]) / PIXELS
        if (it % 3 == 1) LAYER_TOP - value else value
    }

    fun partNormals(): FloatArray = FloatArray(obj.normals.size) { if (it % 3 == 1) -obj.normals[it] else obj.normals[it] }

    /** The UVs on a texture that stacks [frames] frames. */
    fun partUvs(frames: Int): FloatArray = FloatArray(obj.uvs.size) { if (it % 2 == 1) obj.uvs[it] / frames else obj.uvs[it] }

    /** [from] with the markers in [slot] swapped for the model, and everything else as it was. */
    fun skin(from: CosmeticSkin, slot: Int = 0): CosmeticSkin {
        val run = (0 until from.runs.size / RUN_INTS).firstOrNull { from.runs[it * RUN_INTS + RUN_SLOT] == slot } ?: return from
        val start = from.runs[run * RUN_INTS + RUN_START]
        val end = start + from.runs[run * RUN_INTS + RUN_QUADS]
        val bones = IntArray(markers.size) { -1 }
        val glow = ByteArray(markers.size)
        for (vertex in start * CORNERS until end * CORNERS step CORNERS) {
            val marker = from.positions[vertex * 3 + 1].roundToInt()
            bones[marker] = from.bones[vertex]
            glow[marker] = from.glow[vertex]
        }
        check(bones.none { it < 0 }) { "plusrenderer dropped a bone of the model" }
        val runs = from.runs.copyOf()
        runs[run * RUN_INTS + RUN_QUADS] = obj.quads
        for (other in 0 until runs.size step RUN_INTS) {
            if (runs[other + RUN_START] >= end && other != run * RUN_INTS) runs[other + RUN_START] += obj.quads - (end - start)
        }
        val marker = { vertex: Int -> quadMarkers[vertex / CORNERS] }
        return CosmeticSkin(
            splice(from.positions, modelPositions(), start, end),
            splice(from.normals, obj.normals.copyOf().also(::faceForward), start, end),
            splice(from.uvs, sheetUvs(from.uvs, start * CORNERS * 2), start, end),
            from.glow.copyOf(start * CORNERS) + ByteArray(obj.quads * CORNERS) { glow[marker(it)] } +
                from.glow.copyOfRange(end * CORNERS, from.glow.size),
            from.bones.copyOf(start * CORNERS) + IntArray(obj.quads * CORNERS) { bones[marker(it)] } +
                from.bones.copyOfRange(end * CORNERS, from.bones.size),
            runs,
            from.boneCount,
        )
    }

    /** The bones of [skin], which [skin] returned, by the names the layout gives them. */
    fun boneNames(skin: CosmeticSkin, slot: Int = 0): Array<String?> {
        val names = arrayOfNulls<String>(skin.boneCount)
        val run = (0 until skin.runs.size / RUN_INTS).firstOrNull { skin.runs[it * RUN_INTS + RUN_SLOT] == slot } ?: return names
        val start = skin.runs[run * RUN_INTS + RUN_START]
        for (quad in quadMarkers.indices) names[skin.bones[(start + quad) * CORNERS]] = markers[quadMarkers[quad]].bone
        return names
    }

    private fun splice(whole: FloatArray, middle: FloatArray, start: Int, end: Int): FloatArray {
        val quadFloats = middle.size / obj.quads
        return whole.copyOf(start * quadFloats) + middle + whole.copyOfRange(end * quadFloats, whole.size)
    }

    // a marker covers one declared frame, so it shows what share of the texture plusrenderer gives a frame
    private fun sheetUvs(uvs: FloatArray, at: Int): FloatArray {
        if (layout.textureSize == null) return obj.uvs
        val opposite = at + 2 * 2
        val width = abs(uvs[opposite] - uvs[at])
        val height = abs(uvs[opposite + 1] - uvs[at + 1])
        return FloatArray(obj.uvs.size) { obj.uvs[it] * if (it % 2 == 0) width else height }
    }

    // plusrenderer's model space looks the other way: half a turn around Y from a Blockbench export
    private fun modelX(x: Float): Float = -(x * layout.scale + layout.offset[0])

    private fun modelPositions(): FloatArray {
        val out = obj.positions.copyOf()
        for (i in out.indices) out[i] = out[i] * layout.scale + layout.offset[i % 3]
        faceForward(out)
        return out
    }

    private fun faceForward(values: FloatArray) {
        for (i in values.indices) if (i % 3 != 1) values[i] = -values[i]
    }

    private fun carrier(): String {
        val list = JsonArray()
        for ((name, bone) in bones) {
            val cubes = JsonArray()
            markers.forEachIndexed { index, marker -> if (marker.bone == name) cubes.add(cube(index, marker)) }
            list.add(
                JsonObject().apply {
                    addProperty("name", name)
                    bone.parent?.let { addProperty("parent", it) }
                    add("pivot", array(-bone.pivot[0], bone.pivot[1], bone.pivot[2]))
                    add("cubes", cubes)
                },
            )
        }
        val description = JsonObject().apply {
            addProperty("identifier", "geometry.veyra.mesh")
            addProperty("texture_width", textureWidth)
            addProperty("texture_height", textureHeight)
        }
        val geometry = JsonObject().apply {
            add("description", description)
            add("bones", list)
        }
        return JsonObject().apply {
            addProperty("format_version", "1.12.0")
            add("minecraft:geometry", JsonArray().apply { add(geometry) })
        }.toString()
    }

    // its height says which marker it is
    private fun cube(index: Int, marker: Marker): JsonObject = JsonObject().apply {
        add("origin", array(marker.sum / marker.quads - 0.5f, index.toFloat(), 0f))
        add("size", array(1f, 0f, 1f))
        val face = JsonObject().apply {
            add("uv", array(0f, 0f))
            add("uv_size", array(textureWidth.toFloat(), textureHeight.toFloat()))
        }
        add("uv", JsonObject().apply { add("up", face) })
    }

    private fun array(vararg values: Float): JsonArray = JsonArray().apply { values.forEach { add(it) } }

    private companion object {
        // larger than any texture, so a PNG is never taken for a sheet unless the layout declares one
        const val UNDECLARED = 8192
        const val PIXELS = 16f
        const val LAYER_TOP = 1.5f
        const val CORNERS = 4
        const val RUN_INTS = 4
        const val RUN_SLOT = 0
        const val RUN_START = 1
        const val RUN_QUADS = 2
    }
}

/** The optional `mesh.json` next to an OBJ: where the model sits and which of its objects move on their own bones. */
internal class MeshLayout(
    val scale: Float,
    val offset: FloatArray,
    val bones: Map<String, Bone>,
    /** Width and height of one frame of the texture, if the layout says. */
    val textureSize: IntArray?,
) {
    class Bone(val pivot: FloatArray, val parent: String?, val objects: Set<String>)

    fun boneOf(bones: Map<String, Bone>, name: String): String =
        bones.entries.firstOrNull { name == it.key || name in it.value.objects }?.key ?: ROOT

    /** The bones, and one for each loose object named for glowing, which plusrenderer lights by bone name. */
    fun withGlow(objects: List<String>): Map<String, Bone> {
        val loose = objects.distinct().filter { GLOW in it.lowercase() && boneOf(bones, it) == ROOT && it != ROOT }
        require(bones.size + loose.size <= MAX_BONES) { "more than $MAX_BONES bones" }
        return bones + loose.associateWith { Bone(ORIGIN, ROOT, emptySet()) }
    }

    companion object {
        const val ROOT = "mesh"
        private const val GLOW = "glow"
        private const val BLOCK_PIXELS = 16f
        private const val MAX_BONES = 64
        private const val MAX_TEXTURE = 4096
        private val ORIGIN = floatArrayOf(0f, 0f, 0f)

        // a bone under one of these follows the player's, as an emote's props do
        private val PLAYER_BONES = setOf("root", "head", "hat", "body", "rightArm", "leftArm", "rightLeg", "leftLeg")

        fun parse
(json: String?): MeshLayout {
            val root = json?.let { JsonParser.parseString(it) }
                ?.let { requireNotNull(it as? JsonObject) { "mesh.json is not an object" } } ?: JsonObject()
            val bones = LinkedHashMap<String, Bone>()
            bones[ROOT] = Bone(ORIGIN, null, emptySet())
            val listed = root.get("bones")?.let { requireNotNull(it as? JsonObject) { "bones is not an object" } }
            for ((name, value) in listed?.entrySet().orEmpty()) {
                val bone = requireNotNull(value as? JsonObject) { "bone $name is not an object" }
                bones[name] = Bone(
                    vector(bone, "pivot"),
                    bone.get("parent")?.asString ?: ROOT.takeIf { name != ROOT },
                    bone.get("objects")?.asJsonArray?.mapTo(HashSet()) { it.asString }.orEmpty(),
                )
            }
            require(bones.size <= MAX_BONES) { "more than $MAX_BONES bones" }
            for ((name, bone) in bones) {
                require(generateSequence(bone) { it.parent?.let(bones::get) }.take(MAX_BONES + 1).count() <= MAX_BONES) { "bone $name is its own parent" }
                require(bone.parent == null || bone.parent in bones || bone.parent in PLAYER_BONES) { "bone $name has no parent called ${bone.parent}" }
            }
            val scale = root.get("scale")?.asFloat ?: BLOCK_PIXELS
            require(scale.isFinite() && scale > 0f) { "scale must be above zero" }
            return MeshLayout(scale, vector(root, "offset"), bones, textureSize(root))
        }

        private fun vector(from: JsonObject, key: String): FloatArray {
            val values = from.get(key)?.asJsonArray?.map { it.asFloat } ?: return ORIGIN
            require(values.size == 3 && values.all(Float::isFinite)) { "$key needs three numbers" }
            return values.toFloatArray()
        }

        private fun textureSize(root: JsonObject): IntArray? {
            val values = root.get("texture_size")?.asJsonArray?.map { it.asInt } ?: return null
            require(values.size == 2 && values.all { it in 1..MAX_TEXTURE }) { "texture_size needs a width and a height" }
            return values.toIntArray()
        }
    }
}

/** A bundle's OBJ [mesh], and the geometry file plusrenderer reads in place of the model and its layout. */
internal class MeshBundle(val mesh: CosmeticMesh, private val model: String) {
    private val geometryName = model.dropLast(MeshBundles.MODEL.length) + ".geo.json"

    fun replaces(name: String): Boolean = name == model || name == MeshBundles.LAYOUT

    fun writeTo(zip: ZipOutputStream) {
        zip.putNextEntry(ZipEntry(geometryName))
        zip.write(mesh.geometry.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}

internal object MeshBundles {
    const val LAYOUT = "mesh.json"
    const val MODEL = ".obj"
    private const val MAX_MODEL_BYTES = 4 * 1024 * 1024

    /**
     * The OBJ the bundle in [root] is drawn from, or null if it has none or has Bedrock geometry as well.
     * Throws [IllegalArgumentException] or a JSON error if the model or its layout is malformed.
     */
    fun find(root: Path, detailed: Boolean = false): MeshBundle? {
        val files = DiskAssetReader.walk(root) { path -> path.split('/').none { it.startsWith("._") } }
        if (files.any { it.relativePath.endsWith(".geo.json") && !it.relativePath.endsWith("player.geo.json") }) return null
        val model = files.firstOrNull { it.relativePath.lowercase().endsWith(MODEL) } ?: return null
        val text = model.open().use { it.readAtMost(MAX_MODEL_BYTES) }.toString(Charsets.UTF_8)
        val layout = root.resolve(LAYOUT).takeIf { Files.isRegularFile(it) }?.let { Files.readString(it) }
        return MeshBundle(CosmeticMesh(ObjMesh.parse(text, detailed), MeshLayout.parse(layout)), model.relativePath)
    }
}
