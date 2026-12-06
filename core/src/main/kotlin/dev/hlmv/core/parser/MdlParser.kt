package dev.hlmv.core.parser

import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.AnimEvent
import dev.hlmv.core.model.Attachment
import dev.hlmv.core.model.BodyPart
import dev.hlmv.core.model.Bone
import dev.hlmv.core.model.BoneController
import dev.hlmv.core.model.Hitbox
import dev.hlmv.core.model.MdlHeader
import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Mesh
import dev.hlmv.core.model.Pivot
import dev.hlmv.core.model.SeqGroup
import dev.hlmv.core.model.Sequence
import dev.hlmv.core.model.SubModel
import dev.hlmv.core.model.Texture
import dev.hlmv.core.model.TriCorner
import kotlin.math.abs

object MdlParser {
    private const val MAGIC = 0x54534449
    private const val HEADER_SIZE = 244
    private const val BONE_SIZE = 112
    private const val CONTROLLER_SIZE = 24
    private const val HITBOX_SIZE = 32
    private const val ATTACHMENT_SIZE = 88
    private const val SEQGROUP_SIZE = 104
    private const val SEQUENCE_SIZE = 176
    private const val EVENT_SIZE = 76
    private const val PIVOT_SIZE = 20
    private const val TEXTURE_SIZE = 80
    private const val BODYPART_SIZE = 76
    private const val SUBMODEL_SIZE = 112
    private const val MESH_SIZE = 20

    fun parse(data: ByteArray): MdlModel {
        val r = BinaryReader(data)
        if (data.size < HEADER_SIZE) {
            throw MdlFormatException("File too small: ${data.size} bytes")
        }
        val id = r.i32(0)
        if (id != MAGIC) {
            throw MdlFormatException("Not a GoldSrc model (id=0x${Integer.toHexString(id)})")
        }
        val version = r.i32(4)
        if (version < 10 || version > 48) {
            throw MdlFormatException("Unsupported model version $version")
        }
        val name = r.cString(8, 64)
        val length = r.i32(72)
        val eye = vec(r, 76)
        val min = vec(r, 88)
        val max = vec(r, 100)
        val bbMin = vec(r, 112)
        val bbMax = vec(r, 124)
        val flags = r.i32(136)

        var o = 140
        val numBones = count(r, o, "numbones"); o += 4
        val boneIndex = r.i32(o); o += 4
        val numBoneControllers = count(r, o, "numbonecontrollers"); o += 4
        val boneControllerIndex = r.i32(o); o += 4
        val numHitboxes = count(r, o, "numhitboxes"); o += 4
        val hitboxIndex = r.i32(o); o += 4
        val numSeq = count(r, o, "numseq"); o += 4
        val seqIndex = r.i32(o); o += 4
        val numSeqGroups = count(r, o, "numseqgroups"); o += 4
        val seqGroupIndex = r.i32(o); o += 4
        val numTextures = count(r, o, "numtextures"); o += 4
        val textureIndex = r.i32(o); o += 4
        val textureDataIndex = r.i32(o); o += 4
        val numSkinRef = count(r, o, "numskinref"); o += 4
        val numSkinFamilies = count(r, o, "numskinfamilies"); o += 4
        val skinIndex = r.i32(o); o += 4
        val numBodyParts = count(r, o, "numbodyparts"); o += 4
        val bodyPartIndex = r.i32(o); o += 4
        val numAttachments = count(r, o, "numattachments"); o += 4
        val attachmentIndex = r.i32(o); o += 4
        val soundTable = r.i32(o); o += 4
        val soundIndex = r.i32(o); o += 4
        val soundGroups = r.i32(o); o += 4
        val soundGroupIndex = r.i32(o); o += 4
        val numTransitions = count(r, o, "numtransitions"); o += 4
        val transitionIndex = r.i32(o)

        val header = MdlHeader(
            id, version, name, length, eye, min, max, bbMin, bbMax, flags,
            numBones, boneIndex, numBoneControllers, boneControllerIndex,
            numHitboxes, hitboxIndex, numSeq, seqIndex, numSeqGroups, seqGroupIndex,
            numTextures, textureIndex, textureDataIndex, numSkinRef, numSkinFamilies, skinIndex,
            numBodyParts, bodyPartIndex, numAttachments, attachmentIndex,
            soundTable, soundIndex, soundGroups, soundGroupIndex, numTransitions, transitionIndex
        )

        val bones = parseArray(r, numBones, boneIndex, BONE_SIZE, "bones") { off ->
            Bone(
                name = r.cString(off, 32),
                parent = r.i32(off + 32),
                flags = r.i32(off + 36),
                controller = IntArray(6) { r.i32(off + 40 + it * 4) },
                value = FloatArray(6) { r.f32(off + 64 + it * 4) },
                scale = FloatArray(6) { r.f32(off + 88 + it * 4) }
            )
        }

        val boneControllers = parseArray(r, numBoneControllers, boneControllerIndex, CONTROLLER_SIZE, "bonecontrollers") { off ->
            BoneController(
                bone = r.i32(off),
                type = r.i32(off + 4),
                start = r.f32(off + 8),
                end = r.f32(off + 12),
                rest = r.i32(off + 16),
                index = r.i32(off + 20)
            )
        }

        val hitboxes = parseArray(r, numHitboxes, hitboxIndex, HITBOX_SIZE, "hitboxes") { off ->
            Hitbox(
                bone = r.i32(off),
                group = r.i32(off + 4),
                bbMin = vec(r, off + 8),
                bbMax = vec(r, off + 20)
            )
        }

        val attachments = parseArray(r, numAttachments, attachmentIndex, ATTACHMENT_SIZE, "attachments") { off ->
            Attachment(
                name = r.cString(off, 32),
                type = r.i32(off + 32),
                bone = r.i32(off + 36),
                org = vec(r, off + 40),
                vectors = Array(3) { i -> vec(r, off + 52 + i * 12) }
            )
        }

        val seqGroups = parseArray(r, numSeqGroups, seqGroupIndex, SEQGROUP_SIZE, "seqgroups") { off ->
            SeqGroup(r.cString(off, 32), r.cString(off + 32, 64))
        }

        val sequences = parseArray(r, numSeq, seqIndex, SEQUENCE_SIZE, "sequences") { off ->
            val numEvents = count(r, off + 48, "sequence events")
            val eventIndex = r.i32(off + 52)
            val numPivots = count(r, off + 60, "sequence pivots")
            val pivotIndex = r.i32(off + 64)
            val events = parseArray(r, numEvents, eventIndex, EVENT_SIZE, "events") { e ->
                AnimEvent(
                    frame = r.i32(e),
                    event = r.i32(e + 4),
                    type = r.i32(e + 8),
                    options = r.cString(e + 12, 64)
                )
            }
            val pivots = parseArray(r, numPivots, pivotIndex, PIVOT_SIZE, "pivots") { p ->
                Pivot(vec(r, p), r.i32(p + 12), r.i32(p + 16))
            }
            Sequence(
                label = r.cString(off, 32),
                fps = r.f32(off + 32),
                flags = r.i32(off + 36),
                activity = r.i32(off + 40),
                actWeight = r.i32(off + 44),
                eventCount = numEvents,
                eventIndex = eventIndex,
                numFrames = count(r, off + 56, "sequence frames"),
                numPivots = numPivots,
                pivotIndex = pivotIndex,
                motionType = r.i32(off + 68),
                motionBone = r.i32(off + 72),
                linearMovement = vec(r, off + 76),
                autoMovePosIndex = r.i32(off + 88),
                autoMoveAngleIndex = r.i32(off + 92),
                bbMin = vec(r, off + 96),
                bbMax = vec(r, off + 108),
                numBlends = r.i32(off + 120).coerceAtLeast(1),
                animIndex = r.i32(off + 124),
                blendType = IntArray(2) { r.i32(off + 128 + it * 4) },
                blendStart = FloatArray(2) { r.f32(off + 136 + it * 4) },
                blendEnd = FloatArray(2) { r.f32(off + 144 + it * 4) },
                blendParent = r.i32(off + 152),
                seqGroup = r.i32(off + 156),
                entryNode = r.i32(off + 160),
                exitNode = r.i32(off + 164),
                nodeFlags = r.i32(off + 168),
                nextSeq = r.i32(off + 172),
                events = events,
                pivots = pivots
            )
        }

        val textures = parseArray(r, numTextures, textureIndex, TEXTURE_SIZE, "textures") { off ->
            val texName = r.cString(off, 64)
            val texFlags = r.i32(off + 64)
            val width = r.i32(off + 68)
            val height = r.i32(off + 72)
            val index = r.i32(off + 76)
            if (width <= 0 || height <= 0 || width > 8192 || height > 8192) {
                throw MdlFormatException("Invalid texture size ${width}x$height for $texName")
            }
            val pixelCount = width * height
            var dataOff = index
            if (dataOff < 0 || dataOff.toLong() + pixelCount + 768 > data.size) {
                val alt = textureDataIndex + index
                if (alt >= 0 && alt.toLong() + pixelCount + 768 <= data.size) {
                    dataOff = alt
                } else {
                    throw MdlFormatException("Texture data out of range for $texName")
                }
            }
            val palette = IntArray(256)
            val palOff = dataOff + pixelCount
            for (i in 0 until 256) {
                val rr = r.u8(palOff + i * 3)
                val gg = r.u8(palOff + i * 3 + 1)
                val bb = r.u8(palOff + i * 3 + 2)
                palette[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
            Texture(texName, texFlags, width, height, palette, r.bytes(dataOff, pixelCount), dataOff)
        }

        val skinRefs = IntArray(numSkinRef * numSkinFamilies)
        if (skinRefs.isNotEmpty()) {
            r.check(skinIndex, skinRefs.size * 2)
            for (i in skinRefs.indices) {
                skinRefs[i] = r.i16(skinIndex + i * 2)
            }
        }

        val bodyParts = parseArray(r, numBodyParts, bodyPartIndex, BODYPART_SIZE, "bodyparts") { off ->
            val bpName = r.cString(off, 64)
            val numModels = count(r, off + 64, "bodypart models")
            val base = r.i32(off + 68)
            val modelIndex = r.i32(off + 72)
            val models = parseArray(r, numModels, modelIndex, SUBMODEL_SIZE, "models") { smOff ->
                parseSubModel(r, smOff)
            }
            BodyPart(bpName, numModels, base, modelIndex, models)
        }

        return MdlModel(
            data, header, bones, boneControllers, hitboxes, attachments, seqGroups,
            sequences, textures, skinRefs, bodyParts
        )
    }

    private fun parseSubModel(r: BinaryReader, off: Int): SubModel {
        val modelName = r.cString(off, 64)
        val type = r.i32(off + 64)
        val radius = r.f32(off + 68)
        val numMesh = count(r, off + 72, "submodel meshes")
        val meshIndex = r.i32(off + 76)
        val numVerts = count(r, off + 80, "submodel vertices")
        val vertInfoIndex = r.i32(off + 84)
        val vertIndex = r.i32(off + 88)
        val numNorms = count(r, off + 92, "submodel normals")
        val normInfoIndex = r.i32(off + 96)
        val normIndex = r.i32(off + 100)

        val positions = FloatArray(numVerts * 3)
        if (positions.isNotEmpty()) {
            r.check(vertIndex, positions.size * 4)
            for (i in positions.indices) positions[i] = r.f32(vertIndex + i * 4)
        }
        val normals = FloatArray(numNorms * 3)
        if (normals.isNotEmpty()) {
            r.check(normIndex, normals.size * 4)
            for (i in normals.indices) normals[i] = r.f32(normIndex + i * 4)
        }
        val vertexBones = IntArray(numVerts)
        if (vertexBones.isNotEmpty()) {
            r.check(vertInfoIndex, numVerts)
            for (i in vertexBones.indices) vertexBones[i] = r.u8(vertInfoIndex + i)
        }
        val normalBones = IntArray(numNorms)
        if (normalBones.isNotEmpty()) {
            r.check(normInfoIndex, numNorms)
            for (i in normalBones.indices) normalBones[i] = r.u8(normInfoIndex + i)
        }

        val meshes = parseArray(r, numMesh, meshIndex, MESH_SIZE, "meshes") { mOff ->
            val numTris = count(r, mOff, "mesh triangles")
            val triIndex = r.i32(mOff + 4)
            val skinRef = r.i32(mOff + 8)
            val meshNumNorms = r.i32(mOff + 12)
            val meshNormIndex = r.i32(mOff + 16)
            val corners = parseTriangles(r, triIndex)
            Mesh(numTris, triIndex, skinRef, meshNumNorms, meshNormIndex, corners)
        }

        return SubModel(modelName, type, radius, meshes, positions, normals, vertexBones, normalBones)
    }

    private fun parseTriangles(r: BinaryReader, triIndex: Int): List<TriCorner> {
        val out = ArrayList<TriCorner>()
        var p = triIndex
        var commandCount = 0
        while (true) {
            val n = r.i16(p)
            p += 2
            if (n == 0) break
            if (++commandCount > 1_000_000) {
                throw MdlFormatException("Triangle command loop at $triIndex")
            }
            val count = abs(n)
            if (count < 3) {
                p += count * 8
                continue
            }
            val corners = ArrayList<TriCorner>(count)
            for (i in 0 until count) {
                corners.add(
                    TriCorner(
                        vertIndex = r.i16(p),
                        normIndex = r.i16(p + 2),
                        s = r.i16(p + 4),
                        t = r.i16(p + 6)
                    )
                )
                p += 8
            }
            if (n < 0) {
                var c0 = corners[0]
                var c1 = corners[1]
                for (i in 2 until count) {
                    val c2 = corners[i]
                    out.add(c0); out.add(c1); out.add(c2)
                    c1 = c2
                }
            } else {
                var c0 = corners[0]
                var c1 = corners[1]
                var odd = false
                for (i in 2 until count) {
                    val c2 = corners[i]
                    out.add(c0); out.add(c1); out.add(c2)
                    if (odd) c1 = c2 else c0 = c2
                    odd = !odd
                }
            }
        }
        return out
    }

    private fun vec(r: BinaryReader, offset: Int): Vec3 =
        Vec3(r.f32(offset), r.f32(offset + 4), r.f32(offset + 8))

    private fun count(r: BinaryReader, offset: Int, label: String): Int {
        val v = r.i32(offset)
        if (v < 0 || v > 10_000_000) {
            throw MdlFormatException("Invalid $label: $v")
        }
        return v
    }

    private inline fun <T> parseArray(
        r: BinaryReader,
        count: Int,
        index: Int,
        elementSize: Int,
        label: String,
        read: (Int) -> T
    ): List<T> {
        if (count == 0) return emptyList()
        if (count > 10_000_000) throw MdlFormatException("Invalid $label count: $count")
        r.check(index, count * elementSize)
        val list = ArrayList<T>(count)
        for (i in 0 until count) {
            list.add(read(index + i * elementSize))
        }
        return list
    }
}
