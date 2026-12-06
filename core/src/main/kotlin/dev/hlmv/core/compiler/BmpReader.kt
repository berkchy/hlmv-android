package dev.hlmv.core.compiler

data class TextureImage(
    val width: Int,
    val height: Int,
    val argb: IntArray,
    val indexedPixels: ByteArray? = null,
    val indexedPalette: IntArray? = null
) {
    fun clamped(): TextureImage {
        val n = width * height
        return TextureImage(width.coerceAtLeast(1), height.coerceAtLeast(1), if (argb.size == n) argb else IntArray(n) { if (it < argb.size) argb[it] else 0xFF000000.toInt() })
    }
}

object BmpReader {
    fun parse(bytes: ByteArray): TextureImage? {
        if (bytes.size < 54 || bytes[0] != 'B'.code.toByte() || bytes[1] != 'M'.code.toByte()) return null
        val offset = u32(bytes, 10)
        val headerSize = u32(bytes, 14)
        val width = i32(bytes, 18)
        val signedHeight = i32(bytes, 22)
        val planes = u16(bytes, 26)
        val bpp = u16(bytes, 28)
        val compression = u32(bytes, 30)
        val height = kotlin.math.abs(signedHeight)
        val bottomUp = signedHeight > 0
        if (width <= 0 || height <= 0 || planes != 1 || compression != 0) return null
        val paletteCount = if (headerSize >= 40) u32(bytes, 46).let { if (it == 0 && bpp <= 8) 1 shl bpp else it } else 0
        val paletteSize = paletteCount * 4
        val paletteOffset = 14 + headerSize
        if (paletteOffset + paletteSize > bytes.size) return null
        val argb = IntArray(width * height)
        if (bpp == 8) {
            val rowSize = (width + 3) and 3.inv()
            val indexed = ByteArray(width * height)
            val palette = IntArray(256)
            for (i in 0 until 256) palette[i] = paletteColor(bytes, paletteOffset, i)
            palette[255] = 0
            for (y in 0 until height) {
                val sourceY = if (bottomUp) height - 1 - y else y
                val row = offset + sourceY * rowSize
                for (x in 0 until width) {
                    val idx = if (row + x < bytes.size) bytes[row + x].toInt() and 0xFF else 0
                    indexed[y * width + x] = idx.toByte()
                    argb[y * width + x] = palette[idx]
                }
            }
            return TextureImage(width, height, argb, indexed, palette)
        }
        if (bpp == 24 || bpp == 32) {
            val bytesPerPixel = bpp / 8
            val rowSize = ((bpp * width + 31) / 32) * 4
            for (y in 0 until height) {
                val sourceY = if (bottomUp) height - 1 - y else y
                val row = offset + sourceY * rowSize
                for (x in 0 until width) {
                    val p = row + x * bytesPerPixel
                    if (p + bytesPerPixel > bytes.size) continue
                    val b = bytes[p].toInt() and 0xFF
                    val g = bytes[p + 1].toInt() and 0xFF
                    val r = bytes[p + 2].toInt() and 0xFF
                    val a = if (bpp == 32) bytes[p + 3].toInt() and 0xFF else 255
                    argb[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return TextureImage(width, height, argb)
        }
        return null
    }

    private fun paletteColor(bytes: ByteArray, paletteOffset: Int, index: Int): Int {
        val p = paletteOffset + index * 4
        if (p + 3 >= bytes.size) return 0xFF000000.toInt()
        if (index == 255) return 0
        val b = bytes[p].toInt() and 0xFF
        val g = bytes[p + 1].toInt() and 0xFF
        val r = bytes[p + 2].toInt() and 0xFF
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
    }

    private fun u16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, o: Int): Int = u16(b, o) or (u16(b, o + 2) shl 16)
    private fun i32(b: ByteArray, o: Int): Int = u32(b, o)
}
