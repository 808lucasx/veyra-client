package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.HexFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Contains public store metadata only. Account/source keys keep pricing contexts separate. */
internal class StoreDiskCache(private val directory: Path) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Snapshot(val schema: Int = 1, val key: String, val items: List<CosmeticStoreInfo>)

    private fun file(key: String): Path {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return directory.resolve(HexFormat.of().formatHex(hash) + ".json")
    }

    suspend fun read(key: String): List<CosmeticStoreInfo>? = withContext(Dispatchers.IO) {
        try {
            val path = file(key)
            if (!Files.isRegularFile(path) || Files.size(path) > 32L * 1024 * 1024) return@withContext null
            val snapshot = json.decodeFromString<Snapshot>(Files.readString(path))
            snapshot.items.takeIf { snapshot.schema == 1 && snapshot.key == key }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    suspend fun write(key: String, result: StorePageResults) = withContext(Dispatchers.IO) {
        if (result.partial) return@withContext
        var temporary: Path? = null
        try {
            Files.createDirectories(directory)
            temporary = Files.createTempFile(directory, "catalogue-", ".tmp")
            Files.writeString(temporary, json.encodeToString(Snapshot(key = key, items = result.items)))
            try {
                Files.move(temporary, file(key), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file(key), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (_: IOException) {
            // A read-only or full disk must not prevent use of the live catalogue.
        } catch (_: SerializationException) {
            // Invalid metadata must not replace the previous complete snapshot.
        } finally {
            temporary?.let { runCatching { Files.deleteIfExists(it) } }
        }
    }
}
