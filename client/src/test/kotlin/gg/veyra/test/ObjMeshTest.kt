package gg.veyra.test

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import gg.veyra.client.cosmetics.assets.CosmeticMesh
import gg.veyra.client.cosmetics.assets.MeshLayout
import gg.veyra.client.cosmetics.assets.ObjMesh
import gg.veyra.client.cosmetics.render.CosmeticScene
import gg.veyra.client.cosmetics.render.CosmeticSkin
import gg.veyra.client.network.http.responses.BodySlot

class ObjMeshTest {
    @Test
    fun `a quad keeps its corners and flips V`() {
        val mesh = ObjMesh.parse(QUAD)
        assertEquals(1, mesh.quads)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 0f), mesh.positions)
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f), mesh.uvs)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f), mesh.normals.copyOf(3), "a missing normal comes from the winding")
        assertEquals(listOf("plate"), mesh.objects)
    }

    @Test
    fun `triangles and bigger polygons become quads`() {
        assertEquals(1, ObjMesh.parse("$POINTS\nf 1 2 3").quads)
        val triangle = ObjMesh.parse("$POINTS\nf 1 2 3").positions
        assertArrayEquals(triangle.copyOfRange(6, 9), triangle.copyOfRange(9, 12), "a triangle repeats its last corner")
        assertEquals(3, ObjMesh.parse("$POINTS\nv 2 2 0\nf 1 2 3 4 5").quads)
    }

    @Test
    fun `negative indices count back from the newest entry`() {
        assertArrayEquals(ObjMesh.parse("$POINTS\nf 1 2 3 4").positions, ObjMesh.parse("$POINTS\nf -4 -3 -2 -1").positions)
    }

    @Test
    fun `broken files are rejected`() {
        for (bad in listOf("", POINTS, "$POINTS\nf 1 2 9", "$POINTS\nf 1 2", "$POINTS\nf 0 1 2", "v 1 nope 2", "v 1 NaN 2", "v 1 2")) {
            assertThrows(IllegalArgumentException::class.java, { ObjMesh.parse(bad) }, bad)
        }
        val tooMany = POINTS + "\nf 1 2 3 4".repeat(ObjMesh.MAX_QUADS + 1)
        assertThrows(IllegalArgumentException::class.java) { ObjMesh.parse(tooMany) }
    }

    @Test
    fun `objects go to the bone that names them`() {
        val layout = MeshLayout.parse("""{"bones":{"left":{"pivot":[1,2,3],"objects":["tip"]},"right":{"parent":"left"}}}""")
        val bones = layout.withGlow(listOf("tip", "other", "lamp_glow"))
        assertEquals("left", layout.boneOf(bones, "tip"))
        assertEquals("right", layout.boneOf(bones, "right"))
        assertEquals(MeshLayout.ROOT, layout.boneOf(bones, "other"))
        assertEquals("lamp_glow", layout.boneOf(bones, "lamp_glow"), "plusrenderer lights bones by name")
        assertEquals("left", layout.bones.getValue("right").parent)
        assertEquals(16f, MeshLayout.parse(null).scale)
        assertEquals("rightArm", MeshLayout.parse("""{"bones":{"mesh":{"parent":"rightArm"}}}""").bones.getValue(MeshLayout.ROOT).parent)

    }

    @Test
    fun `broken layouts are rejected`() {
        for (bad in listOf(
            "[]",
            """{"scale":0}""",
            """{"offset":[1,2]}""",
            """{"texture_size":[16]}""",
            """{"texture_size":[16,0]}""",
            """{"bones":{"a":{"parent":"missing"}}}""",
            """{"bones":{"a":{"parent":"b"},"b":{"parent":"a"}}}""",
        )) {
            assertThrows(IllegalArgumentException::class.java, { MeshLayout.parse(bad) }, bad)
        }
    }

    @Test
    fun `the model replaces the markers and turns to face plusrenderer's way`() {
        val mesh = CosmeticMesh(ObjMesh.parse(QUAD), MeshLayout.parse("""{"scale":2,"offset":[0,24,0],"bones":{"plate":{}}}"""))
        val markers = skin(intArrayOf(5), 0, 0, 1, 0)
        val skin = mesh.skin(markers)
        assertArrayEquals(floatArrayOf(0f, 24f, 0f, -2f, 24f, 0f, -2f, 26f, 0f, 0f, 26f, 0f), skin.positions, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, -1f), skin.normals.copyOf(3), 0f)
        assertArrayEquals(intArrayOf(5, 5, 5, 5), skin.bones)
        assertArrayEquals(intArrayOf(0, 0, 1, 0), skin.runs)
        assertNotSame(skin.positions, mesh.skin(markers).positions, "boots are fitted in place, so each slot needs its own copy")
    }

    @Test
    fun `only the model's own run is swapped`() {
        val mesh = CosmeticMesh(ObjMesh.parse("$QUAD\no other\nf 1 2 3 4\nf 1 2 3 4"), MeshLayout.parse(null))
        // an emote's skin: two player faces, the props' marker, then something after it
        val skin = mesh.skin(skin(intArrayOf(1, 2, 7, 8), 0, 0, 2, 1, 1, 2, 1, 0, 2, 3, 1, 0), 1)
        assertArrayEquals(intArrayOf(0, 0, 2, 1, 1, 2, 3, 0, 2, 5, 1, 0), skin.runs)
        assertEquals(listOf(1, 2, 7, 7, 7, 8), skin.bones.toList().chunked(4).map { it.distinct().single() })
        assertEquals(6 * 12, skin.positions.size)
        assertEquals(6 * 12, skin.normals.size)
        assertEquals(6 * 8, skin.uvs.size)
        assertEquals(6 * 4, skin.glow.size)
        assertEquals(-16f, skin.positions[2 * 12 + 3])
    }

    @Test
    fun `an animated texture keeps the model on its first frame`() {
        val mesh = CosmeticMesh(ObjMesh.parse(QUAD), MeshLayout.parse("""{"texture_size":[16,16]}"""))
        val markers = skin(intArrayOf(0), 0, 0, 1, 0)
        floatArrayOf(0f, 0f, 1f, 0f, 1f, 0.25f, 0f, 0.25f).copyInto(markers.uvs)
        assertArrayEquals(floatArrayOf(0f, 0.25f, 1f, 0.25f, 1f, 0f, 0f, 0f), mesh.skin(markers).uvs)
        val scene = CosmeticScene(mesh.geometry, BodySlot.Hat, null, 16, 64, 1f, mesh)
        assertTrue(scene.isAnimated)
        val plain = CosmeticMesh(ObjMesh.parse(QUAD), MeshLayout.parse(null))
        assertFalse(CosmeticScene(plain.geometry, BodySlot.Hat, null, 16, 64, 1f, plain).isAnimated, "a tall texture is only a sheet if the layout says so")
    }

    @Test
    fun `a pair of boots is marked on both sides`() {
        val boots = "v 0.1 0 0\nv 0.2 0 0\nv 0.2 1 0\nv -0.1 0 0\nv -0.2 0 0\nv -0.2 1 0\no boots\nf 1 2 3\nf 4 5 6"
        val mesh = CosmeticMesh(ObjMesh.parse(boots), MeshLayout.parse(null))
        val origins = Regex("\"origin\":\\[([-0-9.]+)").findAll(mesh.geometry).map { it.groupValues[1].toFloat() + 0.5f }.toList()
        assertEquals(2, origins.size)
        assertTrue(origins.any { it < 0f } && origins.any { it > 0f }, "$origins")
        assertFalse(CosmeticScene(mesh.geometry, BodySlot.Boots, null, 16, 16, 1f, mesh).isEmpty)
    }

    /** One marker face per bone, each [runs] naming its slot, first face, face count and culling. */
    private fun skin(bones: IntArray, vararg runs: Int): CosmeticSkin =
        CosmeticSkin(
            FloatArray(bones.size * 12), FloatArray(bones.size * 12), FloatArray(bones.size * 8), ByteArray(bones.size * 4),
            IntArray(bones.size * 4) { bones[it / 4] }, runs, 9,
        )

    @Test
    fun `plusrenderer takes a model's bones in every slot it can be worn in`() {
        val mesh = CosmeticMesh(ObjMesh.parse(QUAD), MeshLayout.parse("""{"bones":{"plate":{"pivot":[0,28,0]}}}"""))
        val scene = CosmeticScene(mesh.geometry, BodySlot.Hat, null, 16, 16, 1f, mesh)

        assertFalse(scene.isEmpty)
        assertFalse(scene.isAnimated)
        val back = scene.forSlot(BodySlot.Backpack)
        assertNotSame(scene, back)
        assertArrayEquals(mesh.restPositions, back.restPositions(0f))
        scene.animate("""{"format_version":"1.8.0","animations":{"a":{"loop":true,"bones":{"plate":{"rotation":[0,"query.modified_distance_moved",0]}}}}}""", 1f)
        assertTrue(scene.isAnimated)
    }

    private companion object {
        const val POINTS = "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0"
        const val QUAD = "# a plate\no plate\n$POINTS\nvt 0 0\nvt 1 0\nvt 1 1\nvt 0 1\nusemtl skin\nf 1/1 2/2 3/3 4/4"
    }
}
