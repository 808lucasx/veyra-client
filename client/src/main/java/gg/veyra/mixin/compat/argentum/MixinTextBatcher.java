package gg.veyra.mixin.compat.argentum;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.veyra.client.VeyraBadge;
import gg.veyra.client.emoji.EmojiFont;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// Argentum tints every glyph with the text color; draw the badge and emoji untinted and without a shadow,
// matching the vanilla TextRenderer path
@Pseudo
@Mixin(targets = "dev.rdh.argentum.impl.render.gui.TextBatcher", remap = false)
public abstract class MixinTextBatcher {
    @Unique private boolean veyra$colorGlyph;
    @Unique private boolean veyra$untint;

    @ModifyArg(
        method = "layout",
        at = @At(value = "INVOKE", target = "Ldev/rdh/argentum/impl/render/gui/font/FontSet;glyph(IZ)Ldev/rdh/argentum/impl/render/gui/font/Glyph;"),
        index = 0,
        require = 0
    )
    private int veyra$trackGlyph(int codepoint) {
        veyra$colorGlyph = codepoint <= Character.MAX_VALUE
            && (codepoint == VeyraBadge.LEGACY_CHAR || EmojiFont.legacyIndex((char) codepoint) >= 0);
        veyra$untint = false;
        return codepoint;
    }

    @ModifyExpressionValue(
        method = "layout",
        at = @At(value = "INVOKE", target = "Ldev/rdh/argentum/impl/render/gui/font/Glyph;visible()Z"),
        require = 0
    )
    private boolean veyra$skipShadow(boolean visible, @Local(argsOnly = true, ordinal = 0) boolean shadow) {
        if (!veyra$colorGlyph) return visible;
        veyra$untint = !shadow;
        return visible && !shadow;
    }

    @ModifyArg(method = "layout", at = @At(value = "INVOKE", target = "Ldev/rdh/argentum/impl/render/gui/TextBatcher;decoration(FFFFLnet/minecraft/client/render/texture/TextureManager;Z)V"), index = 0, require = 0)
    private float veyra$tintDecoration(float x) {
        veyra$untint = false;
        return x;
    }

    @ModifyArg(method = "vertex", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/vertex/BufferBuilder;color(FFFF)Lnet/minecraft/client/render/vertex/BufferBuilder;", remap = true), index = 0, require = 0)
    private float veyra$red(float red) {
        return veyra$untint ? 1.0F : red;
    }

    @ModifyArg(method = "vertex", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/vertex/BufferBuilder;color(FFFF)Lnet/minecraft/client/render/vertex/BufferBuilder;", remap = true), index = 1, require = 0)
    private float veyra$green(float green) {
        return veyra$untint ? 1.0F : green;
    }

    @ModifyArg(method = "vertex", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/vertex/BufferBuilder;color(FFFF)Lnet/minecraft/client/render/vertex/BufferBuilder;", remap = true), index = 2, require = 0)
    private float veyra$blue(float blue) {
        return veyra$untint ? 1.0F : blue;
    }
}
*///?}
