package gg.veyra.client.cosmetics

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Check dimensions with the same decoder that will allocate the raster. */
internal fun readCosmeticImage(file: File, width: Int? = null, height: Int? = null): BufferedImage? =
    ImageIO.createImageInputStream(file)?.use { input ->
        val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return@use null
        try {
            reader.setInput(input, true, true)
            val w = reader.getWidth(0)
            val h = reader.getHeight(0)
            if (w !in 1..16384 || h !in 1..16384 || w.toLong() * h > 16777216L) return@use null
            if (width != null && width != w || height != null && height != h) return@use null
            reader.read(0)
        } finally {
            reader.dispose()
        }
    }
