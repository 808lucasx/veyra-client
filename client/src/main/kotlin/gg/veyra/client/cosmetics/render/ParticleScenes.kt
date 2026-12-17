package gg.veyra.client.cosmetics.render

import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.joml.Matrix4f
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.WorldEvent
import org.polyfrost.plusrenderer.Renderer
import gg.veyra.client.cosmetics.assets.ParticleTextures
import gg.veyra.client.emotes.props.EmoteBodyDraw
import gg.veyra.client.lunar.LunarEmote
import gg.veyra.client.lunar.LunarParticles
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.pets.PetCollision
import gg.veyra.client.render.PolyPlayerModel as PlayerModel
import kotlin.math.abs

//? if > 1.8.9 {
import net.minecraft.client.model.geom.ModelPart
//?} else {
/*import net.minecraft.client.render.model.ModelPart
import gg.veyra.client.cosmetics.access.ModelPartScaleAccess
import gg.veyra.compat.OverflowAnimationsCompat
*///?}

/** Plays the particles of Lunar's emotes and cosmetics. */
internal object ParticleScenes {
    private const val TICKS_PER_SECOND = 20.0
    private const val PIXELS_PER_BLOCK = 16f
    /** How many ticks a round of a cosmetic's particles takes. */
    private const val COSMETIC_CYCLE = 60
    private const val EMOTE = -1
    private const val REBASE_BLOCKS = 4096.0
    /** How many ticks of a cosmetic's particles are over when a menu first shows it, as around a player who has worn it for a while. */
    private const val PREVIEW_LEAD = 160
    /** Of grass without a biome, as Lunar draws it. */
    private const val GRASS = 0x7CBD6B

    /** Where the body of a player is for particles, in the blocks of the player model from its neck. */
    private val BODY_ANCHOR = Matrix4f().translation(0f, 0.375f, 0f).scale(-1f, -1f, 1f)
    private val FROM_LAYER = Matrix4f().translation(0f, 1.5f, 0f).scale(1f / PIXELS_PER_BLOCK, -1f / PIXELS_PER_BLOCK, -1f / PIXELS_PER_BLOCK).invert()

    abstract class Source : EffectSource {
        protected val particles = LunarParticles()
        private var present = BooleanArray(ParticleTextures.ids.size)
        private var built = -1

        override val effectTextures: List<Identifier> get() = ParticleTextures.ids
        override val quads: FloatArray get() = particles.quads()
        override val quadCount: Int get() = particles.count()

        override fun computeFor(frame: Int): Boolean = frame == built

        override fun uses(texture: Int, additive: Boolean): Boolean = !additive && present[texture]

        protected fun build(x: Double, y: Double, z: Double, view: FloatArray, bones: LunarParticles.Bones, mirrored: Boolean) {
            built = CosmeticWearers.frame
            particles.build(x, y, z, view, Renderer.VIEW_RIGHT, bones, GRASS, mirrored)
            present.fill(false)
            for (quad in 0 until quadCount) {
                val at = quad * Renderer.QUAD_FLOATS + Renderer.QUAD_TEXTURE
                val texture = quads[at].toInt()
                if (ParticleTextures.ready(texture)) present[texture] = true else quads[at] = -1f
            }
        }
    }

    /** The bones of a player, whose blocks [root] takes to where the particles are. */
    private class Skeleton : LunarParticles.Bones {
        val root = Matrix4f()
        private val bone = Matrix4f()
        /** Null if [root] is where its body is. */
        private var pose: FloatArray? = null

        fun follow(root: FloatArray, pose: FloatArray) {
            set(root, this.root).scale(PIXELS_PER_BLOCK)
            this.pose = pose
        }

        fun follow(root: FloatArray, model: PlayerModel) {
            System.arraycopy(root, 0, PLACED, 0, PLACED.size)
            //? if >= 1.21.4 {
            apply(model.root())
            //?} elif = 1.8.9 {
            /*if (model.sneaking && !OverflowAnimationsCompat.dropsSneakOffset()) CosmeticOrigin.applyLayerPart(PLACED, 0f, SNEAK_OFFSET, 0f, 0f, 0f, 0f, 1f, 1f, 1f)
            *///?}
            apply(model.body)
            set(PLACED, this.root).mul(FROM_LAYER).mul(BODY_ANCHOR)
            pose = null
        }

        private fun apply(part: ModelPart) {
            //? if > 1.8.9 {
            CosmeticOrigin.applyLayerPart(PLACED, part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale)
            //?} else {
            /*val scale = part as ModelPartScaleAccess
            CosmeticOrigin.applyLayerPart(
                PLACED, part.translateX * 16f + part.x, part.translateY * 16f + part.y, part.translateZ * 16f + part.z,
                part.rotationX, part.rotationY, part.rotationZ, scale.`veyra$scaleX`(), scale.`veyra$scaleY`(), scale.`veyra$scaleZ`(),
            )
            *///?}
        }

        override fun place(bone: Int, into: Matrix4f) {
            into.set(root)
            pose?.let { into.mul(LunarEmote.bone(it, bone, this.bone)) }
        }

        companion object {
            //? if = 1.8.9
            //private const val SNEAK_OFFSET = 3.2f
            private val PLACED = FloatArray(Renderer.ROOT_FLOATS)

            fun set(from: FloatArray, into: Matrix4f): Matrix4f = into.set(
                from[0], from[4], from[8], 0f,
                from[1], from[5], from[9], 0f,
                from[2], from[6], from[10], 0f,
                from[3], from[7], from[11], 1f,
            )
        }
    }

    /** Particles in the world, measured from a fixed place near the player. */
    private class Scene(val wearer: Long, val kind: Int) : Source(), LunarParticles.World {
        private val started = CosmeticWearers.clock
        private val originX = CosmeticOrigin.x
        private val originY = CosmeticOrigin.y
        private val originZ = CosmeticOrigin.z
        private val skeleton = Skeleton()
        private val shift = Matrix4f()
        private var fed = CosmeticWearers.frame

        val far: Boolean
            get() = abs(CosmeticOrigin.cameraX - originX) > REBASE_BLOCKS || abs(CosmeticOrigin.cameraY - originY) > REBASE_BLOCKS ||
                abs(CosmeticOrigin.cameraZ - originZ) > REBASE_BLOCKS
        val finished: Boolean get() = particles.finished()
        val seconds: Double get() = CosmeticWearers.clock - started

        fun play(effect: LunarParticles.Effect, ticks: Double, cycle: Int, restart: Boolean, place: (Skeleton) -> Unit) {
            fed = CosmeticWearers.frame
            place(skeleton)
            // the world is drawn from an origin that moves along with the camera
            shift.translation((CosmeticOrigin.x - originX).toFloat(), (CosmeticOrigin.y - originY).toFloat(), (CosmeticOrigin.z - originZ).toFloat())
            shift.mul(skeleton.root, skeleton.root)
            particles.play(effect, ticks, cycle, restart, CosmeticWearers.clock, skeleton, this)
        }

        fun draw() {
            // a frame may draw its shadows before the player is posed
            if (CosmeticWearers.frame - fed > 1) particles.fade(CosmeticWearers.clock, this)
            CosmeticOrigin.view(VIEW, 0f, 0f, 0f)
            build(CosmeticOrigin.cameraX - originX, CosmeticOrigin.cameraY - originY, CosmeticOrigin.cameraZ - originZ, VIEW, skeleton, mirrored = false)
        }

        override fun move(x: Double, y: Double, z: Double, radius: Double, motion: DoubleArray): Boolean {
            //? if > 1.8.9 {
            val level = Minecraft.getInstance().level ?: return false
            //?} else {
            /*val level = Minecraft.getInstance().world ?: return false
            *///?}
            return PetCollision.slide(level, originX + x, originY + y, originZ + z, radius, motion)
        }
    }

    /** The particles of [effect] around a player in a menu. */
    class Preview(val effect: LunarParticles.Effect) : Source() {
        private val started = CosmeticWearers.clock
        private val skeleton = Skeleton()
        private val view = FloatArray(Renderer.VIEW_FLOATS)
        /** Takes what is drawn to the player's place in the menu. */
        val model = Matrix4f()
        var fed = -1
            private set

        fun play(body: EmoteBodyDraw, seconds: Float, eye: Matrix4f, layer: Matrix4f) {
            CosmeticWearers.begin()
            skeleton.follow(BLOCKS, body.pose)
            particles.play(effect, seconds * TICKS_PER_SECOND, cycle(body.emote), true, CosmeticWearers.clock, skeleton, null)
            PreviewEffects.place(view, model, eye, layer, 1f)
            finish(view)
        }

        fun play(model: PlayerModel, root: FloatArray, view: FloatArray) {
            skeleton.follow(root, model)
            if (fed < 0) for (tick in 0 until PREVIEW_LEAD) particles.play(effect, tick.toDouble(), COSMETIC_CYCLE, false, CosmeticWearers.clock, skeleton, null)
            val seconds = CosmeticWearers.clock - started
            particles.play(effect, PREVIEW_LEAD + seconds * TICKS_PER_SECOND, COSMETIC_CYCLE, false, CosmeticWearers.clock, skeleton, null)
            finish(view)
        }

        private fun finish(view: FloatArray) {
            fed = CosmeticWearers.frame
            build(
                view[Renderer.VIEW_CAMERA].toDouble(), view[Renderer.VIEW_CAMERA + 1].toDouble(), view[Renderer.VIEW_CAMERA + 2].toDouble(),
                view, skeleton, mirrored = true,
            )
        }
    }

    private class Emoting(val body: EmoteBodyDraw) {
        var frame = 0
    }

    private val scenes = ArrayList<Scene>()
    private val emoting = HashMap<Long, Emoting>()
    private val previews = HashMap<Pair<Long, Int>, Preview>()
    private val VIEW = FloatArray(Renderer.VIEW_FLOATS)
    private val BLOCKS = FloatArray(Renderer.ROOT_FLOATS).also(CosmeticOrigin::still)

    init {
        eventHandler<WorldEvent.Unload> { gone = true }
    }

    @Volatile
    private var gone = false

    private fun clean() {
        if (!gone) return
        gone = false
        scenes.clear()
        emoting.clear()
    }

    private fun cycle(emote: LunarEmote): Int = if (emote.looping()) emote.duration() else 0

    private fun scene(wearer: Long, kind: Int): Scene =
        scenes.firstOrNull { it.wearer == wearer && it.kind == kind } ?: Scene(wearer, kind).also { scenes += it }

    /** The emote of a player in the world, drawn at [root]. [effect] is null if it has no particles. */
    fun emote(wearer: Long, body: EmoteBodyDraw, effect: LunarParticles.Effect?, seconds: Float, root: FloatArray) {
        if (wearer == CosmeticWearers.localWearer && FirstPersonView.ownEyes()) return
        clean()
        val known = emoting[wearer]?.takeIf { it.body === body } ?: Emoting(body).also { emoting[wearer] = it }
        known.frame = CosmeticWearers.frame
        if (effect == null) return
        scene(wearer, EMOTE).play(effect, seconds * TICKS_PER_SECOND, cycle(body.emote), true) { it.follow(root, body.pose) }
    }

    /** A cosmetic on a player whose model is drawn at [root]. */
    fun wear(wearer: CosmeticWearers.Wearer, slot: BodySlot, effect: LunarParticles.Effect, model: PlayerModel, root: FloatArray) {
        if (wearer.preview) {
            val key = wearer.id to slot.ordinal
            val preview = previews[key]?.takeIf { it.effect === effect } ?: Preview(effect).also { previews[key] = it }
            preview.play(model, root, wearer.previewView)
            return
        }
        if (wearer.local && FirstPersonView.ownEyes()) return
        clean()
        val emote = emoting[wearer.id]?.takeIf { it.frame == CosmeticWearers.frame }
        val scene = scene(wearer.id, slot.ordinal)
        scene.play(effect, scene.seconds * TICKS_PER_SECOND, COSMETIC_CYCLE, false) {
            if (emote != null) it.follow(root, emote.body.pose) else it.follow(root, model)
        }
    }

    /** Adds what [wear] prepared for a player in a menu. */
    fun previews(wearer: CosmeticWearers.Wearer, sources: MutableList<EffectSource>) {
        if (!wearer.preview || previews.isEmpty()) return
        previews.values.removeIf { CosmeticWearers.frame - it.fed > 600 }
        for ((key, preview) in previews) if (key.first == wearer.id && preview.fed == CosmeticWearers.frame) sources += preview
    }

    /** Queues what is in the air for drawing. */
    fun add() {
        clean()
        if (scenes.isEmpty()) return
        emoting.values.removeIf { CosmeticWearers.frame - it.frame > 1 }
        scenes.removeIf { scene ->
            if (scene.far) return@removeIf true
            scene.draw()
            if (scene.finished) return@removeIf true
            CosmeticEffects.pending(scene)
            false
        }
    }
}
