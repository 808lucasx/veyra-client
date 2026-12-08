package gg.veyra.client.cosmetics.capes

import gg.veyra.compat.capes.CeraCapeSource
import gg.veyra.compat.capes.CosmeticaCapeSource
import gg.veyra.compat.capes.MinecraftCapesSource
import gg.veyra.compat.capes.OtherCapeModsSource
import gg.veyra.compat.capes.WynntilsCapeSource

object CapeSources {
    private val sources: Array<CapeSource?> = arrayOfNulls<CapeSource>(CapeProvider.entries.size).also { table ->
        listOf(VeyraCapeSource, MojangCapeSource, CeraCapeSource, MinecraftCapesSource, CosmeticaCapeSource, OtherCapeModsSource, WynntilsCapeSource)
            .forEach { table[it.provider.ordinal] = it }
    }

    fun of(provider: CapeProvider): CapeSource? = sources[provider.ordinal]

    fun managed(provider: CapeProvider): ManagedCapeSource? = of(provider) as? ManagedCapeSource

    fun all(): List<CapeSource> = sources.filterNotNull()

    fun available(): List<CapeSource> = CapeOrder.order().mapNotNull { provider -> of(provider)?.takeIf { it.available() } }
}
