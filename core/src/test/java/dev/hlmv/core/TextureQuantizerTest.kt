package dev.hlmv.core

import dev.hlmv.core.model.Texture
import dev.hlmv.core.texture.TextureQuantizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextureQuantizerTest {

    @Test
    fun singleOpaqueColorQuantizesToOnePaletteEntry() {
        val red = 0xFFFF0000.toInt()
        val q = TextureQuantizer.quantize(IntArray(4) { red })
        assertFalse(q.hasAlpha)
        assertEquals(1, q.usedColors)
        assertEquals(red, q.palette[q.pixels[0].toInt() and 0xFF])
        assertTrue(q.pixels.all { it == q.pixels[0] })
    }

    @Test
    fun transparentPixelUsesMaskedIndex255() {
        val argb = intArrayOf(0x00FF0000, 0xFFFF0000.toInt())
        val q = TextureQuantizer.quantize(argb)
        assertTrue(q.hasAlpha)
        assertEquals(255, q.pixels[0].toInt() and 0xFF)
        assertEquals(0xFFFF0000.toInt(), q.palette[q.pixels[1].toInt() and 0xFF])
    }

    @Test
    fun decodeMaskedTextureMapsIndex255ToTransparent() {
        val palette = IntArray(256) { 0xFF000000.toInt() }
        palette[3] = 0xFF112233.toInt()
        val texture = Texture(
            name = "test",
            flags = Texture.FLAG_MASKED,
            width = 2,
            height = 1,
            palette = palette,
            pixels = byteArrayOf(3, 255.toByte()),
            dataOffset = 0
        )
        val decoded = TextureQuantizer.decode(texture)
        assertEquals(0xFF112233.toInt(), decoded[0])
        assertEquals(0, decoded[1])
    }
}
