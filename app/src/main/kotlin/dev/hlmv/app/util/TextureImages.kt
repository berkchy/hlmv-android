package dev.hlmv.app.util

import android.graphics.Bitmap
import dev.hlmv.core.model.Texture
import dev.hlmv.core.texture.TextureQuantizer

object TextureImages {
    fun bitmap(texture: Texture): Bitmap {
        val argb = TextureQuantizer.decode(texture)
        val bmp = Bitmap.createBitmap(texture.width, texture.height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(argb, 0, texture.width, 0, 0, texture.width, texture.height)
        return bmp
    }

    fun argbAtSize(bitmap: Bitmap, width: Int, height: Int): IntArray {
        val scaled = if (bitmap.width == width && bitmap.height == height) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        }
        val out = IntArray(width * height)
        scaled.getPixels(out, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()
        return out
    }
}
