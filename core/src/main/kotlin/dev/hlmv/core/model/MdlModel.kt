package dev.hlmv.core.model

import dev.hlmv.core.math.Vec3

class MdlHeader(
    val id: Int,
    val version: Int,
    val name: String,
    val length: Int,
    var eyePosition: Vec3,
    var min: Vec3,
    var max: Vec3,
    var bbMin: Vec3,
    var bbMax: Vec3,
    val flags: Int,
    val numBones: Int,
    val boneIndex: Int,
    val numBoneControllers: Int,
    val boneControllerIndex: Int,
    val numHitboxes: Int,
    val hitboxIndex: Int,
    val numSeq: Int,
    val seqIndex: Int,
    val numSeqGroups: Int,
    val seqGroupIndex: Int,
    val numTextures: Int,
    val textureIndex: Int,
    val textureDataIndex: Int,
    val numSkinRef: Int,
    val numSkinFamilies: Int,
    val skinIndex: Int,
    val numBodyParts: Int,
    val bodyPartIndex: Int,
    val numAttachments: Int,
    val attachmentIndex: Int,
    val soundTable: Int,
    val soundIndex: Int,
    val soundGroups: Int,
    val soundGroupIndex: Int,
    val numTransitions: Int,
    val transitionIndex: Int
)

class Bone(
    val name: String,
    val parent: Int,
    var flags: Int,
    val controller: IntArray,
    val value: FloatArray,
    val scale: FloatArray
)

class BoneController(
    val bone: Int,
    val type: Int,
    val start: Float,
    val end: Float,
    val rest: Int,
    val index: Int
)

class Hitbox(
    var bone: Int,
    var group: Int,
    var bbMin: Vec3,
    var bbMax: Vec3
)

class Attachment(
    val name: String,
    var type: Int,
    var bone: Int,
    var org: Vec3,
    val vectors: Array<Vec3>
)

class SeqGroup(
    val label: String,
    val name: String
)

class AnimEvent(
    val frame: Int,
    val event: Int,
    val type: Int,
    val options: String
)

class Pivot(
    val org: Vec3,
    val start: Int,
    val end: Int
)

class Sequence(
    val label: String,
    val fps: Float,
    val flags: Int,
    val activity: Int,
    val actWeight: Int,
    val eventCount: Int,
    val eventIndex: Int,
    val numFrames: Int,
    val numPivots: Int,
    val pivotIndex: Int,
    val motionType: Int,
    val motionBone: Int,
    val linearMovement: Vec3,
    val autoMovePosIndex: Int,
    val autoMoveAngleIndex: Int,
    val bbMin: Vec3,
    val bbMax: Vec3,
    val numBlends: Int,
    val animIndex: Int,
    val blendType: IntArray,
    val blendStart: FloatArray,
    val blendEnd: FloatArray,
    val blendParent: Int,
    val seqGroup: Int,
    val entryNode: Int,
    val exitNode: Int,
    val nodeFlags: Int,
    val nextSeq: Int,
    val events: List<AnimEvent>,
    val pivots: List<Pivot>
)

class Texture(
    val name: String,
    var flags: Int,
    val width: Int,
    val height: Int,
    var palette: IntArray,
    var pixels: ByteArray,
    val dataOffset: Int
) {
    val isMasked: Boolean get() = (flags and FLAG_MASKED) != 0
    val isFullbright: Boolean get() = (flags and FLAG_FULLBRIGHT) != 0
    val isChrome: Boolean get() = (flags and FLAG_CHROME) != 0
    val isAdditive: Boolean get() = (flags and FLAG_ADDITIVE) != 0
    val isAlpha: Boolean get() = (flags and FLAG_ALPHA) != 0
    val isNoMips: Boolean get() = (flags and FLAG_NOMIPS) != 0
    val isFlatShade: Boolean get() = (flags and FLAG_FLATSHADE) != 0

    fun argbAt(index: Int): Int {
        val p = pixels[index].toInt() and 0xFF
        return palette[p]
    }

    companion object {
        const val FLAG_FLATSHADE = 0x1
        const val FLAG_CHROME = 0x2
        const val FLAG_FULLBRIGHT = 0x4
        const val FLAG_NOMIPS = 0x8
        const val FLAG_ALPHA = 0x10
        const val FLAG_ADDITIVE = 0x20
        const val FLAG_MASKED = 0x40
    }
}

class TriCorner(
    val vertIndex: Int,
    val normIndex: Int,
    val s: Int,
    val t: Int
)

class Mesh(
    val numTris: Int,
    val triIndex: Int,
    val skinRef: Int,
    val numNorms: Int,
    val normIndex: Int,
    val corners: List<TriCorner>
) {
    val triangleCount: Int get() = corners.size / 3
}

class SubModel(
    val name: String,
    val type: Int,
    val radius: Float,
    val meshes: List<Mesh>,
    val positions: FloatArray,
    val normals: FloatArray,
    val vertexBones: IntArray,
    val normalBones: IntArray
)

class BodyPart(
    val name: String,
    val numModels: Int,
    val base: Int,
    val modelIndex: Int,
    val models: List<SubModel>
)

class MdlModel(
    val bytes: ByteArray,
    val header: MdlHeader,
    val bones: List<Bone>,
    val boneControllers: List<BoneController>,
    val hitboxes: List<Hitbox>,
    val attachments: List<Attachment>,
    val seqGroups: List<SeqGroup>,
    val sequences: List<Sequence>,
    var textures: List<Texture>,
    val skinRefs: IntArray,
    val bodyParts: List<BodyPart>
) {
    fun textureForSkin(skinFamily: Int, meshSkinRef: Int): Int {
        if (skinRefs.isEmpty()) return 0
        val family = skinFamily.coerceIn(0, (header.numSkinFamilies - 1).coerceAtLeast(0))
        val idx = family * header.numSkinRef + meshSkinRef
        if (idx < 0 || idx >= skinRefs.size) return 0
        return skinRefs[idx]
    }

    fun selectionForBody(bodyValue: Int): IntArray {
        val out = IntArray(bodyParts.size)
        for (i in bodyParts.indices) {
            val bp = bodyParts[i]
            out[i] = if (bp.numModels <= 0 || bp.base <= 0) 0 else (bodyValue / bp.base) % bp.numModels
        }
        return out
    }

    fun bodyValueForSelection(selection: IntArray): Int {
        var v = 0
        for (i in bodyParts.indices) {
            val bp = bodyParts[i]
            val s = selection.getOrElse(i) { 0 }.coerceIn(0, (bp.numModels - 1).coerceAtLeast(0))
            v += s * bp.base
        }
        return v
    }

    val triangleCount: Int
        get() = bodyParts.sumOf { bp -> bp.models.maxOfOrNull { it.meshes.sumOf { m -> m.triangleCount } } ?: 0 }

    val vertexCount: Int
        get() = bodyParts.sumOf { bp -> bp.models.maxOfOrNull { it.positions.size / 3 } ?: 0 }
}
