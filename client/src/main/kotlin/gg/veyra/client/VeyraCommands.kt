package gg.veyra.client

import com.mojang.brigadier.Command
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import org.apache.logging.log4j.LogManager
import gg.veyra.VeyraConstants
import gg.veyra.client.network.p2p.P2PSessionManager
import gg.veyra.client.resourcepack.HostSharedPack
import gg.veyra.privacy.PrivacyConsent

//? if = 1.8.9 {
/*import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
*///?}

//? if >= 26.1 {
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
//?}

//? if < 26.1 && > 1.8.9 {
/*import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
*///?}

object VeyraCommands {
    private val LOGGER = LogManager.getLogger(VeyraConstants.NAME)

    //? if > 1.8.9 {
    internal typealias commands =
        //? if >= 26.1 {
        ClientCommands
        //?} else {
        /*ClientCommandManager
        *///?}
    //?} else {
    /*internal object commands {
        fun literal(name: String): LiteralArgumentBuilder<FabricClientCommandSource> = LiteralArgumentBuilder.literal(name)

        fun <T> argument(name: String, type: ArgumentType<T>): RequiredArgumentBuilder<FabricClientCommandSource, T> =
            RequiredArgumentBuilder.argument(name, type)
    }
    *///?}

    fun register() {
        //? if fabric || ornithe {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(buildFabricRoot())
        }
        //?}
    }

    //? if fabric || ornithe {
    private fun buildFabricRoot():
        LiteralArgumentBuilder
        <FabricClientCommandSource> {
        var root = commands.literal(VeyraConstants.ID)
            .then(commands.literal("refresh").executes { ctx ->
                if (!PrivacyConsent.allowsOnlineServices()) {
                    ctx.source.sendFeedback(
                        Component.literal("Online features are off, so there's nothing to refresh.")
                            .withStyle(ChatFormatting.RED),
                    )
                    return@executes Command.SINGLE_SUCCESS
                }
                VeyraClient.refresh()
                LOGGER.info("Veyra Client refresh triggered via command.")
                ctx.source.sendFeedback(
                    Component.literal("Veyra will refresh in the background.")
                        .withStyle(ChatFormatting.GREEN),
                )
                Command.SINGLE_SUCCESS
            })
            .then(commands.literal("version").executes { ctx ->
                ctx.source.sendFeedback(
                    Component.literal("Veyra Client version: ${VeyraConstants.VERSION}")
                        .withStyle(ChatFormatting.AQUA),
                )
                Command.SINGLE_SUCCESS
            })
            .then(commands.literal("sharepack").executes { ctx ->
                if (P2PSessionManager.currentSessionId == null) {
                    ctx.source.sendFeedback(
                        Component.literal("You're not hosting a Veyra world, so there's nobody to share a pack with.")
                            .withStyle(ChatFormatting.RED),
                    )
                } else {
                    HostSharedPack.enable()
                    ctx.source.sendFeedback(
                        Component.literal("Your equipped resource pack will be offered to everyone who joins.")
                            .withStyle(ChatFormatting.GREEN),
                    )
                }
                Command.SINGLE_SUCCESS
            })

        //? if >= 1.21.1 || = 1.8.9 {
        root = root.then(CosmeticCommands.build())
        root = root.then(ParticleCommands.build())
        if (VeyraConstants.IS_DEV_ENV) root = root.then(DevBundleCommands.build())
        //?}

        return root
    }
    //?}
}
