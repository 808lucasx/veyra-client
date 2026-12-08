package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import com.mojang.authlib.minecraft.UserApiService;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.telemetry.ClientTelemetryManager;
//?} else {
/*import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Session;
import net.minecraft.network.Connection;
import net.minecraft.client.render.pipeline.RenderTarget;
*///?}
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.concurrent.CompletableFuture;

//? if >= 26.3 {
import com.mojang.authlib.services.ProfileResult;
//?}

//? if < 26.3 && > 1.8.9 {
/*import com.mojang.authlib.yggdrasil.ProfileResult;
*///?}

//? if >= 1.21.10
import net.minecraft.client.particle.ParticleEngine;

//? if >= 26.2 {
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
//?}

//? if < 1.21.8 && > 1.8.9 {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
*///?}

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    //? if > 1.8.9 {
    @Accessor("missTime")
    void veyra$setAttackDelay(int ticks);
    //?} else {
    /*@Accessor("attackCooldown")
    void veyra$setAttackDelay(int ticks);
    *///?}

    //? if > 1.8.9 {
    @Mutable
    @Accessor("user")
    void veyra$setUser(User user);

    @Mutable
    @Accessor("profileFuture")
    void veyra$setProfileFuture(CompletableFuture<ProfileResult> profileFuture);

    @Mutable
    @Accessor("userApiService")
    void veyra$setUserApiService(UserApiService userApiService);

    @Mutable
    @Accessor("userPropertiesFuture")
    void veyra$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> userPropertiesFuture);

    @Mutable
    @Accessor("profileKeyPairManager")
    void veyra$setProfileKeyPairManager(ProfileKeyPairManager profileKeyPairManager);

    @Mutable
    @Accessor("telemetryManager")
    void veyra$setTelemetryManager(ClientTelemetryManager telemetryManager);

    //? if >= 26.2 {
    @Mutable
    @Accessor("playerSocialManager")
    void veyra$setPlayerSocialManager(PlayerSocialManager playerSocialManager);

    @Accessor("remoteFriendListUpdateHandler")
    RemoteFriendListUpdateHandler veyra$getRemoteFriendListUpdateHandler();

    @Mutable
    @Accessor("remoteFriendListUpdateHandler")
    void veyra$setRemoteFriendListUpdateHandler(RemoteFriendListUpdateHandler handler);
    //?}

    //?} else {
    /*@Mutable
    @Accessor("session")
    void veyra$setSession(Session session);

    @Accessor("profileProperties")
    PropertyMap veyra$getProfileProperties();

    @Accessor("renderTarget")
    void veyra$setMainRenderTarget(RenderTarget target);

    @Accessor("connection")
    Connection veyra$getConnection();
    *///?}

    //? if >= 1.21.10 {
    @Mutable
    @Accessor("particleEngine")
    void veyra$setParticleEngine(ParticleEngine engine);
    //?}

    //? if < 1.21.8 && > 1.8.9 {
    /*@Mutable
    @Accessor("mainRenderTarget")
    void veyra$setMainRenderTarget(RenderTarget target);
    *///?}
}
