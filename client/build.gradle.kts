@file:Suppress("UnstableApiUsage")

import dev.kikugie.loomx.LoomCompatDependencyExtension
import dev.kikugie.loomx.LoomCompatProjectExtension
import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.ornithemc.ploceus.api.PloceusGradleExtensionApi

plugins {
    java
    id("dev.kikugie.loom-back-compat")
    id("net.fabricmc.fabric-loom-remap") version "1.19-SNAPSHOT" apply false
    id("ploceus") version "1.17.4" apply false
}

val stonecutter = extensions.getByName("stonecutter") as StonecutterBuildExtension
val loomx = extensions.getByType<LoomCompatProjectExtension>()
val mcVersion = stonecutter.current.version
val isOrnithe = mcVersion == "1.8.9"
val loader = if (isOrnithe) "ornithe" else "fabric"
val ploceus = if (isOrnithe) {
    pluginManager.apply("net.fabricmc.fabric-loom-remap")
    pluginManager.apply("ploceus")
    // Mojang's LWJGL 2 nightly cannot run on Java 25; dev runs use LegacyFabric's build like the launcher does
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.lwjgl.lwjgl") useVersion("2.9.4+legacyfabric.18")
        }
    }
    extensions.getByType<PloceusGradleExtensionApi>().apply { setIntermediaryGeneration(2) }
} else null

run {
    val (version, loader) = stonecutter.current.project.split("-", limit = 2)
    stonecutter.properties.tags(version, loader)
}

val modId = property("mod.id") as String
group = property("mod.group") as String
version = "${property("mod.version")}+$mcVersion"
base.archivesName = modId

repositories {
    if (isOrnithe) {
        exclusiveContent {
            forRepository { mavenCentral() }
            filter { includeGroup("org.lwjgl") }
        }
        exclusiveContent {
            forRepository { maven("https://maven.legacyfabric.net/") }
            filter { includeGroup("org.lwjgl.lwjgl") }
        }
    }
    mavenCentral()
    maven("https://maven.fabricmc.net/") { content { includeGroupAndSubgroups("net.fabricmc") } }
}

// Every target compiles with JDK 25; 1.21.x bytecode stays at Java 21 to match its runtime.
val javaRelease = if (isOrnithe || stonecutter.current.parsed >= "26.1") 25 else 21
java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}
tasks.withType<JavaCompile>().configureEach {
    options.release = javaRelease
    options.encoding = "UTF-8"
}

dependencies {
    "minecraft"("com.mojang:minecraft:$mcVersion")
    if (isOrnithe) {
        "mappings"(ploceus!!.layeredMappings {
            mappings("net.ornithemc:feather-gen2:$mcVersion+build.${property("feather_build")}:v2") { containsUnpick() }
            mappings(rootProject.file("mappings/feather-overrides.tiny"))
        })
    } else {
        dependencies.extensions.getByType<LoomCompatDependencyExtension>().applyMojangMappings()
    }
    annotationProcessor("io.github.llamalad7:mixinextras-common:${property("deps.mixin_extras")}")
    "modImplementation"("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
}

val loomExt = extensions.getByName<LoomGradleExtensionAPI>("loom")
loomExt.mixin { defaultRefmapName.set("mixins.$modId.refmap.json") }
loomExt.runs.configureEach {
    runDir(if (isOrnithe) "../../run/ornithe" else "../../run")
}

val resourceProps = mapOf(
    "mod_id" to modId,
    "mod_name" to property("mod.name"),
    "mod_version" to property("mod.version"),
    "mc_compat" to property("mod.mc_compat"),
    "java" to javaRelease,
)
tasks.withType<ProcessResources>().configureEach {
    val props = resourceProps
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

tasks.matching { it.name == "createMinecraftArtifacts" }.configureEach {
    dependsOn("stonecutterGenerate")
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    description = "Builds the mod jar and copies it to build/libs/<version>/"
    from(loomx.modJar.flatMap { it.archiveFile })
    into(rootProject.layout.buildDirectory.dir("libs/${project.property("mod.version")}"))
}
