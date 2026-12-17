package gg.veyra.client.utils

import gg.veyra.client.render.NativeImage
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.awt.image.DataBufferInt
import java.awt.image.SinglePixelPackedSampleModel

//? if >= 1.21.11 {
import com.mojang.blaze3d.systems.RenderSystem
//?}
//? if > 1.8.9 && < 26.4 {
import net.minecraft.client.renderer.texture.DynamicTexture
//?}
//? if = 1.8.9 {
/*import net.minecraft.client.render.platform.GlStateManager
import net.minecraft.client.render.texture.DynamicTexture
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import java.nio.IntBuffer
*///?}

fun BufferedImage.copyFrameInto(target: NativeImage, srcY: Int, buffer: IntArray? = null) {
    require(srcY >= 0 && target.width == width && srcY + target.height <= height) {
        "a ${target.width}x${target.height} frame at row $srcY does not fit this ${width}x$height image"
    }
    require(buffer == null || buffer.size >= target.width * target.height) {
        "the reused buffer cannot hold a ${target.width}x${target.height} frame"
    }
    val packed = packedArgb()
    val block = packed ?: (buffer ?: IntArray(target.width * target.height)).also { readArgb(srcY, target.height, it) }
    val start = if (packed != null) srcY * width else 0
    for (y in 0 until target.height) {
        for (x in 0 until target.width) {
            val argb = block[start + y * target.width + x]

            //? if >= 1.21.4
            target.setPixel(x, y, argb)
            //? if < 1.21.4
            //target.setPixelRGBA(x, y, argb.toAbgr())
        }
    }
}

/** Like getRGB for whole rows, without the color model's per-pixel detour for the layouts PNGs decode to. */
fun BufferedImage.readArgb(srcY: Int, rows: Int, into: IntArray) {
    packedArgb()?.let {
        it.copyInto(into, 0, srcY * width, (srcY + rows) * width)
        return
    }
    val bytes = (raster.dataBuffer as? DataBufferByte)?.data
    val alpha = type == BufferedImage.TYPE_4BYTE_ABGR
    if (bytes == null || raster.parent != null || !alpha && type != BufferedImage.TYPE_3BYTE_BGR) {
        getRGB(0, srcY, width, rows, into, 0, width)
        return
    }
    val stride = if (alpha) 4 else 3
    var at = srcY * width * stride
    for (i in 0 until rows * width) {
        val a = if (alpha) bytes[at].toInt() and 0xFF else 0xFF
        val color = at + stride - 3
        into[i] = (a shl 24) or ((bytes[color + 2].toInt() and 0xFF) shl 16) or
            ((bytes[color + 1].toInt() and 0xFF) shl 8) or (bytes[color].toInt() and 0xFF)
        at += stride
    }
}

//? if > 1.8.9 {
/** Uploads [image] into the top left corner, leaving the rest of the texture as it is. */
fun DynamicTexture.uploadCorner(image: NativeImage) {
    //? if >= 26.4 {
    /*image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture, 0, 0, 0, 0)
    *///?} elif >= 26.2 {
    RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image, 0, 0, 0, 0)
    //?} elif >= 1.21.11 {
    /*RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image, 0, 0, 0, 0, image.width, image.height, 0, 0)
    *///?} else {
    /*bind()
    image.upload(0, 0, 0, false)
    *///?}
}
//?} else {
/*private var cornerPixels: IntBuffer? = null

/** Uploads [width]x[height] ARGB [pixels] into the top left corner, leaving the rest of the texture as it is. */
fun DynamicTexture.uploadCorner(pixels: IntArray, width: Int, height: Int) {
    val size = width * height
    val buffer = cornerPixels?.takeIf { it.capacity() >= size } ?: BufferUtils.createIntBuffer(size).also { cornerPixels = it }
    buffer.clear()
    buffer.put(pixels, 0, size)
    buffer.flip()
    GlStateManager.bindTexture(glId)
    GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0)
    GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0)
    GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0)
    GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer)
}
*///?}

fun BufferedImage.toPackedArgb(): BufferedImage {
    if (packedArgb() != null || colorModel.pixelSize < Int.SIZE_BITS) return this
    val out = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    getRGB(0, 0, width, height, (out.raster.dataBuffer as DataBufferInt).data, 0, width)
    return out
}

private fun BufferedImage.packedArgb(): IntArray? {
    if (type != BufferedImage.TYPE_INT_ARGB || !colorModel.colorSpace.isCS_sRGB) return null
    val raster = raster
    if (raster.parent != null || raster.sampleModelTranslateX != 0 || raster.sampleModelTranslateY != 0) return null
    val model = raster.sampleModel as? SinglePixelPackedSampleModel ?: return null
    if (model.scanlineStride != width) return null
    val data = raster.dataBuffer as? DataBufferInt ?: return null
    if (data.numBanks != 1 || data.offset != 0) return null
    return data.data
}

private fun Int.toAbgr(): Int =
    (this and 0xFF00FF00.toInt()) or
        ((this and 0x00FF0000) ushr 16) or
        ((this and 0x000000FF) shl 16)
