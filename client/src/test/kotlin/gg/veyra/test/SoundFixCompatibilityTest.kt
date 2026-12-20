package gg.veyra.test

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodNode
import org.spongepowered.asm.mixin.injection.selectors.ElementNode
import org.spongepowered.asm.mixin.injection.selectors.TargetSelector
import org.spongepowered.asm.util.Annotations

class SoundFixCompatibilityTest {
    @Test
    fun `sound worker wakeup covers both SoundFix releases`() {
        // SoundFix is compile-only, so the normal mixin audit never sees this target.
        val path = "/gg/veyra/mixin/compat/soundfix/MixinSoundEngineExecutor.class"
        val mixin = ClassNode()
        requireNotNull(javaClass.getResourceAsStream(path)).use {
            ClassReader(it).accept(mixin, ClassReader.SKIP_CODE)
        }
        val hook = mixin.methods.single { it.name == "veyra\$unparkInsteadOfInterrupt" }
        val annotation = Annotations.getVisible(hook, WrapOperation::class.java)
        val methods = Annotations.getValue<List<String>>(annotation, "method")
        val selectors = methods.map { TargetSelector.parse(it, null).validate() }
        val owner = ClassNode().apply { name = "io/github/moehreag/soundfix/sounds/SoundEngineExecutor" }
        val matches = listOf("flush", "shutDown", "startUp", "run").filter { name ->
            val method = MethodNode(1, name, "()V", null, null)
            selectors.any { it.match(ElementNode.of(owner, method)).isMatch }
        }
        assertEquals(listOf("flush", "shutDown"), matches)
    }
}
*///?}
