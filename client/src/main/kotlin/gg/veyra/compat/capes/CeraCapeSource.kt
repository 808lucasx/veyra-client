package gg.veyra.compat.capes

import com.mojang.authlib.exceptions.InvalidCredentialsException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.client.cosmetics.CapeResolver
import gg.veyra.client.cosmetics.MojangAuth
import gg.veyra.client.cosmetics.capes.CapeLook
import gg.veyra.client.cosmetics.capes.CapeProvider
import gg.veyra.client.cosmetics.capes.CapeSource
import gg.veyra.client.cosmetics.capes.CapeTarget
import gg.veyra.client.cosmetics.capes.CapeTier
import gg.veyra.client.utils.ClientPlatform
import gg.veyra.compat.Mods
import gg.veyra.compat.Reflect
import gg.veyra.compat.ReflectiveHook
import java.lang.reflect.Field
import java.math.BigInteger
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal object CeraCapeSource : CapeSource {
    private val hook = ReflectiveHook(LogManager.getLogger("Veyra/CeraCapes"))
    private val logger = LogManager.getLogger("Veyra/OptiFineEditor")

    private const val EDITOR_URL = "https://optifine.net/capeChange"
    private const val WATCH_MS = 15 * 60 * 1000L
    private const val FOCUS_POLL_MS = 500L
    private const val SETTLE_MS = 15 * 1000L
    private const val SERVER_ID_BITS = 128
    private const val SIGNED_OUT_MESSAGE = "Sign in with a Microsoft account to change your OptiFine cape."
    private const val REJECTED_MESSAGE = "Minecraft didn't accept this login. Restart your launcher or sign in with a Microsoft account."
    private const val UNREACHABLE_MESSAGE = "Couldn't reach Minecraft's servers."

    override val provider = CapeProvider.OPTIFINE
    override val tier = CapeTier.SHOW_HIDE
    override val editUrl = "https://optifine.net"

    private val opening = AtomicBoolean()
    private val random = SecureRandom()

    @Volatile
    private var watcher: Job? = null

    private class Access(
        val cosmetics: Any,
        val capes: MutableMap<*, *>,
        val loaded: Field,
        val location: Field,
        val config: Field,
        val enabled: Field,
    )

    private val access: Access? by lazy {
        if (!Mods.cera) return@lazy null
        hook.attempt("Cera's OptiFine capes changed, so Veyra can't place them in your cape order", null) {
            val cosmetics = Minecraft::class.java.getMethod("cera\$getOptifineCosmetics").invoke(Minecraft.getInstance())
            val cape = Reflect.find("dev.rdh.cera.modules.OptifineCosmetics\$Cape") ?: error("Cera has no cape class")
            val cera = Reflect.find("dev.rdh.cera.Cera") ?: error("Cera has no main class")
            val config = cera.getField("CONFIG")
            Access(
                cosmetics = cosmetics,
                capes = Reflect.declared(cosmetics.javaClass, "capes").get(cosmetics) as MutableMap<*, *>,
                loaded = Reflect.declared(cape, "loaded"),
                location = Reflect.declared(cape, "location"),
                config = config,
                enabled = config.type.getField("optifineCosmetics"),
            )
        }
    }

    // Without Cera, Veyra downloads OptiFine capes itself (OptiFineCapes)
    override fun available(): Boolean = true

    private fun ceraActive(): Boolean = access != null && !hook.broken

    override fun capeFor(target: CapeTarget): CapeLook {
        if (target.below == provider) return CapeLook.Below
        val name = target.name ?: return CapeLook.None
        val access = access?.takeIf { ceraActive() }
            ?: return OptiFineCapes.capeFor(name)?.let { CapeLook.Texture(it, raw = true) } ?: CapeLook.None
        return hook.attempt("Could not read a Cera OptiFine cape", CapeLook.None) {
            if (!access.enabled.getBoolean(access.config.get(null))) return CapeLook.None
            val cape = access.capes[name] ?: return CapeLook.None
            if (!access.loaded.getBoolean(cape)) return CapeLook.None
            (access.location.get(cape) as? Identifier)?.let { CapeLook.Texture(it, raw = true) } ?: CapeLook.None
        }
    }

    override suspend fun openEditor(): String? {
        if (!opening.compareAndSet(false, true)) return null
        try {
            return withContext(Dispatchers.IO) { startEditor() }
        } finally {
            opening.set(false)
        }
    }

    private fun startEditor(): String {
        val token = MojangAuth.accessToken() ?: return SIGNED_OUT_MESSAGE
        val user = Minecraft.getInstance().user
        val profileId: UUID? = user.profileId
        val id = profileId ?: return SIGNED_OUT_MESSAGE
        val name: String = user.name
        val serverId = BigInteger(SERVER_ID_BITS, random).toString(16)
        try {
            joinServer(id, token, serverId)
        } catch (e: InvalidCredentialsException) {
            logger.warn("Mojang rejected this session, so the OptiFine cape editor can't open", e)
            return REJECTED_MESSAGE
        } catch (e: Exception) {
            logger.warn("Could not start the OptiFine cape editor", e)
            return UNREACHABLE_MESSAGE
        }
        ClientPlatform.openUri("$EDITOR_URL?u=${id.toString().replace("-", "")}&n=$name&s=$serverId")
        refreshWhenBack(name)
        return "Opened optifine.net. Your cape updates when you come back."
    }

    private fun joinServer(id: UUID, token: String, serverId: String) {
        //? if >= 1.21.10 {
        Minecraft.getInstance().services().sessionService.joinServer(id, token, serverId)
        //?} elif > 1.8.9 {
        /*Minecraft.getInstance().minecraftSessionService.joinServer(id, token, serverId)
        *///?} else {
        /*val mc = Minecraft.getInstance()
        mc.sessionService.joinServer(mc.session.profile, token, serverId)
        *///?}
    }

    private fun refreshWhenBack(name: String) {
        watcher?.cancel()
        watcher = VeyraClient.SCOPE.launch {
            val deadline = System.currentTimeMillis() + WATCH_MS
            var focused = ClientPlatform.windowFocused()
            var settleAt = 0L
            while (System.currentTimeMillis() < deadline) {
                delay(FOCUS_POLL_MS)
                val nowFocused = ClientPlatform.windowFocused()
                val now = System.currentTimeMillis()
                if (nowFocused && !focused) {
                    settleAt = now + SETTLE_MS
                    ClientPlatform.runOnMain { reload(name) }
                } else if (settleAt in 1..now) {
                    settleAt = 0L
                    ClientPlatform.runOnMain { reload(name) }
                }
                focused = nowFocused
            }
        }
    }

    private fun reload(name: String) {
        val access = access?.takeIf { ceraActive() } ?: return OptiFineCapes.refresh(name)
        hook.attempt("Could not refresh your OptiFine cape in Cera", Unit) {
            val entries = access.capes.entries.iterator()
            while (entries.hasNext()) {
                val (key, cape) = entries.next()
                if (!(key as? String).equals(name, ignoreCase = true)) continue
                entries.remove()
                (access.location.get(cape) as? Identifier)?.let(::releaseTexture)
            }
        }
        Minecraft.getInstance().player?.let { player ->
            runCatching { Reflect.methodByArity(access.cosmetics.javaClass, "cape", 1).invoke(access.cosmetics, player) }
                .onFailure { logger.debug("Cera didn't start loading the new OptiFine cape right away", it) }
        }
        CapeResolver.invalidate()
    }

    private fun releaseTexture(location: Identifier) {
        //? if > 1.8.9 {
        Minecraft.getInstance().textureManager.release(location)
        //?} else {
        /*Minecraft.getInstance().textureManager.close(location)
        *///?}
    }
}
