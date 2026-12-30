package com.example.media

import android.graphics.Bitmap
import java.io.OutputStream

/**
 * Compact, zero-dependency GIF89a encoder using a uniform 216-color web palette + LZW compression.
 * Keeps ClearRec APK tiny while producing valid looping animated GIFs from video frames.
 */
class AnimatedGifEncoder(private val output: OutputStream) {

    private var started = false
    private var width = 0
    private var height = 0
    private var delayCs = 10 // centiseconds (10 = 100ms = 10 fps)

    // 256-entry fixed palette: 216-color 6x6x6 cube + 40 grayscale shades
    private val palette: ByteArray = ByteArray(256 * 3).apply {
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    this[idx++] = (r * 51).toByte()
                    this[idx++] = (g * 51).toByte()
                    this[idx++] = (b * 51).toByte()
                }
            }
        }
        for (i in 0 until 40) {
            val v = ((i * 255) / 39).toByte()
            this[idx++] = v
            this[idx++] = v
            this[idx++] = v
        }
    }

    fun setFrameRate(fps: Int) {
        delayCs = (100 / fps.coerceIn(1, 30)).coerceAtLeast(3)
    }

    fun start(w: Int, h: Int) {
        width = w
        height = h
        output.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        output.write(0xF7) // Global Color Table flag (1), color res (7), sort (0), size (7 -> 256 colors)
        output.write(0)    // background color index
        output.write(0)    // pixel aspect ratio
        output.write(palette)

        // Netscape loop extension (infinite loop)
        output.write(0x21)
        output.write(0xFF)
        output.write(11)
        output.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        output.write(3)
        output.write(1)
        writeShort(0) // repeat forever
        output.write(0)
        started = true
    }

    fun addFrame(bitmap: Bitmap) {
        if (!started) start(bitmap.width, bitmap.height)
        val scaled = if (bitmap.width != width || bitmap.height != height) {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else {
            bitmap
        }

        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        val indices = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            // Fast map to 6x6x6 cube (0..215)
            val ri = (r * 5 + 127) / 255
            val gi = (g * 5 + 127) / 255
            val bi = (b * 5 + 127) / 255
            indices[i] = (ri * 36 + gi * 6 + bi).toByte()
        }
        if (scaled !== bitmap) scaled.recycle()

        // Graphic Control Extension
        output.write(0x21)
        output.write(0xF9)
        output.write(4)
        output.write(0x04) // disposal method: leave
        writeShort(delayCs)
        output.write(0)    // transparent color index
        output.write(0)

        // Image Descriptor
        output.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        output.write(0)

        // LZW compressed pixel stream (min code size = 8)
        encodeLzw(indices)
    }

    fun finish() {
        if (started) {
            output.write(0x3B) // GIF Trailer
            output.flush()
            started = false
        }
    }

    private fun writeShort(value: Int) {
        output.write(value and 0xFF)
        output.write((value shr 8) and 0xFF)
    }

    /**
     * Simple valid GIF LZW encoder using clear codes to avoid heavy hash tables.
     */
    private fun encodeLzw(data: ByteArray) {
        val initCodeSize = 8
        val clearCode = 1 shl initCodeSize // 256
        val eofCode = clearCode + 1        // 257
        val codeSize = initCodeSize + 1    // 9 bits (uncompressed-style safe LZW blocks)

        output.write(initCodeSize)
        val block = ByteArray(256)
        var blockLen = 0
        var curAccum = 0
        var curBits = 0

        fun flushBlock() {
            if (blockLen > 0) {
                output.write(blockLen)
                output.write(block, 0, blockLen)
                blockLen = 0
            }
        }

        fun emitCode(code: Int) {
            curAccum = curAccum or (code shl curBits)
            curBits += codeSize
            while (curBits >= 8) {
                block[blockLen++] = (curAccum and 0xFF).toByte()
                curAccum = curAccum ushr 8
                curBits -= 8
                if (blockLen >= 254) flushBlock()
            }
        }

        emitCode(clearCode)
        var emittedSinceClear = 0
        for (b in data) {
            emitCode(b.toInt() and 0xFF)
            emittedSinceClear++
            if (emittedSinceClear >= 200) {
                emitCode(clearCode)
                emittedSinceClear = 0
            }
        }
        emitCode(eofCode)
        if (curBits > 0) {
            block[blockLen++] = (curAccum and 0xFF).toByte()
        }
        flushBlock()
        output.write(0) // block terminator
    }
}
