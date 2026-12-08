package gg.veyra.mixin.compat.argentum;

//? if = 1.8.9 {
/*import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import org.embeddedt.embeddium.impl.gl.device.CommandList;
import org.embeddedt.embeddium.impl.gl.shader.GlProgram;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.lwjgl.opengl.GL20;
import gg.veyra.client.lobby.LobbySodiumWave;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.ShaderChunkRenderer", remap = false)
public class MixinCeleritasShaderChunkRendererLobby {
    @Unique
    private static final String VEYRA_LOBBY_SHADER = "veyra_lobby/blocks/block_layer_opaque";

    @Unique
    private static final String VEYRA_WAVE_UNIFORM = "u_PolyLobbyWave";

    @Unique
    private static MethodHandle veyra$createShader;

    @Unique
    private static MethodHandle veyra$activeProgram;

    @Unique
    private final Map<ChunkShaderOptions, GlProgram<?>> veyra$lobbyPrograms = new HashMap<>();

    @Unique
    private final Map<GlProgram<?>, Integer> veyra$waveUniforms = new IdentityHashMap<>();

    @Inject(method = "compileProgram(Lorg/embeddedt/embeddium/impl/render/chunk/shader/ChunkShaderOptions;)Lorg/embeddedt/embeddium/impl/gl/shader/GlProgram;", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$lobbyProgram(ChunkShaderOptions options, CallbackInfoReturnable<GlProgram<?>> cir) {
        if (!LobbySodiumWave.active()) return;
        GlProgram<?> program = veyra$lobbyPrograms.get(options);
        if (program == null && !veyra$lobbyPrograms.containsKey(options)) {
            program = veyra$build(options);
            veyra$lobbyPrograms.put(options, program);
        }
        if (program != null) cir.setReturnValue(program);
    }

    @Inject(method = "begin(Lorg/embeddedt/embeddium/impl/render/chunk/terrain/TerrainRenderPass;)V", at = @At("TAIL"), remap = false, require = 0, expect = 0)
    private void veyra$lobbyWave(TerrainRenderPass pass, CallbackInfo ci) {
        if (veyra$waveUniforms.isEmpty() || !LobbySodiumWave.active()) return;
        Integer uniform;
        try {
            uniform = veyra$waveUniforms.get((GlProgram<?>) veyra$activeProgram.invoke((Object) this));
        } catch (Throwable error) {
            LobbySodiumWave.fail("Celeritas active program", error);
            return;
        }
        if (uniform != null) GL20.glUniform2f(uniform, LobbySodiumWave.seconds(), LobbySodiumWave.aim());
    }

    @Inject(method = "delete(Lorg/embeddedt/embeddium/impl/gl/device/CommandList;)V", at = @At("TAIL"), remap = false, require = 0, expect = 0)
    private void veyra$deleteLobbyPrograms(CommandList commandList, CallbackInfo ci) {
        for (GlProgram<?> program : veyra$lobbyPrograms.values()) {
            if (program != null) program.delete();
        }
        veyra$lobbyPrograms.clear();
        veyra$waveUniforms.clear();
    }

    @Unique
    private GlProgram<?> veyra$build(ChunkShaderOptions options) {
        GlProgram<?> program;
        try {
            if (veyra$createShader == null) {
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                veyra$activeProgram = lookup.findGetter(lookup.lookupClass(), "activeProgram", GlProgram.class);
                veyra$createShader = lookup.findVirtual(lookup.lookupClass(), "createShader", MethodType.methodType(GlProgram.class, String.class, ChunkShaderOptions.class));
            }
            program = (GlProgram<?>) veyra$createShader.invoke((Object) this, VEYRA_LOBBY_SHADER, options);
        } catch (Throwable error) {
            LobbySodiumWave.fail("Celeritas lobby program", error);
            return null;
        }
        if (!LobbySodiumWave.active()) {
            program.delete();
            return null;
        }
        int uniform = GL20.glGetUniformLocation(program.handle(), VEYRA_WAVE_UNIFORM);
        if (uniform < 0) {
            program.delete();
            LobbySodiumWave.fail("Celeritas lobby uniform", null);
            return null;
        }
        veyra$waveUniforms.put(program, uniform);
        return program;
    }
}
*///?}
