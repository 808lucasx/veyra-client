package gg.veyra.client.cosmetics.render

//? if > 1.8.9 {
import gg.veyra.client.cosmetics.CachedCape
import gg.veyra.client.lobby.LobbySodiumWave
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Player

//? if >= 1.21.5 {
import gg.veyra.client.lobby.LobbyPipelines
//?}

//? if >= 26.4 {
/*import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.pipeline.RenderPipelines
*///?} elif >= 26.3 {
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import gg.veyra.mixin.client.access.RenderPipelinesAccessor
import net.minecraft.client.renderer.BindGroupLayouts
//?} elif >= 26.2 {
/*import com.mojang.blaze3d.pipeline.ColorTargetState
import com.mojang.blaze3d.pipeline.RenderPipeline
import gg.veyra.mixin.client.access.RenderPipelinesAccessor
import net.minecraft.client.renderer.BindGroupLayouts
*///?} elif >= 1.21.5 {
/*import com.mojang.blaze3d.pipeline.RenderPipeline
import gg.veyra.mixin.client.access.RenderPipelinesAccessor
*///?} else {
/*import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.ShaderInstance
*///?}

//? if >= 1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
//?} else {
/*import net.minecraft.client.renderer.RenderStateShard
import net.minecraft.client.renderer.RenderType
*///?}

/** Draws [CapeShader]s in place of a cape's texture. Their inputs travel as overlay coordinates, which capes don't use. */
object CapeShaders {
    private val types = HashMap<List<Any>, RenderType>()

    /** Null to draw the cape's still texture, as with a shader pack, which wouldn't know these shaders. */
    fun type(cape: CachedCape): RenderType? {
        val shader = cape.shader ?: return null
        if (LobbySodiumWave.packInUse() || !usable(shader)) return null
        val textures = cape.samplerTextures() ?: return null
        return types.getOrPut(listOf(shader, textures)) { create(shader, textures) }
    }

    /** The overlay to draw [cape] with, which the cape's vertex shader unpacks. */
    fun overlay(cape: CachedCape, player: Player?): Int {
        val shader = checkNotNull(cape.shader)
        if (shader.input == CapeShader.Input.TIME) return CapeInputs.millis()
        val color = CapeInputs.color(shader, player)
        val glow = if (shader.input == CapeShader.Input.GLOW) (CapeInputs.glow(player) * 255f).toInt() else 0
        return (color shr 16 and 0xFF) or (color and 0xFF00) or (color and 0xFF shl 16) or (glow shl 24)
    }

    //? if >= 1.21.5 {
    private val pipelines = HashMap<CapeShader, RenderPipeline>()

    private fun usable(shader: CapeShader) = LobbyPipelines.usable(pipeline(shader))

    private fun pipeline(shader: CapeShader): RenderPipeline = pipelines.getOrPut(shader) {
        //? if >= 26.4 {
        /*val builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.LIGHTING)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
        *///?} else {
        val builder = RenderPipeline.builder(RenderPipelinesAccessor.`veyra$entitySnippet`())
        //?}
        builder
            .withLocation(Identifier.fromNamespaceAndPath("veyra", "pipeline/${shader.id}"))
            .withVertexShader(Identifier.fromNamespaceAndPath("veyra", "core/cape"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("veyra", "core/${shader.id}"))
            .withCull(false)
        if (shader.samplers.size > 1) {
            //? if >= 26.2 {
            builder.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            //?} else {
            /*builder.withSampler("Sampler1")
            *///?}
        }
        //? if >= 26.2 {
        builder.withColorTargetState(ColorTargetState.DEFAULT)
        //?}
        builder.build()
    }
    //?} else {
    /*/** Filled as the game loads its shaders. */
    val programs = HashMap<CapeShader, ShaderInstance>()

    private fun usable(shader: CapeShader) = programs[shader] != null
    *///?}

    private fun create(shader: CapeShader, textures: List<Identifier>): RenderType {
        val name = "veyra_" + shader.id
        //? if >= 1.21.11 {
        //? if >= 26.4 {
        /*val setup = RenderSetup.nonOitBuilder(pipeline(shader))
        *///?} else {
        val setup = RenderSetup.builder(pipeline(shader))
        //?}
        textures.forEachIndexed { i, texture -> setup.withTexture("Sampler$i", texture) }
        return RenderType.create(name, setup.useLightmap().createRenderSetup())
        //?} else {
        /*val samplers = RenderStateShard.MultiTextureStateShard.builder()
        for (texture in textures) samplers.add(texture, false, false)
        return RenderType.create(
            name,
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            BUFFER_SIZE,
            false,
            false,
            RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.ShaderStateShard { programs[shader] })
                .setTextureState(samplers.build())
                .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                .setCullState(RenderStateShard.NO_CULL)
                .setLightmapState(RenderStateShard.LIGHTMAP)
                .createCompositeState(false),
        )
        *///?}
    }

    //? if < 1.21.11 {
    /*private const val BUFFER_SIZE = 1536
    *///?}
}
//?} else {
/*import gg.veyra.client.cosmetics.CachedCape
import net.minecraft.client.Minecraft
import net.minecraft.client.entity.living.player.ClientPlayerEntity
import net.minecraft.client.render.platform.GLX
import net.minecraft.client.render.platform.GlStateManager
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.slf4j.LoggerFactory

/** Draws [CapeShader]s in place of a cape's texture. */
internal object CapeShaders {
    private const val FOLDER = "/assets/veyra/shaders/"
    private const val SECOND_SAMPLER = 2

    private val logger = LoggerFactory.getLogger("veyra/capes")
    private val programs = HashMap<CapeShader, Int>()

    /** Runs [draw] with the cape's shader. False if it has to be drawn with its still texture instead. */
    fun draw(cape: CachedCape, player: ClientPlayerEntity?, draw: Runnable): Boolean {
        val shader = cape.shader ?: return false
        // another shader is in charge, as with OptiFine's shader packs
        if (GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != 0) return false
        val textures = cape.samplerTextures() ?: return false
        val program = programs.getOrPut(shader) {
            runCatching { build(shader) }.onFailure { logger.warn("Cape shader {} unavailable", shader.id, it) }.getOrDefault(0)
        }
        if (program == 0) return false
        val manager = Minecraft.getInstance().textureManager
        GlStateManager.activeTexture(GLX.GL_TEXTURE1)
        val lit = GL11.glIsEnabled(GL11.GL_TEXTURE_2D)
        GlStateManager.activeTexture(GLX.GL_TEXTURE0)
        if (textures.size > 1) {
            GlStateManager.activeTexture(GLX.GL_TEXTURE0 + SECOND_SAMPLER)
            manager.bind(textures[1])
            GlStateManager.activeTexture(GLX.GL_TEXTURE0)
        }
        textures.firstOrNull()?.let(manager::bind)
        GL20.glUseProgram(program)
        try {
            val color = CapeInputs.color(shader, player)
            val glow = if (shader.input == CapeShader.Input.GLOW) CapeInputs.glow(player) else 0f
            set(program, "Sampler2", 1)
            set(program, if (shader.samplers.isEmpty()) "Sampler0" else shader.samplers[0], 0)
            if (shader.samplers.size > 1) set(program, shader.samplers[1], SECOND_SAMPLER)
            set(program, "FogMode", if (!GL11.glIsEnabled(GL11.GL_FOG)) 0 else if (GL11.glGetInteger(GL11.GL_FOG_MODE) == GL11.GL_LINEAR) 1 else 2)
            GL20.glUniform1f(at(program, "Lightmap"), if (lit) 1f else 0f)
            GL20.glUniform2f(at(program, "OutSize"), shader.width.toFloat(), shader.height.toFloat())
            GL20.glUniform1f(at(program, "TimeSeconds"), CapeInputs.millis() / 1000f)
            GL20.glUniform3f(at(program, "VelocitySmooth"), glow * 8f, 0f, 0f)
            for (name in arrayOf("LunarPlusColor", "BiomeColor")) {
                GL20.glUniform3f(at(program, name), (color shr 16 and 0xFF) / 255f, (color shr 8 and 0xFF) / 255f, (color and 0xFF) / 255f)
            }
            draw.run()
        } finally {
            GL20.glUseProgram(0)
        }
        return true
    }

    private fun at(program: Int, name: String) = GL20.glGetUniformLocation(program, name)

    private fun set(program: Int, name: String, value: Int) = GL20.glUniform1i(at(program, name), value)

    private fun build(shader: CapeShader): Int {
        val id = GL20.glCreateProgram()
        val samplers = shader.samplers.joinToString("") { "uniform sampler2D $it;\n" }
        GL20.glAttachShader(id, compile(GL20.GL_VERTEX_SHADER, read("legacy/cape.vsh")))
        GL20.glAttachShader(id, compile(GL20.GL_FRAGMENT_SHADER, read("legacy/cape.fsh") + "\n" + samplers + read("include/${shader.id}.glsl")))
        GL20.glLinkProgram(id)
        check(GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == GL11.GL_TRUE) { GL20.glGetProgramInfoLog(id, MAX_LOG) }
        return id
    }

    private const val MAX_LOG = 4096

    private fun read(name: String) = checkNotNull(CapeShaders::class.java.getResourceAsStream(FOLDER + name)).use { it.readBytes().decodeToString() }

    private fun compile(type: Int, source: String): Int {
        val id = GL20.glCreateShader(type)
        GL20.glShaderSource(id, source)
        GL20.glCompileShader(id)
        check(GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_TRUE) { GL20.glGetShaderInfoLog(id, MAX_LOG) }
        return id
    }
}
*///?}
