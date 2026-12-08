package gg.veyra.compat.capes

import net.minecraft.resources.Identifier
import org.apache.logging.log4j.LogManager
import gg.veyra.client.cosmetics.capes.CapeLook
import gg.veyra.client.cosmetics.capes.CapeProvider
import gg.veyra.client.cosmetics.capes.CapeSource
import gg.veyra.client.cosmetics.capes.CapeTarget
import gg.veyra.client.cosmetics.capes.CapeTier
import gg.veyra.compat.Mods
import gg.veyra.compat.Reflect
import gg.veyra.compat.ReflectiveHook
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.reflect.Field

internal object MinecraftCapesSource : CapeSource {
    private val hook = ReflectiveHook(LogManager.getLogger("Veyra/MinecraftCapes"))

    override val provider = CapeProvider.MINECRAFT_CAPES
    override val tier = CapeTier.SHOW_HIDE
    override val editUrl = "https://minecraftcapes.net"

    private class Access(val instances: Field, val location: MethodHandle, val visible: MethodHandle)

    private val access: Access? by lazy {
        if (!Mods.loaded("minecraftcapes")) return@lazy null
        hook.attempt("MinecraftCapes changed, so Veyra can't place its capes in your cape order", null) {
            val handler = Reflect.find("net.minecraftcapes.player.PlayerHandler") ?: error("MinecraftCapes has no player handler")
            val config = Reflect.find("net.minecraftcapes.config.MinecraftCapesConfig") ?: error("MinecraftCapes has no config")
            val lookup = MethodHandles.publicLookup()
            Access(
                instances = Reflect.declared(handler, "instances"),
                location = lookup.unreflect(handler.getMethod("getCapeLocation")),
                visible = lookup.unreflect(config.getMethod("isCapeVisible")),
            )
        }
    }

    override fun available(): Boolean = access != null && !hook.broken

    override fun capeFor(target: CapeTarget): CapeLook {
        if (target.below == provider) return CapeLook.Below
        val access = access ?: return CapeLook.None
        if (hook.broken) return CapeLook.None
        return hook.attempt("Could not read a MinecraftCapes cape", CapeLook.None) {
            if (!(access.visible.invoke() as Boolean)) return CapeLook.None
            val handler = (access.instances.get(null) as Map<*, *>)[target.id] ?: return CapeLook.None
            (access.location.invoke(handler) as Identifier?)?.let { CapeLook.Texture(it, raw = true) } ?: CapeLook.None
        }
    }
}
