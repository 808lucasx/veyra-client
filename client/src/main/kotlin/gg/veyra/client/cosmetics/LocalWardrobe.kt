package gg.veyra.client.cosmetics

import gg.veyra.VeyraConstants
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.network.http.responses.CosmeticDefinition
import org.apache.logging.log4j.LogManager
import java.nio.file.Files
import java.nio.file.Path

/** Only the development checker registers local definitions. Production always equips server IDs. */
internal object LocalWardrobe {
    private const val BASE = 1_900_000_000
    private const val MAX_ITEMS = 20_000
    private val hashPattern = Regex("[0-9a-f]{64}")
    private val root = Path.of(System.getProperty("user.home"), ".veyra", "wardrobe")

    val definitions by lazy {
        runCatching { readIndex(root.resolve("index.tsv")) }.getOrElse {
            LogManager.getLogger("Veyra/Wardrobe").warn("Ignoring invalid private wardrobe", it)
            emptyMap()
        }
    }

    internal fun readIndex(path: Path): Map<Int, CosmeticDefinition> {
        if (!Files.isRegularFile(path)) return emptyMap()
        require(Files.size(path) <= 8_000_000)
        val slots = BodySlot.equippableSlots.filterNot { it.namedByCatalogue || it == BodySlot.Nameplate }
            .associateBy { it.serializedName }
        val items = LinkedHashMap<Int, CosmeticDefinition>()
        Files.newBufferedReader(path).useLines { lines ->
            for (line in lines) {
                val fields = line.split('\t')
                require(fields.size == 4 && items.size < MAX_ITEMS)
                val (number, part, digest, name) = fields
                val id = BASE + number.toInt().also { require(it in 1..999_999) }
                val slot = slots.getValue(part)
                require(id !in items && hashPattern.matches(digest) && name.isNotBlank() && name.length <= 256)
                items[id] = CosmeticDefinition(
                    id, slot.cosmeticType(), "$name (Local)", hash = digest, allowedSlots = listOf(slot),
                )
            }
        }
        return items
    }

    fun contains(id: Int): Boolean = VeyraConstants.IS_DEV_ENV && id in (BASE + 1)..(BASE + 999_999) && id in definitions

    fun bytes(definition: CosmeticDefinition, limit: Long): ByteArray {
        require(definitions[definition.id] == definition)
        return read(definition.hash, ".zip", limit)
    }

    fun cover(id: Int): ByteArray = read(definitions.getValue(id).hash, ".png", 256 * 1024L)

    private fun read(hash: String, extension: String, limit: Long): ByteArray {
        val path = root.resolve(hash + extension)
        require(!Files.isSymbolicLink(path) && Files.size(path) in 1..limit)
        return Files.newInputStream(path).use { stream ->
            stream.readNBytes(limit.toInt() + 1).also { require(it.size <= limit) }
        }
    }
}
