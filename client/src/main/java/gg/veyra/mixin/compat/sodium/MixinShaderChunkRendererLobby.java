package gg.veyra.mixin.compat.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

//? if sodium && < 26.2 {
/*import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.gl.shader.uniform.GlUniformFloat2v;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderOptions;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import gg.veyra.client.lobby.LobbySodiumWave;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public abstract class MixinShaderChunkRendererLobby {
    //? if sodium && < 26.2 {
    /*@Unique
    private static final Logger veyra$LOGGER = LogManager.getLogger("Veyra/Lobby");
    @Unique
    private static final String veyra$LOBBY_PATH = "veyra_lobby/block_layer_opaque";
    @Unique
    private static final String veyra$WAVE_UNIFORM = "u_PolyLobbyWave";

    @Unique
    private static boolean veyra$resolved;
    @Unique
    private static MethodHandle veyra$createShader;
    @Unique
    private static MethodHandle veyra$activeProgram;

    @Unique
    private final Map<ChunkShaderOptions, GlProgram<ChunkShaderInterface>> veyra$lobbyPrograms = new HashMap<>();
    @Unique
    private final Map<GlProgram<ChunkShaderInterface>, GlUniformFloat2v> veyra$waveUniforms = new IdentityHashMap<>();

    @Unique
    private static boolean veyra$resolve() {
        if (!veyra$resolved) {
            veyra$resolved = true;
            try {
                Method create = ShaderChunkRenderer.class.getDeclaredMethod("createShader", String.class, ChunkShaderOptions.class);
                create.setAccessible(true);
                Field active = ShaderChunkRenderer.class.getDeclaredField("activeProgram");
                active.setAccessible(true);
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                veyra$activeProgram = lookup.unreflectGetter(active);
                veyra$createShader = lookup.unreflect(create);
            } catch (Throwable error) {
                veyra$createShader = null;
                veyra$activeProgram = null;
                LobbySodiumWave.fail("Sodium's ShaderChunkRenderer has no createShader(String, ChunkShaderOptions) or activeProgram", error);
            }
        }
        return veyra$createShader != null;
    }

    @Inject(method = "compileProgram(Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/ChunkShaderOptions;)Lnet/caffeinemc/mods/sodium/client/gl/shader/GlProgram;", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$lobbyProgram(ChunkShaderOptions options, CallbackInfoReturnable<GlProgram<ChunkShaderInterface>> cir) {
        if (!LobbySodiumWave.active()) {
            return;
        }
        GlProgram<ChunkShaderInterface> program = this.veyra$lobbyPrograms.get(options);
        if (program == null) {
            program = this.veyra$buildLobbyProgram(options);
        }
        if (program != null) {
            cir.setReturnValue(program);
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private GlProgram<ChunkShaderInterface> veyra$buildLobbyProgram(ChunkShaderOptions options) {
        if (!veyra$resolve()) {
            return null;
        }
        GlProgram<ChunkShaderInterface> program;
        GlUniformFloat2v wave;
        try {
            Object built = veyra$createShader.invoke((Object) this, veyra$LOBBY_PATH, options);
            program = (GlProgram<ChunkShaderInterface>) built;
            wave = program.bindUniformOptional(veyra$WAVE_UNIFORM, GlUniformFloat2v::new);
        } catch (Throwable error) {
            LobbySodiumWave.fail("building the lobby chunk program", error);
            return null;
        }
        if (wave == null || !LobbySodiumWave.active()) {
            program.delete();
            if (wave == null) {
                LobbySodiumWave.fail("the lobby chunk program has no " + veyra$WAVE_UNIFORM, null);
            }
            return null;
        }
        this.veyra$lobbyPrograms.put(options, program);
        this.veyra$waveUniforms.put(program, wave);
        veyra$LOGGER.info("Built Sodium lobby chunk program for pass {}", options.pass());
        return program;
    }

    @Inject(method = "begin", at = @At("TAIL"), remap = false, require = 0, expect = 0)
    private void veyra$lobbyWave(CallbackInfo ci) {
        if (this.veyra$waveUniforms.isEmpty() || veyra$activeProgram == null) {
            return;
        }
        Object active;
        try {
            active = veyra$activeProgram.invoke((Object) this);
        } catch (Throwable error) {
            return;
        }
        GlUniformFloat2v wave = this.veyra$waveUniforms.get(active);
        if (wave != null) {
            wave.set(LobbySodiumWave.seconds(), LobbySodiumWave.aim());
        }
    }

    @Inject(method = "delete", at = @At("TAIL"), remap = false, require = 0, expect = 0)
    private void veyra$deleteLobbyPrograms(CallbackInfo ci) {
        this.veyra$lobbyPrograms.values().forEach(GlProgram::delete);
        this.veyra$lobbyPrograms.clear();
        this.veyra$waveUniforms.clear();
    }
    *///?}
}
