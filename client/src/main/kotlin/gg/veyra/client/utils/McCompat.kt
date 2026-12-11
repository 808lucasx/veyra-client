package gg.veyra.client.utils

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.core.Holder
import net.minecraft.sounds.SoundEvent

/** A UI sound; 26.4 takes sound holders only. */
fun uiSound(event: SoundEvent, pitch: Float, volume: Float): SimpleSoundInstance =
    //? if >= 26.4 {
    /*SimpleSoundInstance.forUI(Holder.direct(event), pitch, volume)
    *///?} else {
    SimpleSoundInstance.forUI(event, pitch, volume)
    //?}

fun uiSound(event: Holder<SoundEvent>, pitch: Float, volume: Float): SimpleSoundInstance = uiSound(event.value(), pitch, volume)

/** Whether the game's symlink rules forbid [link] (26.4 reports this by throwing). */
fun symlinkForbidden(validator: net.minecraft.world.level.validation.DirectoryValidator, link: java.nio.file.Path): Boolean =
    //? if >= 26.4 {
    /*try {
        validator.validateAndResolveLink(link)
        false
    } catch (_: net.minecraft.world.level.validation.ContentValidationException) {
        true
    }
    *///?} else {
    validator.validateSymlink(link).isNotEmpty()
    //?}

/** `AbstractWidget.visible`, which 26.4 made protected. */
var net.minecraft.client.gui.components.AbstractWidget.shown: Boolean
    //? if >= 26.4 {
    /*get() = isVisible
    set(value) { isVisible = value }
    *///?} else {
    get() = visible
    set(value) { visible = value }
    //?}

/** The cursor in window pixels, like `MouseHandler.xpos()` (private since 26.4). */
fun rawMouseX(): Double {
    val mc = Minecraft.getInstance()
    //? if >= 26.4 {
    /*val window = mc.window
    return mc.mouseHandler.getScaledXPos(window) * window.screenWidth / window.guiScaledWidth.coerceAtLeast(1)
    *///?} else {
    return mc.mouseHandler.xpos()
    //?}
}

fun rawMouseY(): Double {
    val mc = Minecraft.getInstance()
    //? if >= 26.4 {
    /*val window = mc.window
    return mc.mouseHandler.getScaledYPos(window) * window.screenHeight / window.guiScaledHeight.coerceAtLeast(1)
    *///?} else {
    return mc.mouseHandler.ypos()
    //?}
}

/** The tooltip's main text; 26.4 tooltips hold a list of lines. */
fun tooltipMessage(tooltip: net.minecraft.client.gui.components.Tooltip): net.minecraft.network.chat.Component =
    //? if >= 26.4 {
    /*(tooltip as gg.veyra.mixin.client.access.TooltipAccessor).`veyra$messages`().firstOrNull() ?: net.minecraft.network.chat.Component.empty()
    *///?} else {
    (tooltip as gg.veyra.mixin.client.access.TooltipAccessor).`veyra$message`()
    //?}
//?}
