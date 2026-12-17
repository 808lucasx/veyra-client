package gg.veyra.mixin.compat.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

//? if >= 26.4 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.HashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import gg.veyra.client.lobby.LobbySodiumUniforms;
import gg.veyra.client.lobby.LobbySodiumWave;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

// Sodium on 26.4 builds its terrain pipelines here instead of in ShaderChunkRenderer
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines", remap = false)
public abstract class MixinSodiumTerrainPipelinesLobby {
    //? if >= 26.4 {
    /*@Unique
    private static final String veyra$BUILDER = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;";
    @Unique
    private static final String veyra$IDENTIFIER = "Lnet/minecraft/resources/Identifier;";
    @Unique
    private static final String veyra$CREATE = "createShader(Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/ShaderCompilationParameters;)Lcom/mojang/blaze3d/pipeline/RenderPipeline;";

    @Unique
    private static final Map<ShaderCompilationParameters, RenderPipeline> veyra$programs = new HashMap<>();
    @Unique
    private static boolean veyra$building;

    @Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void veyra$lobbyProgram(ShaderCompilationParameters parameters, CallbackInfoReturnable<RenderPipeline> cir) {
        if (!LobbySodiumWave.active()) return;
        RenderPipeline program = LobbySodiumUniforms.ready() ? veyra$program(parameters) : null;
        LobbySodiumUniforms.bound = program != null;
        if (program != null) cir.setReturnValue(program);
    }

    @Unique
    private static RenderPipeline veyra$program(ShaderCompilationParameters parameters) {
        try {
            RenderPipeline program = veyra$programs.get(parameters);
            if (program == null) {
                program = veyra$build(parameters);
                veyra$programs.put(parameters, program);
                LobbySodiumUniforms.built(program.getLocation());
            }
            // matches the subpass vanilla draws terrain in for each transparency stage
            RenderPassLayout.Subpass subpass = parameters.stage() == null ? RenderPassLayouts.COLOR_DEPTH.subpass(0) : parameters.stage().subpass();
            if (RenderSystem.getCompiledPipelineNullable(program, subpass) != null) return program;
            LobbySodiumWave.fail("Sodium lobby pipeline " + program.getLocation() + " did not compile", null);
        } catch (Throwable error) {
            LobbySodiumWave.fail("Sodium lobby pipeline", error);
        }
        return null;
    }

    @Unique
    private static RenderPipeline veyra$build(ShaderCompilationParameters parameters) throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle handle = lookup.unreflect(lookup.lookupClass().getDeclaredMethod("createShader", ShaderCompilationParameters.class));
        veyra$building = true;
        try {
            return (RenderPipeline) handle.invoke(parameters);
        } finally {
            veyra$building = false;
        }
    }

    @ModifyExpressionValue(
            method = veyra$CREATE,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderPipeline;builder([Lcom/mojang/blaze3d/pipeline/RenderPipeline$Snippet;)" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private static RenderPipeline.Builder veyra$waveGroup(RenderPipeline.Builder builder) {
        return veyra$building ? builder.withBindGroupLayout(LobbySodiumUniforms.LAYOUT) : builder;
    }

    @ModifyArg(
            method = veyra$CREATE,
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withLocation(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private static Identifier veyra$location(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyPipelineId(id) : id;
    }

    @ModifyArg(
            method = veyra$CREATE,
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withVertexShader(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private static Identifier veyra$vertex(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyId(id) : id;
    }

    @ModifyArg(
            method = veyra$CREATE,
            at = @At(value = "INVOKE", target = veyra$BUILDER + "withFragmentShader(" + veyra$IDENTIFIER + ")" + veyra$BUILDER),
            remap = false,
            require = 0
    )
    private static Identifier veyra$fragment(Identifier id) {
        return veyra$building ? LobbySodiumUniforms.lobbyId(id) : id;
    }
    *///?}
}
