plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "26.3-fabric"

stonecutter parameters {
    constants {
        match(current.project.substringAfterLast("-"), "fabric", "ornithe")
    }
    replacements {
        // 1.21.11 renamed ResourceLocation to Identifier. 1.8.9 code spells its own
        // net.minecraft.resource.Identifier fully qualified so the reverse rename skips it.
        regex(eval(current.version, ">= 1.21.11")) {
            replace(
                """\bResourceLocation\b""", "Identifier",
                """(?<!net\.minecraft\.resource\.)\bIdentifier\b""", "ResourceLocation",
            )
        }
    }
}
