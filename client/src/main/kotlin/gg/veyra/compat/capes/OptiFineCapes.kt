package gg.veyra.compat.capes

import gg.veyra.libs.ktor.client.request.prepareGet
import gg.veyra.libs.ktor.client.statement.bodyAsChannel
import gg.veyra.libs.ktor.http.HttpStatusCode
import gg.veyra.libs.ktor.http.isSuccess
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import net.minecraft.resources.Identifier
import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.VeyraConstants
import gg.veyra.client.cosmetics.CapeResolver
import gg.veyra.client.cosmetics.assets.RemoteTextures
import gg.veyra.client.network.http.readLimited
import gg.veyra.client.utils.ClientPlatform
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO

/**
 * Shows OptiFine capes without OptiFine or Cera: OptiFine serves every cape as a public PNG at
 * s.optifine.net/capes/<name>.png (404 when the player has none), the same images OptiFine draws.
 */
internal object OptiFineCapes {
    private val logger = LogManager.getLogger("Veyra/OptiFineCapes")

    // OptiFine's cape server only answers plain http
    private const val CAPE_URL = "http://s.optifine.net/capes/"
    private const val MAX_BYTES = 1024L * 1024L
    private const val MAX_SIDE = 2048
    private const val MISSING_RETRY_MS = 10 * 60 * 1000L
    private const val FAILED_RETRY_MS = 60 * 1000L
    private const val MAX_CAPES = 256

    private sealed interface State {
        data object Loading : State
        class Missing(val retryAt: Long) : State
        class Ready(val texture: Identifier) : State {
            @Volatile var usedAt = System.currentTimeMillis()
        }
    }

    private val states = ConcurrentHashMap<String, State>()
    private val downloads = Semaphore(4)
    private val uploads = AtomicInteger()

    /** The cape texture for [name], or null while it loads or when the player has none. */
    fun capeFor(name: String): Identifier? {
        if (!VALID_NAME.matches(name)) return null
        val key = name.lowercase(Locale.ROOT)
        when (val state = states[key]) {
            is State.Ready -> return state.texture.also { state.usedAt = System.currentTimeMillis() }
            State.Loading -> return null
            is State.Missing -> if (System.currentTimeMillis() < state.retryAt) return null
            null -> Unit
        }
        if (states.put(key, State.Loading) == State.Loading) return null
        VeyraClient.SCOPE.launch { downloads.withPermit { fetch(key, name) } }
        return null
    }

    /** Drops [name]'s cape so the next lookup downloads it again (after changing it on optifine.net). */
    fun refresh(name: String) {
        val key = name.lowercase(Locale.ROOT)
        val old = states.remove(key)
        if (old is State.Ready) ClientPlatform.runOnMain { RemoteTextures.release(old.texture) }
        CapeResolver.invalidate()
    }

    private suspend fun fetch(key: String, name: String) {
        val state = try {
            val png = download(name)
            if (png == null) State.Missing(System.currentTimeMillis() + MISSING_RETRY_MS) else State.Ready(upload(key, png))
        } catch (e: Exception) {
            State.Missing(System.currentTimeMillis() + FAILED_RETRY_MS)
        }
        states[key] = state
        if (state is State.Ready) {
            evictOldest()
            CapeResolver.invalidate()
        }
    }

    // the cape server matches names case-sensitively
    private suspend fun download(name: String): ByteArray? =
        VeyraClient.HTTP.prepareGet(CAPE_URL + name + ".png").execute { response ->
            if (response.status == HttpStatusCode.NotFound) return@execute null
            if (!response.status.isSuccess()) error("OptiFine answered ${response.status}")
            response.bodyAsChannel().readLimited(MAX_BYTES) ?: error("cape is over $MAX_BYTES bytes")
        }

    /** OptiFine capes are 46x22 (or a multiple for HD); Minecraft wants them on a 64x32-shaped sheet. */
    private fun upload(key: String, png: ByteArray): Identifier {
        val image = ImageIO.read(ByteArrayInputStream(png)) ?: error("cape is not an image")
        require(image.width in 1..MAX_SIDE && image.height in 1..MAX_SIDE) { "cape is ${image.width}x${image.height}" }
        var width = 64
        var height = 32
        while (width < image.width || height < image.height) {
            width *= 2
            height *= 2
        }
        val rgba = ByteArray(width * height * 4)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val argb = image.getRGB(x, y)
                val at = (y * width + x) * 4
                rgba[at] = (argb ushr 16).toByte()
                rgba[at + 1] = (argb ushr 8).toByte()
                rgba[at + 2] = argb.toByte()
                rgba[at + 3] = (argb ushr 24).toByte()
            }
        }
        val id = Identifier.fromNamespaceAndPath(VeyraConstants.ID, "optifine_capes/${key}_${uploads.getAndIncrement()}")
        return RemoteTextures.registerPixels(id, width, height, rgba, keepOnReset = true)
    }

    private fun evictOldest() {
        val ready = states.entries.mapNotNull { (key, state) -> (state as? State.Ready)?.let { key to it } }
        if (ready.size <= MAX_CAPES) return
        val dropped = ready.sortedBy { it.second.usedAt }.take(ready.size - MAX_CAPES)
        for ((key, state) in dropped) states.remove(key, state)
        ClientPlatform.runOnMain { dropped.forEach { RemoteTextures.release(it.second.texture) } }
    }

    private val VALID_NAME = Regex("[A-Za-z0-9_]{1,16}")
}
