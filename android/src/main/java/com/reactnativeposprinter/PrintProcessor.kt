package com.reactnativeposprinter

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.IOException

object PrintProcessor {

    // ESC/POS standard commands
    val ESC_INIT = byteArrayOf(27, 64)                // ESC @ - Initialize printer
    val ESC_ALIGN_LEFT = byteArrayOf(27, 97, 0)       // ESC a 0 - Left align
    val ESC_ALIGN_CENTER = byteArrayOf(27, 97, 1)     // ESC a 1 - Center align
    val ESC_ALIGN_RIGHT = byteArrayOf(27, 97, 2)      // ESC a 2 - Right align
    val ESC_LINE_SPACE_24 = byteArrayOf(27, 51, 24)   // ESC 3 24 - Set line spacing to 24 dots (graphics)
    val ESC_LINE_SPACE_30 = byteArrayOf(27, 51, 30)   // ESC 3 30 - Set line spacing to 30 dots (text)
    val PAPER_FEED = byteArrayOf(10, 10, 10, 10)      // Feed 4 lines
    val PAPER_CUT = byteArrayOf(29, 86, 66, 0)        // GS V 66 0 - Feed and cut

    /**
     * Converts a text string into ESC/POS bytes.
     */
    fun processText(text: String, alignment: Int = 0): ByteArray {
        val stream = ByteArrayOutputStream()
        try {
            stream.write(ESC_INIT)
            when (alignment) {
                1 -> stream.write(ESC_ALIGN_CENTER)
                2 -> stream.write(ESC_ALIGN_RIGHT)
                else -> stream.write(ESC_ALIGN_LEFT)
            }
            // Use standard ASCII/Unicode bytes
            stream.write(text.toByteArray(Charsets.US_ASCII))
            stream.write(byteArrayOf(10)) // Line feed
            stream.write(PAPER_FEED)
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return stream.toByteArray()
    }

    /**
     * Converts a Bitmap into a monochrome bit-packed ESC/POS raster print command stream.
     */
    fun processImage(bitmap: Bitmap, targetWidth: Int = 384): ByteArray {
        // Step 1: Scale bitmap to target width (preserving aspect ratio)
        val targetHeight = (bitmap.height * targetWidth) / bitmap.width
        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)

        // Step 2: Binarize image (convert color/gray to pure black/white dots)
        val width = scaledBitmap.width
        val height = scaledBitmap.height
        val pixels = IntArray(width * height)
        scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val binaryPixels = ByteArray(width * height)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val alpha = Color.alpha(pixel)
            
            if (alpha < 10) {
                binaryPixels[i] = 0 // Transparent is treated as white background
                continue
            }

            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            
            // Standard luminance conversion formula
            val gray = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            
            // Threshold logic: values below 128 are treated as black dots (1)
            binaryPixels[i] = if (gray < 128) 1 else 0
        }
        scaledBitmap.recycle()

        // Step 3: Pack bits (8 pixels per byte)
        val widthInBytes = (width + 7) / 8
        val paddedWidth = widthInBytes * 8
        val packedBytes = ByteArray(widthInBytes * height)
        
        var byteIndex = 0
        for (y in 0 until height) {
            for (x in 0 until paddedWidth step 8) {
                var value = 0
                for (bit in 0 until 8) {
                    val px = x + bit
                    val pixelVal = if (px < width) binaryPixels[y * width + px].toInt() else 0
                    value = value or (pixelVal shl (7 - bit))
                }
                packedBytes[byteIndex++] = value.toByte()
            }
        }

        // Step 4: Construct GS v 0 command block
        val stream = ByteArrayOutputStream()
        try {
            stream.write(ESC_INIT)
            stream.write(ESC_LINE_SPACE_24)
            stream.write(ESC_ALIGN_CENTER)
            
            // GS v 0 0 xL xH yL yH
            val widthL = (widthInBytes % 256).toByte()
            val widthH = (widthInBytes / 256).toByte()
            val heightL = (height % 256).toByte()
            val heightH = (height / 256).toByte()
            
            stream.write(byteArrayOf(29, 118, 48, 0, widthL, widthH, heightL, heightH))
            stream.write(packedBytes)
            stream.write(byteArrayOf(10)) // Line feed
            stream.write(ESC_LINE_SPACE_30)
            stream.write(PAPER_FEED)
        } catch (e: IOException) {
            e.printStackTrace()
        }
        
        return stream.toByteArray()
    }
}
