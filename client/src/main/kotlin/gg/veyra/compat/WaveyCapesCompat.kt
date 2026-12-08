package gg.veyra.compat

//? if > 1.8.9 {
import org.apache.logging.log4j.LogManager
import gg.veyra.VeyraConstants
import gg.veyra.client.cosmetics.access.PlayerCapeAccess
import gg.veyra.client.cosmetics.capes.CapeLook
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

internal object WaveyCapesCompat {
    private const val SUPPORT_MANAGER = "dev.tr7zw.waveycapes.support.SupportManager"
    private const val MOD_SUPPORT = "dev.tr7zw.waveycapes.support.ModSupport"
    private const val VANILLA_RENDERER = "dev.tr7zw.waveycapes.render.VanillaCapeRenderer"
    private const val PLAYER_WRAPPER = "dev.tr7zw.transition.mc.entitywrapper.PlayerWrapper"
    private const val PRIORITY = 1000

    private val hook = ReflectiveHook(LogManager.getLogger("Veyra/WaveyCapesCompat"))
    private var registered = false

    fun register() {
        if (registered || !Mods.loaded("waveycapes")) return
        hook.attempt("Could not hand Veyra capes to WaveyCapes", Unit) {
            val support = Class.forName(MOD_SUPPORT)
            val wrapper = Class.forName(PLAYER_WRAPPER)
            val handler = CapeSupport(
                wrapper = wrapper,
                entity = Reflect.method(wrapper, "getAvatar") ?: wrapper.getMethod("getEntity"),
                renderer = Class.forName(VANILLA_RENDERER).getConstructor().newInstance(),
            )
            val proxy = Proxy.newProxyInstance(support.classLoader, arrayOf(support), handler)
            @Suppress("UNCHECKED_CAST")
            val mods = Class.forName(SUPPORT_MANAGER).getField("mods").get(null) as MutableSet<Any>
            mods.add(proxy)
            registered = true
        }
    }

    private class CapeSupport(
        private val wrapper: Class<*>,
        private val entity: Method,
        private val renderer: Any,
    ) : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
            "shouldBeUsed" -> args?.firstOrNull()?.takeIf(wrapper::isInstance)?.let(::decidedByVeyra) ?: false
            "getRenderer" -> renderer
            "priority" -> PRIORITY
            "blockFeatureRenderer" -> false
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.firstOrNull()
            "toString" -> VeyraConstants.NAME
            else -> if (method.isDefault) InvocationHandler.invokeDefault(proxy, method, *args.orEmpty()) else null
        }

        private fun decidedByVeyra(player: Any): Boolean {
            if (hook.broken) return false
            return hook.attempt("WaveyCapes cape support failed; leaving capes to WaveyCapes", false) {
                val cache = (entity.invoke(player) as? PlayerCapeAccess)?.`veyra$capeCache`()
                cache != null && cache.resolved && cache.look !== CapeLook.Below
            }
        }
    }
}
//?}
