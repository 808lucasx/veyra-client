package gg.veyra.mixin.compat.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

//? if >= 26.2 && < 26.4 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.systems.RenderSystem;
//? if >= 26.3 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.oit.OitStage;
//?} else {
/*import com.mojang.blaze3d.pipeline.RenderPipeline;
*///?}
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.HashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.resources.Identifier;
import gg.veyra.client.lobby.LobbySodiumUniforms;
import gg.veyra.client.lobby.LobbySodiumWave;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public abstract class MixinShaderChunkRendererPipelineLobby {
    //? if >= 26.2 && < 26.4 {
    //? if >= 26.3 {
    @Unique
    private static final String veyra$BUILDER = "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;";
    @Unique
    private static final String veyra$PIPELINE = "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;";
    @Unique
    private static final String veyra$SNIPPETS = "[Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Snippet;";
    //?} else {
    /*@Unique
    private static final String veyra$BUILDER = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;";
    @Unique
    private static final String veyra$PIPELINE = "Lcom/mojang/blaze3d/pipeline/RenderPipeline;";
    @Unique
    private static final String veyra$SNIPPETS = "[Lcom/mojang/blaze3d/pipeline/RenderPipeline$Snippet;";
    *///?}
    @Unique
    private static final String veyra$IDENTIFIER = "Lnet/minecraft/resources/Identifier;";
    @Unique
    private static final String veyra$SHADER = "blocks/block_layer_opaque";
    @Unique
    private static final String veyra$PASS = "Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;";
    @Unique
    private static final String veyra$OIT_STAGE = "Lnet/minecraft/client/renderer/oit/OitStage;";
    @Unique
    private static final String veyra$CREATE = "createShader(Ljava/lang/String;" + veyra$PASS + ")" + veyra$PIPELINE;
    @Unique
    private static final String veyra$CREATE_OIT = "createOITShader(Ljava/lang/String;" + veyra$PASS + veyra$OIT_STAGE + ")Lnet/minecraft/client/renderer/oit/OitPipelineSet;";

    @Unique
    private static final Map<TerrainRenderPass, RenderPipeline> veyra$programs = new HashMap<>();
    //? if >= 26.3
    @Unique private static final Map<TerrainRenderPass, OitPipelineSet> veyra$oitPrograms = new HashMap<>();
    @Unique
    private static boolean veyra$building;

    //? if >= 26.3 {
    @Inject(method = "compileProgram(" + veyra$PASS + veyra$OIT_STAGE + ")" + veyra$PIPELINE, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void veyra$lobbyProgram(TerrainRenderPass pass, OitStage stage, CallbackInfoReturnable<RenderPipeline> cir) {
        if (!LobbySodiumWave.active()) return;
        RenderPipeline program = LobbySodiumUniforms.ready() ? this.veyra$program(pass, stage) : null;
        LobbySodiumUniforms.bound = program != null;
        if (program != null) cir.setReturnValue(program);
    }
    //?} else {
    /*@Inject(method = "compileProgram(" + veyra$PASS + ")" + veyra$PIPELINE, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void veyra$lobbyProgram(TerrainRenderPass pass, CallbackInfoReturnable<RenderPipeline> cir) {
        if (!LobbySodiumWave.active()) return;
        RenderPipeline program = LobbySodiumUniforms.ready() ? this.veyra$program(pass) : null;
        LobbySodiumUniforms.bound = program != null;
        if (program != null) cir.setReturnValue(program);
    }
    *///?}

    //? if >= 26.3 {
    @Unique
    private RenderPipeline veyra$program(TerrainRenderPass pass, OitStage stage) {
        try {
            RenderPipeline program;
            if (stage == null) {
                program = veyra$programs.get(pass);
                if (program == null) {
                    program = (RenderPipeline) this.veyra$build("createShader", new Class<?>[]{String.class, TerrainRenderPass.class}, veyra$SHADER, pass);
                    veyra$programs.put(pass, program);
                    LobbySodiumUniforms.built(program.getLocation());
                }
            } else {
                OitPipelineSet set = veyra$oitPrograms.get(pass);
                if (set == null) {
                    set = (OitPipelineSet) this.veyra$build("createOITShader", new Class<?>[]{String.class, TerrainRenderPass.class, OitStage.class}, veyra$SHADER, pass, stage);
                    veyra$oitPrograms.put(pass, set);
                    LobbySodiumUniforms.built(set.accumulatePipeline().getLocation());
                }
                program = set.getPipeline(stage);
            }
            if (RenderSystem.getCompiledPipelineNullable(program) != null) return program;
            LobbySodiumWave.fail("Sodium lobby pipeline " + program.getLocation() + " did not compile", null);
        } catch (Throwable error) {
            LobbySodiumWave.fail("Sodium lobby pipeline", error);
        }
        return null;
    }
    //?} else {
    /*@Unique
    private RenderPipeline veyra$program(TerrainRenderPass pass) {
        try {
            RenderPipeline program = veyra$programs.get(pass);
            if (program == null) {
                program = (RenderPipeline) this.veyra$build("createShader", new Class<?>[]{String.class, TerrainRenderPass.class}, veyra$SHADER, pass);
                veyra$programs.put(pass, program);
                LobbySodiumUniforms.built(program.getLocation());
            }
            if (RenderSystem.getDevice().precompilePipeline(program).isValid()) return program;
            LobbySodiumWave.fail("Sodium lobby pipeline " + program.getLocation() + " did not compile", null);
        } catch (Throwable error) {
            LobbySodiumWave.fail("Sodium lobby pipeline", error);
        }
        return null;
    }
    *///?}

    @Unique
    private Object veyra$build(String name, Class<?>[] types, Object... args) throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle handle = lookup.unreflect(lookup.lookupClass().getDeclaredMethod(name, types)).bindTo(this);
        veyra$building = true;
        try {
            return handle.invokeWithArguments(args);
        } finally {
            veyra$building = false;
        }
    }

    @ModifyExpressionValue(
            method = {veyra$CREATE, veyra$CREATE_OIT},
            at = @At(value = "INVOKE", target = veyra$PIPELINE + "builder(" + veyra$SNIPPETS + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private RenderPipeline.Builder veyra$waveGroup(RenderPipeline.Builder builder) {
        return veyra$building ? builder.withBindGroupLayout(LobbySodiumUniforms.LAYOUT) : builder;
    }

    @ModifyArg(
            method = {veyra$CREATE, veyra$CREATE_OIT},
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withLocation(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private Identifier veyra$location(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyPipelineId(id) : id;
    }

    @ModifyArg(
            method = {veyra$CREATE, veyra$CREATE_OIT},
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withVertexShader(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private Identifier veyra$vertex(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyId(id) : id;
    }

    @ModifyArg(
            method = {veyra$CREATE, veyra$CREATE_OIT},
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withFragmentShader(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private Identifier veyra$fragment(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyId(id) : id;
    }

    //? if >= 26.3 {
    @ModifyArg(
            method = veyra$CREATE_OIT,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/oit/OitPipelineSet;builder(Ljava/lang/String;" + veyra$BUILDER + ")Lnet/minecraft/client/renderer/oit/OitPipelineSet$Builder;"
            ),
            index = 0,
            remap = false,
            require = 0
    )
    private String veyra$oitSuffix(String suffix) {
        return veyra$building ? LobbySodiumUniforms.lobbySuffix(suffix) : suffix;
    }
    //?}
    //?}
}
