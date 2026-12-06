package dev.hlmv.core.texture

import dev.hlmv.core.model.Texture

object TextureQuantizer {
    class Quantized(
        val palette: IntArray,
        val pixels: ByteArray,
        val usedColors: Int,
        val hasAlpha: Boolean
    )

    fun decode(texture: Texture): IntArray {
        val out = IntArray(texture.width * texture.height)
        val transparent = texture.isMasked || texture.isAlpha
        for (i in out.indices) {
            val idx = texture.pixels[i].toInt() and 0xFF
            out[i] = if (transparent && idx == 255) 0 else texture.palette[idx]
        }
        return out
    }

    fun rgbaBytes(texture: Texture): ByteArray {
        val argb = decode(texture)
        val out = ByteArray(argb.size * 4)
        for (i in argb.indices) {
            val c = argb[i]
            out[i * 4] = ((c ushr 16) and 0xFF).toByte()
            out[i * 4 + 1] = ((c ushr 8) and 0xFF).toByte()
            out[i * 4 + 2] = (c and 0xFF).toByte()
            out[i * 4 + 3] = ((c ushr 24) and 0xFF).toByte()
        }
        return out
    }

    fun quantize(argb: IntArray, forceMasked: Boolean = false): Quantized {
        val hasAlpha = forceMasked || argb.any { ((it ushr 24) and 0xFF) < 128 }
        val maxColors = if (hasAlpha) 255 else 256

        val counts = HashMap<Int, Int>()
        for (c in argb) {
            if (((c ushr 24) and 0xFF) < 128) continue
            val rgb = c and 0xFFFFFF
            counts[rgb] = (counts[rgb] ?: 0) + 1
        }
        if (counts.isEmpty()) {
            val palette = IntArray(256) { 0xFF000000.toInt() }
            if (hasAlpha) palette[255] = 0
            return Quantized(palette, ByteArray(argb.size) { if (hasAlpha) 255.toByte() else 0 }, 1, hasAlpha)
        }

        val unique = counts.keys.toIntArray()
        val boxes = ArrayList<Box>()
        boxes.add(Box(unique, counts))
        while (boxes.size < maxColors) {
            var target = -1
            var bestScore = 0
            for (i in boxes.indices) {
                val b = boxes[i]
                if (b.colors.size < 2) continue
                val score = b.rangeScore()
                if (score > bestScore) {
                    bestScore = score
                    target = i
                }
            }
            if (target < 0 || bestScore <= 0) break
            val b = boxes.removeAt(target)
            val split = b.split()
            if (split == null) {
                boxes.add(b)
                break
            }
            boxes.add(split.first)
            boxes.add(split.second)
        }

        val palette = IntArray(256) { 0xFF000000.toInt() }
        val colorCount = boxes.size.coerceAtMost(maxColors)
        for (i in 0 until colorCount) {
            palette[i] = 0xFF000000.toInt() or boxes[i].averageColor()
        }
        if (hasAlpha) palette[255] = 0

        val cache = HashMap<Int, Int>()
        val pixels = ByteArray(argb.size)
        for (i in argb.indices) {
            val c = argb[i]
            val alpha = (c ushr 24) and 0xFF
            if (alpha < 128) {
                pixels[i] = if (hasAlpha) 255.toByte() else nearest(c and 0xFFFFFF, palette, colorCount).toByte()
                continue
            }
            val rgb = c and 0xFFFFFF
            val idx = cache.getOrPut(rgb) { nearest(rgb, palette, colorCount) }
            pixels[i] = idx.toByte()
        }
        return Quantized(palette, pixels, colorCount, hasAlpha)
    }

    private fun nearest(rgb: Int, palette: IntArray, count: Int): Int {
        val r = (rgb ushr 16) and 0xFF
        val g = (rgb ushr 8) and 0xFF
        val b = rgb and 0xFF
        var best = 0
        var bestDist = Int.MAX_VALUE
        for (i in 0 until count) {
            val c = palette[i]
            val dr = r - ((c ushr 16) and 0xFF)
            val dg = g - ((c ushr 8) and 0xFF)
            val db = b - (c and 0xFF)
            val d = dr * dr + dg * dg + db * db
            if (d < bestDist) {
                bestDist = d
                best = i
                if (d == 0) break
            }
        }
        return best
    }

    private class Box(val colors: IntArray, private val counts: HashMap<Int, Int>) {
        fun rangeScore(): Int {
            if (colors.size < 2) return 0
            var rmin = 255; var rmax = 0
            var gmin = 255; var gmax = 0
            var bmin = 255; var bmax = 0
            for (c in colors) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                if (r < rmin) rmin = r
                if (r > rmax) rmax = r
                if (g < gmin) gmin = g
                if (g > gmax) gmax = g
                if (b < bmin) bmin = b
                if (b > bmax) bmax = b
            }
            return maxOf(rmax - rmin, gmax - gmin, bmax - bmin)
        }

        fun averageColor(): Int {
            var rsum = 0L
            var gsum = 0L
            var bsum = 0L
            var total = 0L
            for (c in colors) {
                val w = (counts[c] ?: 1).toLong()
                rsum += ((c ushr 16) and 0xFF) * w
                gsum += ((c ushr 8) and 0xFF) * w
                bsum += (c and 0xFF) * w
                total += w
            }
            if (total == 0L) return 0
            val r = (rsum / total).toInt()
            val g = (gsum / total).toInt()
            val b = (bsum / total).toInt()
            return (r shl 16) or (g shl 8) or b
        }

        fun split(): Pair<Box, Box>? {
            if (colors.size < 2) return null
            var rmin = 255; var rmax = 0
            var gmin = 255; var gmax = 0
            var bmin = 255; var bmax = 0
            for (c in colors) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                if (r < rmin) rmin = r
                if (r > rmax) rmax = r
                if (g < gmin) gmin = g
                if (g > gmax) gmax = g
                if (b < bmin) bmin = b
                if (b > bmax) bmax = b
            }
            val rr = rmax - rmin
            val gr = gmax - gmin
            val br = bmax - bmin
            val axis = when {
                rr >= gr && rr >= br -> 0
                gr >= rr && gr >= br -> 1
                else -> 2
            }
            if (maxOf(rr, gr, br) == 0) return null
            val sorted = colors.sortedWith(compareBy { c ->
                when (axis) {
                    0 -> (c ushr 16) and 0xFF
                    1 -> (c ushr 8) and 0xFF
                    else -> c and 0xFF
                }
            })
            var total = 0L
            for (c in sorted) total += (counts[c] ?: 1).toLong()
            var acc = 0L
            var splitAt = 1
            for (i in sorted.indices) {
                acc += (counts[sorted[i]] ?: 1).toLong()
                if (acc * 2 >= total) {
                    splitAt = (i + 1).coerceIn(1, sorted.size - 1)
                    break
                }
            }
            val left = sorted.subList(0, splitAt).toIntArray()
            val right = sorted.subList(splitAt, sorted.size).toIntArray()
            if (left.isEmpty() || right.isEmpty()) return null
            return Pair(Box(left, counts), Box(right, counts))
        }
    }
}
