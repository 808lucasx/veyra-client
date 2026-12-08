package gg.veyra.mixin.client;

//? if > 1.8.9 {

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import gg.veyra.client.cosmetics.moments.Moments;
import gg.veyra.client.cosmetics.render.WearerJumps;
import gg.veyra.client.emoji.EmojiRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class MixinClientPacketListener {
    @Unique
    //? if >= 1.21.10 {
    private static final String VEYRA_SAME_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";
    //?} else {
    /*private static final String VEYRA_SAME_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V";
    *///?}

    @ModifyVariable(method = "sendChat(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String veyra$emojiChat(String message) {
        return EmojiRegistry.toShortcodes(message);
    }

    @ModifyVariable(method = "sendCommand(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String veyra$emojiCommand(String command) {
        return EmojiRegistry.commandToShortcodes(command);
    }

    @Inject(
        method = "handleRespawn",
        at = @At(value = "INVOKE", target = VEYRA_SAME_THREAD, shift = At.Shift.AFTER)
    )
    private void veyra$respawnMoment(ClientboundRespawnPacket packet, CallbackInfo ci) {
        Moments.onRespawnPacket();
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void veyra$respawnBreaksRings(ClientboundRespawnPacket packet, CallbackInfo ci) {
        WearerJumps.localRespawned();
    }

    @Inject(
        method = "handleMovePlayer",
        at = @At(value = "INVOKE", target = VEYRA_SAME_THREAD, shift = At.Shift.AFTER)
    )
    private void veyra$positionSyncStarts(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        WearerJumps.localSyncStarted();
    }

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void veyra$positionSyncBreaksRings(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        WearerJumps.localSyncEnded();
    }

    @Inject(
        method = "handleTeleportEntity",
        at = @At(value = "INVOKE", target = VEYRA_SAME_THREAD, shift = At.Shift.AFTER)
    )
    private void veyra$teleportBreaksRings(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        WearerJumps.entityTeleported(packet);
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void veyra$appearBreaksRings(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        WearerJumps.entityAppeared(packet.getId());
    }
}
//?} else {
/*import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.s2c.play.AddPlayerS2CPacket;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerMoveS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import gg.veyra.client.cosmetics.moments.MomentChannel;
import gg.veyra.client.cosmetics.moments.Moments;
import gg.veyra.client.cosmetics.render.WearerJumps;
import gg.veyra.client.emoji.EmojiRegistry;
import gg.veyra.client.network.p2p.P2PSessionManager;
import gg.veyra.client.serverapi.VeyraServerApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class MixinClientPacketListener {
    @ModifyVariable(method = "sendPacket", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Packet veyra$emojiChat(Packet packet) {
        if (packet instanceof ChatMessageC2SPacket chat) {
            String message = chat.getMessage();
            String converted = message.startsWith("/") ? EmojiRegistry.commandToShortcodes(message) : EmojiRegistry.toShortcodes(message);
            if (!converted.equals(message)) {
                return new ChatMessageC2SPacket(converted);
            }
        }
        return packet;
    }

    @Inject(method = "closeWorld", at = @At("HEAD"))
    private void veyra$onDisconnect(CallbackInfo ci) {
        P2PSessionManager.onClientDisconnected();
        VeyraServerApi.reset();
        MomentChannel.reset();
    }

    @Inject(
        method = "handleCustomPayload",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        )
    )
    private void veyra$oneClientServerApi(CustomPayloadS2CPacket packet, CallbackInfo ci) {
        VeyraServerApi.onLegacyPayload(packet.getChannel(), packet.getData());
        MomentChannel.onLegacyPayload(packet.getChannel(), packet.getData());
    }

    @Inject(
        method = "handlePlayerRespawn",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        )
    )
    private void veyra$respawnMoment(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        Moments.onRespawnPacket();
    }

    @Inject(method = "handlePlayerRespawn", at = @At("TAIL"))
    private void veyra$respawnBreaksRings(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        WearerJumps.localRespawned();
    }

    @Inject(
        method = "handlePlayerMove",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        )
    )
    private void veyra$positionSyncStarts(PlayerMoveS2CPacket packet, CallbackInfo ci) {
        WearerJumps.localSyncStarted();
    }

    @Inject(method = "handlePlayerMove", at = @At("TAIL"))
    private void veyra$positionSyncBreaksRings(PlayerMoveS2CPacket packet, CallbackInfo ci) {
        WearerJumps.localSyncEnded();
    }

    @Inject(
        method = "handleEntityTeleport",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        )
    )
    private void veyra$teleportBreaksRings(EntityTeleportS2CPacket packet, CallbackInfo ci) {
        WearerJumps.entityTeleported(packet);
    }

    @Inject(method = "handleAddPlayer", at = @At("TAIL"))
    private void veyra$appearBreaksRings(AddPlayerS2CPacket packet, CallbackInfo ci) {
        WearerJumps.entityAppeared(packet.getId());
    }
}
*///?}
