package dev.hlmv.core.writer

import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Texture

class MdlDocument(
    val model: MdlModel,
    val raw: ByteArray,
    var displayName: String
) {
    var texturesModified: Boolean = false
    var geometryModified: Boolean = false

    val hasInternalTextures: Boolean get() = model.textures.isNotEmpty()

    fun buildBytes(): ByteArray {
        val out = raw.copyOf()
        bakeHeader(out)
        bakeBones(out)
        bakeBoneControllers(out)
        bakeHitboxes(out)
        bakeAttachments(out)
        bakeTextures(out)
        return out
    }

    fun replaceTexture(index: Int, palette: IntArray, pixels: ByteArray, newFlags: Int): Boolean {
        val tex = model.textures.getOrNull(index) ?: return false
        if (palette.size < 256) return false
        if (pixels.size != tex.width * tex.height) return false
        if (tex.dataOffset < 0 || tex.dataOffset.toLong() + pixels.size + 768 > raw.size) return false
        tex.palette = palette.copyOf(256)
        tex.pixels = pixels.copyOf()
        tex.flags = newFlags
        texturesModified = true
        return true
    }

    fun replaceTexture(index: Int, quantized: dev.hlmv.core.texture.TextureQuantizer.Quantized): Boolean {
        val tex = model.textures.getOrNull(index) ?: return false
        var flags = tex.flags
        flags = if (quantized.hasAlpha) flags or Texture.FLAG_MASKED else flags and Texture.FLAG_MASKED.inv()
        return replaceTexture(index, quantized.palette, quantized.pixels, flags)
    }

    fun setTextureFlags(index: Int, flags: Int): Boolean {
        val tex = model.textures.getOrNull(index) ?: return false
        tex.flags = flags
        texturesModified = true
        return true
    }

    fun markGeometryModified() {
        geometryModified = true
    }

    private fun bakeHeader(out: ByteArray) {
        writeVec3(out, 76, model.header.eyePosition)
        writeVec3(out, 88, model.header.min)
        writeVec3(out, 100, model.header.max)
        writeVec3(out, 112, model.header.bbMin)
        writeVec3(out, 124, model.header.bbMax)
    }

    private fun bakeBones(out: ByteArray) {
        val base = model.header.boneIndex
        for (i in model.bones.indices) {
            val off = base + i * 112
            if (off + 112 > out.size) break
            val b = model.bones[i]
            writeI32(out, off + 36, b.flags)
            for (c in 0 until 6) {
                writeI32(out, off + 40 + c * 4, b.controller[c])
                writeF32(out, off + 64 + c * 4, b.value[c])
                writeF32(out, off + 88 + c * 4, b.scale[c])
            }
        }
    }

    private fun bakeBoneControllers(out: ByteArray) {
        val base = model.header.boneControllerIndex
        for (i in model.boneControllers.indices) {
            val off = base + i * 24
            if (off + 24 > out.size) break
            val c = model.boneControllers[i]
            writeI32(out, off, c.bone)
            writeI32(out, off + 4, c.type)
            writeF32(out, off + 8, c.start)
            writeF32(out, off + 12, c.end)
            writeI32(out, off + 16, c.rest)
            writeI32(out, off + 20, c.index)
        }
    }

    private fun bakeHitboxes(out: ByteArray) {
        val base = model.header.hitboxIndex
        for (i in model.hitboxes.indices) {
            val off = base + i * 32
            if (off + 32 > out.size) break
            val h = model.hitboxes[i]
            writeI32(out, off, h.bone)
            writeI32(out, off + 4, h.group)
            writeVec3(out, off + 8, h.bbMin)
            writeVec3(out, off + 20, h.bbMax)
        }
    }

    private fun bakeAttachments(out: ByteArray) {
        val base = model.header.attachmentIndex
        for (i in model.attachments.indices) {
            val off = base + i * 88
            if (off + 88 > out.size) break
            val a = model.attachments[i]
            writeI32(out, off + 32, a.type)
            writeI32(out, off + 36, a.bone)
            writeVec3(out, off + 40, a.org)
            for (v in 0 until 3) {
                writeVec3(out, off + 52 + v * 12, a.vectors[v])
            }
        }
    }

    private fun bakeTextures(out: ByteArray) {
        val headerIndex = model.header.textureIndex
        for (i in model.textures.indices) {
            val tex = model.textures[i]
            val descOff = headerIndex + i * 80
            if (descOff + 80 <= out.size) {
                writeI32(out, descOff + 64, tex.flags)
            }
            val dataOff = tex.dataOffset
            val pixelCount = tex.width * tex.height
            if (dataOff < 0 || dataOff.toLong() + pixelCount + 768 > out.size) continue
            if (tex.pixels.size != pixelCount) continue
            System.arraycopy(tex.pixels, 0, out, dataOff, pixelCount)
            val palOff = dataOff + pixelCount
            for (p in 0 until 256) {
                val c = tex.palette.getOrElse(p) { 0xFF000000.toInt() }
                out[palOff + p * 3] = ((c ushr 16) and 0xFF).toByte()
                out[palOff + p * 3 + 1] = ((c ushr 8) and 0xFF).toByte()
                out[palOff + p * 3 + 2] = (c and 0xFF).toByte()
            }
        }
    }

    fun validate(): List<String> {
        val problems = ArrayList<String>()
        val d = model
        if (d.header.boneIndex + d.bones.size * 112 > raw.size) problems.add("Bone table exceeds file")
        if (d.header.numBones != d.bones.size) problems.add("Bone count mismatch")
        if (d.header.numSeq != d.sequences.size) problems.add("Sequence count mismatch")
        if (d.header.numTextures != d.textures.size) problems.add("Texture count mismatch")
        if (d.header.numBodyParts != d.bodyParts.size) problems.add("Bodypart count mismatch")
        when (d.header.version) {
            10, 48 -> Unit
            else -> problems.add("Uncommon version ${d.header.version}")
        }
        for (bp in d.bodyParts) {
            for (sm in bp.models) {
                if (sm.vertexBones.size != sm.positions.size / 3) problems.add("Vertex bone table size mismatch in ${sm.name}")
                if (sm.normalBones.size != sm.normals.size / 3) problems.add("Normal bone table size mismatch in ${sm.name}")
                for (m in sm.meshes) {
                    if (m.corners.size % 3 != 0) problems.add("Corner count not divisible by 3 in ${sm.name}")
                    if (m.numTris != m.corners.size / 3) problems.add("Triangle count mismatch in ${sm.name} (${m.numTris} vs ${m.corners.size / 3})")
                }
            }
        }
        for (t in d.textures) {
            if (t.pixels.size != t.width * t.height) problems.add("Texture pixel size mismatch: ${t.name}")
            if (t.dataOffset.toLong() + t.pixels.size + 768 > raw.size) problems.add("Texture data exceeds file: ${t.name}")
        }
        return problems
    }

    companion object {
        private fun writeI32(out: ByteArray, off: Int, value: Int) {
            if (off < 0 || off + 4 > out.size) return
            out[off] = (value and 0xFF).toByte()
            out[off + 1] = ((value ushr 8) and 0xFF).toByte()
            out[off + 2] = ((value ushr 16) and 0xFF).toByte()
            out[off + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        private fun writeF32(out: ByteArray, off: Int, value: Float) {
            writeI32(out, off, value.toRawBits())
        }

        private fun writeVec3(out: ByteArray, off: Int, v: Vec3) {
            writeF32(out, off, v.x)
            writeF32(out, off + 4, v.y)
            writeF32(out, off + 8, v.z)
        }
    }
}
