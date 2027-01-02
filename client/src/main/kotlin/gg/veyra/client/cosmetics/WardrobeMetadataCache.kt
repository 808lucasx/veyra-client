package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticGroupResponse
import gg.veyra.client.network.http.responses.CosmeticList
import gg.veyra.client.network.http.responses.EmoteDefinition
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.HexFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Display metadata only: saved data never restores equipment, colours, or authentication. */
@Serializable
internal data class WardrobeMetadata(
    val catalogue: CosmeticList,
    val owned: List<CosmeticGroupResponse>,
    val emotes: List<EmoteDefinition>,
)

internal class WardrobeMetadataCache(private val directory: Path) {
    private val json = Json { ignoreUnknownKeys = true }
    @Serializable
    private class Snapshot(val schema: Int = 1, val key: String, val metadata: WardrobeMetadata)

    private fun file(key: String) = directory.resolve(
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))) + ".json",
    )

    suspend fun read(key: String): WardrobeMetadata? = withContext(Dispatchers.IO) {
        try {
            val path = file(key)
            if (!Files.isRegularFile(path) || Files.size(path) > 32L * 1024 * 1024) return@withContext null
            val snapshot = json.decodeFromString<Snapshot>(Files.readString(path))
            snapshot.metadata.takeIf { snapshot.schema == 1 && snapshot.key == key }
        } catch (_: IOException) { null } catch (_: SerializationException) { null }
    }

    suspend fun write(key: String, metadata: WardrobeMetadata): Unit = withContext(Dispatchers.IO) {
        var temporary: Path? = null
        try {
            Files.createDirectories(directory)
            temporary = Files.createTempFile(directory, "wardrobe-", ".tmp")
            Files.writeString(temporary, json.encodeToString(Snapshot(key = key, metadata = metadata)))
            try {
                Files.move(temporary, file(key), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file(key), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (_: IOException) {
            // Metadata caching is optional; the live wardrobe must remain usable.
        } catch (_: SerializationException) {
        } finally {
            temporary?.let { runCatching { Files.deleteIfExists(it) } }
        }
    }
}
