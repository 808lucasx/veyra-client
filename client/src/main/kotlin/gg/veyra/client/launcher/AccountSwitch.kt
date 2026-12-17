package gg.veyra.client.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
//? if > 1.8.9 {
import com.mojang.authlib.minecraft.UserApiService
//? if >= 26.3 {
import com.mojang.authlib.services.FriendsService
import com.mojang.authlib.services.MinecraftServicesDiscoveryService
//? if >= 26.4
//import net.minecraft.SharedConstants
import com.mojang.authlib.services.ProfileResult
//?} else {
/*import com.mojang.authlib.yggdrasil.ProfileResult
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService
*///?}
//? if = 26.2 {
/*import com.mojang.authlib.yggdrasil.FriendsService
*///?}
import net.minecraft.client.Minecraft
import net.minecraft.client.User
//? if >= 26.2 {
import net.minecraft.client.gui.screens.social.PlayerSocialManager
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler
//?}
import net.minecraft.client.multiplayer.ProfileKeyPairManager
import net.minecraft.client.multiplayer.chat.report.AbuseReportSender
import net.minecraft.client.telemetry.ClientTelemetryManager
import gg.veyra.mixin.client.access.PlayerSocialManagerAccessor
import gg.veyra.mixin.client.access.ReportingContextAccessor
import java.util.Optional
//?} else {
/*import com.mojang.authlib.GameProfile
import com.mojang.util.UUIDTypeAdapter
import net.minecraft.client.Minecraft
import net.minecraft.client.Session
*///?}
import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.client.cosmetics.LocalAccountSkin
import gg.veyra.client.cosmetics.MojangSkinService
import gg.veyra.client.gui.lobbyshell.LobbyRealms
import gg.veyra.client.utils.ClientPlatform
//? if > 1.8.9
import gg.veyra.compat.AccountSwitchCompat
import gg.veyra.mixin.client.access.MinecraftAccessor
//? if > 1.8.9
import gg.veyra.mixin.client.access.UserAccessor
import java.util.UUID
import java.util.concurrent.CompletableFuture

//? if >= 26.3 {
private typealias AuthService = MinecraftServicesDiscoveryService
//?} elif > 1.8.9 {
/*private typealias AuthService = YggdrasilAuthenticationService
*///?}

object AccountSwitch {
    private val LOGGER = LogManager.getLogger("Veyra/Accounts")

    var revision by mutableIntStateOf(0)
        private set

    fun apply(account: LauncherAccountStore.StoredAccount): Boolean = runCatching {
        val newId = LauncherAccountStore.parseUuid(account.id) ?: error("bad account id ${account.id}")
        val microsoft = account.kind.equals("microsoft", ignoreCase = true)
        //? if > 1.8.9 {
        val profile = fetchProfile(newId)
        val auth = authService()
        val userApiService = createUserApiService(auth, account.accessToken, microsoft)
        val userProperties = fetchUserProperties(userApiService)
        //? if >= 26.2
        val friendsService = createFriendsService(auth, account.accessToken)

        val switched = ClientPlatform.runOnMainSync {
            val mc = Minecraft.getInstance()
            val user = mc.user
            val previousId = user.profileId
            mutateUser(user, account.username, newId, account.accessToken)
            if (previousId != newId) (user as UserAccessor).`veyra$setXuid`(Optional.empty())
            //? if < 1.21.10 {
            /*(user as UserAccessor).setType(if (microsoft) User.Type.MSA else User.Type.LEGACY)
            *///?}

            val accessor = mc as MinecraftAccessor
            accessor.`veyra$setUser`(user)
            accessor.`veyra$setProfileFuture`(CompletableFuture.completedFuture(profile))
            accessor.`veyra$setUserApiService`(userApiService)
            accessor.`veyra$setUserPropertiesFuture`(CompletableFuture.completedFuture(userProperties))
            accessor.`veyra$setProfileKeyPairManager`(keyPairManager(mc, user, userApiService, microsoft))
            (mc.playerSocialManager as PlayerSocialManagerAccessor).`veyra$setService`(userApiService)
            val reporting = mc.reportingContext as Any as ReportingContextAccessor
            reporting.`veyra$setSender`(AbuseReportSender.create(reporting.`veyra$getEnvironment`(), userApiService))
            if (previousId != newId && mc.level == null) {
                replaceTelemetry(mc, user, userApiService)
                //? if >= 26.2
                friendsService?.let { replaceFriends(mc, it, userApiService) }
            }
            LocalAccountSkin.onAccountSwitched(newId, profile?.profile())
            AccountSwitchCompat.notifySwitch(user.profileId, user.name, user.accessToken)
            previousId != newId
        }
        //?} else {
        /*val profile = fetchProfile(GameProfile(newId, account.username))
        val switched = ClientPlatform.runOnMainSync {
            val mc = Minecraft.getInstance()
            val previousId = mc.session.profile.id
            val accessor = mc as MinecraftAccessor
            accessor.`veyra$setSession`(
                Session(account.username, UUIDTypeAdapter.fromUUID(newId), account.accessToken, if (microsoft) "mojang" else "legacy"),
            )
            accessor.`veyra$getProfileProperties`().apply {
                clear()
                profile?.let { putAll(it.properties) }
            }
            LocalAccountSkin.onAccountSwitched(newId, profile)
            previousId != newId
        }
        *///?}
        if (switched) {
            MojangSkinService.clearLocalOverride()
            VeyraClient.refresh()
        }
        LobbyRealms.onAccountSwitched()
        Snapshot.withMutableSnapshot { revision++ }
        true
    }.getOrElse {
        LOGGER.error("Failed to switch account in-session", it)
        false
    }

    //? if > 1.8.9 {
    private fun mutateUser(user: User, name: String, uuid: UUID, accessToken: String) {
        val accessor = user as UserAccessor
        accessor.setName(name)
        accessor.setUuid(uuid)
        accessor.setAccessToken(accessToken)
    }

    private fun authService(): AuthService? = runCatching {
        //? if >= 26.3 {
        //~ if >= 26.4 'true)' -> 'true, SharedConstants.getCurrentVersion().id())'
        MinecraftServicesDiscoveryService.create(Minecraft.getInstance().proxy, true)
        //?} else {
        /*YggdrasilAuthenticationService(Minecraft.getInstance().proxy)
        *///?}
    }.onFailure {
        LOGGER.warn("Could not reach the Minecraft services for the switched account", it)
    }.getOrNull()

    private fun createUserApiService(auth: AuthService?, accessToken: String, microsoft: Boolean): UserApiService {
        if (!microsoft || auth == null) return UserApiService.OFFLINE
        return runCatching {
            auth.createUserApiService(accessToken)
        }.onFailure {
            LOGGER.warn("Could not create the user API service for the switched account", it)
        }.getOrDefault(UserApiService.OFFLINE)
    }

    private fun fetchUserProperties(service: UserApiService): UserApiService.UserProperties = runCatching {
        service.fetchProperties()
    }.onFailure {
        LOGGER.warn("Could not fetch the user properties for the switched account", it)
    }.getOrDefault(UserApiService.OFFLINE_PROPERTIES)

    private fun replaceTelemetry(mc: Minecraft, user: User, userApiService: UserApiService) {
        val previous = mc.telemetryManager
        (mc as MinecraftAccessor).`veyra$setTelemetryManager`(ClientTelemetryManager(mc, userApiService, user))
        previous.close()
    }

    //? if >= 26.2 {
    private fun createFriendsService(auth: AuthService?, accessToken: String): FriendsService? = runCatching {
        auth?.createFriendsService(accessToken)
    }.onFailure {
        LOGGER.warn("Could not create the friends service for the switched account", it)
    }.getOrNull()

    private fun replaceFriends(mc: Minecraft, friendsService: FriendsService, userApiService: UserApiService) {
        val accessor = mc as MinecraftAccessor
        val previous = accessor.`veyra$getRemoteFriendListUpdateHandler`()
        //? if >= 26.3
        mc.playerSocialManager.presenceHandler.sendOfflinePresence()
        previous.close()
        val handler = RemoteFriendListUpdateHandler(friendsService, mc)
        val social = PlayerSocialManager(mc, userApiService, friendsService, handler)
        accessor.`veyra$setRemoteFriendListUpdateHandler`(handler)
        accessor.`veyra$setPlayerSocialManager`(social)
        if (social.isFriendListEnabled) handler.start()
    }
    //?}

    private fun keyPairManager(
        mc: Minecraft,
        user: User,
        userApiService: UserApiService,
        microsoft: Boolean,
    ): ProfileKeyPairManager = if (microsoft) {
        ProfileKeyPairManager.create(userApiService, user, mc.gameDirectory.toPath())
    } else {
        ProfileKeyPairManager.EMPTY_KEY_MANAGER
    }

    private fun fetchProfile(id: UUID): ProfileResult? = runCatching {
        Minecraft.getInstance().
            //? if >= 1.21.10 {
            services().sessionService()
            //?} else {
            /*minecraftSessionService
            *///?}
            .fetchProfile(id, true)
    }.onFailure {
        LOGGER.warn("Could not fetch the game profile for {}", id, it)
    }.getOrNull()
    //?} else {
    /*private fun fetchProfile(profile: GameProfile): GameProfile? = runCatching {
        Minecraft.getInstance().sessionService.fillProfileProperties(profile, true)
    }.onFailure {
        LOGGER.warn("Could not fetch the game profile for {}", profile.id, it)
    }.getOrNull()
    *///?}
}
