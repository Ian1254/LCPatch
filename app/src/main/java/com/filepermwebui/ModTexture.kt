package com.lcpatch

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class ModTexture(val name: String, val width: Int, val height: Int, val format: Int,
                               val pixelStart: Int, val pixelSize: Int) {
    val key: String get() {
        val m = atlas.matchEntire(name) ?: return name
        return "${m.groupValues[1]}/${m.groupValues[2]}"
    }
    val identity: String? get() = (identityAtlas.find(name) ?: portrait.find(name))?.groupValues?.get(1)

    companion object {
        private val atlas = Regex("""(sactx-\d+-\d+x\d+)-[^-]+-(.+)-[a-fA-F0-9]{8}""")
        private val portrait = Regex("""^(1\d{4})(?:_(?:normal|gacksung)|\d{2}$)""")
        private val identityAtlas = Regex("""^sactx-\d+-\d+x\d+-[^-]+-(1\d{4,5})_""")

        fun parse(bytes: ByteArray, mobile: Boolean = false, length: Int = bytes.size): ModTexture? {
            if (bytes.size < 96) return null
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val n = b.int
            if (n !in 1..320) return null
            val p = (n + 7) and -4
            if (p + 108 > bytes.size) return null
            val name = bytes.decodeToString(4, 4 + n)
            if (name.any { it.isISOControl() || it == '\uFFFD' }) return null
            if (mobile) {
                val w = b.getInt(p + 4)
                val h = b.getInt(p + 8)
                if (w !in 1..4096 || h !in 1..4096 || b.getInt(p + 88) != 0) return null
                return ModTexture(name, w, h, b.getInt(p + 20), 0, b.getInt(p + 100))
            }
            // PC Texture2D layout varies by engine generation. Accept only inline
            // payloads whose declared byte counts match a complete first mip.
            for ((widthAt, sizeAt) in listOf(8 to 84, 4 to 88, 8 to 92, 4 to 80)) {
                val w = b.getInt(p + widthAt)
                val h = b.getInt(p + widthAt + 4)
                if (w !in 1..4096 || h !in 1..4096 || w * h > 4194304) continue
                val format = b.getInt(p + widthAt + 16)
                val blocks = ((w + 3) / 4) * ((h + 3) / 4)
                val expected = when (format) {
                    4 -> w * h * 4
                    10 -> blocks * 8
                    12 -> blocks * 16
                    else -> continue
                }
                val size = b.getInt(p + sizeAt)
                val start = p + sizeAt + 4
                if (size == b.getInt(p + widthAt + 8) && size >= expected &&
                    size <= length - start && length - start - size in 12..24)
                    return ModTexture(name, w, h, format, start, expected)
            }
            return null
        }
    }

    fun rgba(bytes: ByteArray): ByteArray {
        if (format == 4) return bytes.copyOfRange(pixelStart, pixelStart + pixelSize)
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        input.position(pixelStart)
        val out = ByteArray(width * height * 4)
        val colors = IntArray(4)
        val alpha = IntArray(8)
        fun expand(c: Int): Int {
            val r = (c ushr 11) * 255 / 31
            val g = ((c ushr 5) and 63) * 255 / 63
            val b = (c and 31) * 255 / 31
            return r or (g shl 8) or (b shl 16)
        }
        fun mix(a: Int, b: Int, k: Int, d: Int): Int {
            var result = 0
            for (shift in 0..16 step 8) {
                val v = (((a ushr shift) and 255) * k + ((b ushr shift) and 255) * (d - k)) / d
                result = result or (v shl shift)
            }
            return result
        }
        for (y in 0 until height step 4) for (x in 0 until width step 4) {
            var alphas = 0L
            if (format == 12) {
                val block = input.long
                alpha[0] = block.toInt() and 255
                alpha[1] = (block.toInt() ushr 8) and 255
                val d = if (alpha[0] > alpha[1]) 7 else 5
                for (i in 1 until d) alpha[i + 1] = ((d - i) * alpha[0] + i * alpha[1]) / d
                if (d == 5) { alpha[6] = 0; alpha[7] = 255 }
                alphas = block ushr 16
            }
            val c0 = input.short.toInt() and 65535
            val c1 = input.short.toInt() and 65535
            val opaque = format == 12 || c0 > c1
            colors[0] = expand(c0)
            colors[1] = expand(c1)
            colors[2] = if (opaque) mix(colors[0], colors[1], 2, 3) else mix(colors[0], colors[1], 1, 2)
            colors[3] = if (opaque) mix(colors[0], colors[1], 1, 3) else 0
            val selectors = input.int
            for (j in 0..15) {
                val xx = x + j % 4
                val yy = y + j / 4
                if (xx >= width || yy >= height) continue
                val index = (selectors ushr (j * 2)) and 3
                val rgb = colors[index]
                val off = 4 * (yy * width + xx)
                out[off] = rgb.toByte()
                out[off+1] = (rgb ushr 8).toByte()
                out[off+2] = (rgb ushr 16).toByte()
                out[off+3] = when {
                    format == 12 -> alpha[(alphas ushr (3 * j)).toInt() and 7]
                    !opaque && index == 3 -> 0
                    else -> 255
                }.toByte()
            }
        }
        return out
    }
}
