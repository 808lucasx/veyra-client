package gg.veyra.client.cosmetics.render

/**
 * Lunar's capes that are drawn by a shader, named after it. The client has the shaders (tools/compile_capes.mjs), a
 * bundle names its one in `original/shader.txt` and brings the images it reads as `original/<sampler>.png`.
 */
enum class CapeShader(val width: Int, val height: Int, val input: Input, vararg val samplers: String) {
    TESTERPLUS_RAINBOW(176, 136, Input.TIME),
    LUNARPLUS_GLOW(660, 510, Input.GLOW, "LunarLogo"),
    STAFF_DEV(814, 629, Input.TIME, "LunarLogo"),
    STAFF_HOLOGRAPHIC(814, 629, Input.TIME, "LunarLogo"),
    STAFF_INFINITY(660, 510, Input.TIME),
    DEV_END_PORTAL(1716, 1326, Input.TIME, "EndPortal", "LunarLogo"),
    ENDPORTAL_BW(1716, 1326, Input.TIME, "EndPortal"),
    NORMAL_DEBUG(176, 136, Input.TIME),
    POSITION_DEBUG(176, 136, Input.TIME),
    SCREEN_DEBUG(176, 136, Input.TIME),
    LEAVES(176, 136, Input.BIOME, "Leaves"),
    ;

    /** What the shader is told about the moment or the wearer. */
    enum class Input { TIME, GLOW, BIOME }

    val id: String = "cape_" + name.lowercase()

    companion object {
        fun named(name: String): CapeShader? = entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }
}
