package dev.hlmv.core.writer

import dev.hlmv.core.anim.AnimationEvaluator
import dev.hlmv.core.concurrent.parallelMapInOrder
import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Quat
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.AnimEvent
import dev.hlmv.core.model.Bone
import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Sequence
import dev.hlmv.core.model.Texture
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.PI
import kotlin.math.sqrt

data class DecompiledFile(
    val relativePath: String,
    val bytes: ByteArray
)

data class DecompileProgress(
    val filesDone: Int,
    val totalFiles: Int,
    val currentFile: String,
    val message: String
)

data class DecompileResult(
    val modelName: String,
    val qcPath: String,
    val files: List<DecompiledFile>,
    val warnings: List<String>
)

object GoldSrcDecompiler {
    private const val STUDIO_X = 0x0001
    private const val STUDIO_Y = 0x0002
    private const val STUDIO_Z = 0x0004
    private const val STUDIO_XR = 0x0008
    private const val STUDIO_YR = 0x0010
    private const val STUDIO_ZR = 0x0020
    private const val STUDIO_LX = 0x0040
    private const val STUDIO_LY = 0x0080
    private const val STUDIO_LZ = 0x0100
    private const val STUDIO_LXR = 0x0200
    private const val STUDIO_LYR = 0x0400
    private const val STUDIO_LZR = 0x0800
    private const val STUDIO_LINEAR = 0x1000
    private const val STUDIO_QUADRATIC_MOTION = 0x2000
    private const val STUDIO_LOOPING = 0x0001
    private const val STUDIO_SNAP = 0x0002
    private const val STUDIO_DELTA = 0x0004
    private const val STUDIO_AUTOPLAY = 0x0008
    private const val STUDIO_RLOOP = 0x8000

    fun decompile(
        model: MdlModel,
        textures: List<Texture> = model.textures,
        modelName: String = model.header.name,
        externalSequenceGroups: Map<Int, MdlModel> = emptyMap(),
        onProgress: (DecompileProgress) -> Unit = {}
    ): DecompileResult {
        val safeModelName = safeBase(modelName.ifBlank { model.header.name.ifBlank { "model" } })
        val warnings = ArrayList<String>()
        if (model.header.version != 10) warnings.add("Source version is ${model.header.version}; output targets GoldSrc v10")
        if (model.header.id != 0x54534449) warnings.add("Source magic is not IDST")
        if (model.textures.isEmpty() && textures.isNotEmpty()) warnings.add("Using external T.mdl textures")
        if (model.textures.isEmpty() && textures.isEmpty()) warnings.add("No embedded or external textures found")

        val referencePlans = ArrayList<ReferencePlan>()
        val usedReferenceNames = HashSet<String>()
        model.bodyParts.forEachIndexed { bodyIndex, bodyPart ->
            bodyPart.models.forEachIndexed { subIndex, subModel ->
                val baseName = safeBase(subModel.name.ifBlank { bodyPart.name.ifBlank { "body${bodyIndex}_sub${subIndex}" } })
                val fileName = uniqueName("$baseName.smd", usedReferenceNames)
                val triangleCount = subModel.meshes.sumOf { it.triangleCount }
                val blank = triangleCount <= 0 || subModel.positions.isEmpty() || subModel.meshes.isEmpty()
                referencePlans.add(ReferencePlan(bodyIndex, subIndex, subModel.name, fileName, blank, bodyPart.name))
            }
        }

        val animsDir = "${safeModelName}_anims"
        val animationPlans = ArrayList<AnimationPlan>()
        val usedAnimationNames = HashSet<String>()
        model.sequences.forEachIndexed { index, seq ->
            val baseName = safeBase(seq.label.ifBlank { "sequence_$index" })
            val fileName = uniqueName("$baseName.smd", usedAnimationNames)
            animationPlans.add(AnimationPlan(index, seq, "$animsDir/$fileName"))
        }

        val textureNames = LinkedHashMap<Int, String>()
        val usedTextureNames = HashSet<String>()
        textures.forEachIndexed { index, texture ->
            textureNames[index] = uniqueName(textureFileName(texture.name, index), usedTextureNames)
        }

        val totalFiles = 1 + referencePlans.size + animationPlans.size + textureNames.size
        var filesDone = 0
        val out = ArrayList<DecompiledFile>(totalFiles)
        val rest = AnimationEvaluator.restPose(model)
        val worlds = AnimationEvaluator.worldTransforms(model, rest)

        fun addFile(path: String, bytes: ByteArray, message: String) {
            out.add(DecompiledFile(path, bytes))
            filesDone++
            onProgress(DecompileProgress(filesDone, totalFiles, path, message))
        }

        val referenceFiles = parallelMapInOrder(referencePlans) { plan ->
            val subModel = model.bodyParts.getOrNull(plan.bodyIndex)?.models?.getOrNull(plan.subIndex)
            val smd = if (plan.blank || subModel == null) {
                referenceSmd(model, model.bones, rest, worlds, subModel = null, textureForMesh = { TriTexture(null, "untitled.bmp") })
            } else {
                referenceSmd(
                    model = model,
                    bones = model.bones,
                    rest = rest,
                    worlds = worlds,
                    subModel = subModel,
                    textureForMesh = { meshSkinRef -> triTextureForMesh(model, textures, meshSkinRef, textureNames) }
                )
            }
            Triple(plan.fileName, utf8(smd), "Reference SMD ${plan.fileName}")
        }
        referenceFiles.forEach { (path, bytes, message) -> addFile(path, bytes, message) }

        val animationFiles = parallelMapInOrder(animationPlans) { plan ->
            val sourceModel = if (plan.seq.seqGroup == 0) model else externalSequenceGroups[plan.seq.seqGroup] ?: model
            val smd = animationSmd(sourceModel, plan.seq)
            Triple(plan.fileName, utf8(smd), "Animation SMD ${plan.fileName}")
        }
        animationFiles.forEach { (path, bytes, message) -> addFile(path, bytes, message) }

        val textureFiles = parallelMapInOrder(textureNames.keys.sorted()) { index ->
            val texture = textures[index]
            val name = textureNames.getValue(index)
            Triple(name, bmp8(texture), "8-bit BMP $name")
        }
        textureFiles.forEach { (path, bytes, message) -> addFile(path, bytes, message) }

        val qc = qcFile(
            model = model,
            safeModelName = safeModelName,
            references = referencePlans,
            animations = animationPlans,
            textureNames = textureNames,
            textures = textures
        )
        addFile("${safeModelName}.qc", utf8(qc), "QC ${safeModelName}.qc")
        onProgress(DecompileProgress(filesDone, totalFiles, "${safeModelName}.qc", "Decompile complete"))
        return DecompileResult(safeModelName, "${safeModelName}.qc", out, warnings)
    }

    private data class ReferencePlan(
        val bodyIndex: Int,
        val subIndex: Int,
        val subModelName: String,
        val fileName: String,
        val blank: Boolean,
        val bodyPartName: String
    )

    private data class AnimationPlan(
        val index: Int,
        val seq: Sequence,
        val fileName: String
    )

    private fun referenceSmd(
        model: MdlModel,
        bones: List<Bone>,
        rest: AnimationEvaluator.Pose,
        worlds: Array<Mat4>,
        subModel: dev.hlmv.core.model.SubModel?,
        textureForMesh: (Int) -> TriTexture
    ): String {
        val sb = StringBuilder()
        sb.append("version 1\n")
        appendNodes(sb, bones)
        sb.append("skeleton\ntime 0\n")
        for (i in bones.indices) {
            appendBoneLine(sb, i, rest.position(i), rest.rotation(i), radians = true)
        }
        sb.append("end\ntriangles\n")
        if (subModel != null) {
            for (mesh in subModel.meshes) {
                val triTexture = textureForMesh(mesh.skinRef)
                var triangleIndex = 0
                while (triangleIndex + 2 < mesh.corners.size) {
                    val c0 = mesh.corners[triangleIndex]
                    val c1 = mesh.corners[triangleIndex + 1]
                    val c2 = mesh.corners[triangleIndex + 2]
                    sb.append(triTexture.name).append('\n')
                    appendSmdVertex(sb, subModel, c0, worlds, triTexture.texture)
                    appendSmdVertex(sb, subModel, c1, worlds, triTexture.texture)
                    appendSmdVertex(sb, subModel, c2, worlds, triTexture.texture)
                    triangleIndex += 3
                }
            }
        }
        sb.append("end\n")
        return sb.toString()
    }

    private data class TriTexture(
        val texture: Texture?,
        val name: String
    )

    private fun appendSmdVertex(
        sb: StringBuilder,
        subModel: dev.hlmv.core.model.SubModel,
        corner: dev.hlmv.core.model.TriCorner,
        worlds: Array<Mat4>,
        texture: Texture?
    ) {
        val vertexIndex = corner.vertIndex.coerceIn(0, (subModel.positions.size / 3 - 1).coerceAtLeast(0))
        val normalIndex = corner.normIndex.coerceIn(0, (subModel.normals.size / 3 - 1).coerceAtLeast(0))
        val bone = subModel.vertexBones.getOrElse(vertexIndex) { 0 }.coerceIn(0, (worlds.size - 1).coerceAtLeast(0))
        val normalBone = subModel.normalBones.getOrElse(normalIndex) { bone }.coerceIn(0, (worlds.size - 1).coerceAtLeast(0))
        val vertexWorld = worlds.getOrNull(bone) ?: Mat4.identity()
        val normalWorld = worlds.getOrNull(normalBone) ?: Mat4.identity()
        val position = vertexWorld.transformPoint(
            Vec3(
                subModel.positions.getOrElse(vertexIndex * 3) { 0f },
                subModel.positions.getOrElse(vertexIndex * 3 + 1) { 0f },
                subModel.positions.getOrElse(vertexIndex * 3 + 2) { 0f }
            )
        )
        val normal = normalWorld.transformDirection(
            Vec3(
                subModel.normals.getOrElse(normalIndex * 3) { 0f },
                subModel.normals.getOrElse(normalIndex * 3 + 1) { 0f },
                subModel.normals.getOrElse(normalIndex * 3 + 2) { 1f }
            )
        ).normalized()
        val width = (texture?.width ?: 1).coerceAtLeast(1)
        val height = (texture?.height ?: 1).coerceAtLeast(1)
        val u = corner.s.toFloat() / width.toFloat()
        val v = 1.0f - corner.t.toFloat() / height.toFloat()
        sb.append(bone)
            .append(' ').append(fmt(position.x)).append(' ').append(fmt(position.y)).append(' ').append(fmt(position.z))
            .append(' ').append(fmt(normal.x)).append(' ').append(fmt(normal.y)).append(' ').append(fmt(normal.z))
            .append(' ').append(fmt(u)).append(' ').append(fmt(v)).append('\n')
    }

    private fun animationSmd(model: MdlModel, seq: Sequence): String {
        val sb = StringBuilder()
        sb.append("version 1\n")
        appendNodes(sb, model.bones)
        sb.append("skeleton\n")
        val frames = seq.numFrames.coerceAtLeast(1)
        for (frame in 0 until frames) {
            sb.append("time ").append(frame).append('\n')
            val pose = AnimationEvaluator.evaluate(
                model,
                seq,
                frame.toFloat(),
                blend0 = 0f,
                blend1 = 0f,
                ignoreSeqGroup = true
            )
            for (i in model.bones.indices) {
                appendBoneLine(sb, i, pose.position(i), pose.rotation(i), radians = true)
            }
        }
        sb.append("end\n")
        return sb.toString()
    }

    private fun appendNodes(sb: StringBuilder, bones: List<Bone>) {
        sb.append("nodes\n")
        bones.forEachIndexed { index, bone ->
            sb.append(index).append(' ').append(qcString(bone.name.ifBlank { "bone$index" }))
                .append(' ').append(bone.parent).append('\n')
        }
        sb.append("end\n")
    }

    private fun appendBoneLine(
        sb: StringBuilder,
        index: Int,
        position: Vec3,
        rotation: Quat,
        radians: Boolean
    ) {
        val q = rotation.normalized()
        val euler = quaternionToEuler(q)
        sb.append(index)
            .append(' ').append(fmt(position.x)).append(' ').append(fmt(position.y)).append(' ').append(fmt(position.z))
            .append(' ').append(fmt(if (radians) euler.x else euler.x * 180f / PI.toFloat()))
            .append(' ').append(fmt(if (radians) euler.y else euler.y * 180f / PI.toFloat()))
            .append(' ').append(fmt(if (radians) euler.z else euler.z * 180f / PI.toFloat())).append('\n')
    }

    private fun quaternionToEuler(q: Quat): Vec3 {
        val m = Mat4.fromQuatPosition(q.normalized(), Vec3.ZERO).m
        val m00 = m[0]
        val m10 = m[1]
        val m20 = m[2]
        val m01 = m[4]
        val m11 = m[5]
        val m21 = m[6]
        val m02 = m[8]
        val m12 = m[9]
        val m22 = m[10]
        val cy = sqrt(m00 * m00 + m10 * m10)
        val ry = atan2(-m20, cy)
        if (cy > 1e-6f) {
            return Vec3(atan2(m21, m22), ry, atan2(m10, m00))
        }
        return Vec3(atan2(-m12, m11), ry, 0f)
    }

    private fun qcFile(
        model: MdlModel,
        safeModelName: String,
        references: List<ReferencePlan>,
        animations: List<AnimationPlan>,
        textureNames: Map<Int, String>,
        textures: List<Texture>
    ): String {
        val sb = StringBuilder()
        sb.append("// Generated by HLMV GoldSrc Decompiler\n")
        sb.append("\$modelname ").append(qcString("$safeModelName.mdl")).append('\n')
        sb.append("\$cd ").append(qcString(".")).append('\n')
        sb.append("\$cdtexture ").append(qcString(".")).append('\n')
        sb.append("\$scale 1.0\n")
        sb.append("\$eyeposition ").append(vec(model.header.eyePosition)).append('\n')
        sb.append('\n')

        val bodyGroups = references.groupBy { it.bodyIndex }
        val emptyGroups = model.bodyParts.indices.filter { bodyGroups[it] == null }
        bodyGroups.toSortedMap().forEach { (bodyIndex, group) ->
            val bodyPart = model.bodyParts.getOrNull(bodyIndex)
            val groupName = safeBase(bodyPart?.name?.ifBlank { "bodypart$bodyIndex" } ?: "bodypart$bodyIndex")
            sb.append("\$bodygroup ").append(qcString(groupName)).append(" {\n")
            group.sortedBy { it.subIndex }.forEach { ref ->
                if (ref.blank) sb.append("\t\"blank\"\n") else sb.append("\t").append(qcString(ref.fileName)).append('\n')
            }
            sb.append("}\n\n")
        }
        emptyGroups.forEach { bodyIndex ->
            val bodyPart = model.bodyParts.getOrNull(bodyIndex)
            sb.append("\$bodygroup ").append(qcString(safeBase(bodyPart?.name ?: "bodypart$bodyIndex"))).append(" {\n\t\"blank\"\n}\n\n")
        }
        if (references.isEmpty()) sb.append("\$body ").append(qcString("studio")).append(' ').append(qcString("$safeModelName.smd")).append("\n\n")

        for (index in textureNames.keys.sorted()) {
            val tex = textures[index]
            val name = textureNames.getValue(index)
            if (tex.isMasked) sb.append("\$texrendermode ").append(qcString(name)).append(" masked\n")
            if (tex.isAdditive) sb.append("\$texrendermode ").append(qcString(name)).append(" additive\n")
            if (tex.isChrome) sb.append("\$texrendermode ").append(qcString(name)).append(" chrome\n")
            if (tex.isFlatShade) sb.append("\$texrendermode ").append(qcString(name)).append(" flatshade\n")
            if (tex.isFullbright) sb.append("\$texrendermode ").append(qcString(name)).append(" fullbright\n")
            if (tex.isNoMips) sb.append("\$texrendermode ").append(qcString(name)).append(" nomip\n")
        }
        if (textureNames.isNotEmpty()) sb.append('\n')

        if (model.header.numSkinFamilies > 1 && model.header.numSkinRef > 0) {
            sb.append("\$texturegroup ").append(qcString("skinfamilies")).append(" {\n")
            for (family in 0 until model.header.numSkinFamilies) {
                sb.append("\t{\n")
                for (slot in 0 until model.header.numSkinRef) {
                    val textureIndex = model.textureForSkin(family, slot).coerceIn(0, (textures.size - 1).coerceAtLeast(0))
                    val name = textureNames[textureIndex] ?: "untitled.bmp"
                    sb.append("\t\t").append(qcString(name)).append('\n')
                }
                sb.append("\t}\n")
            }
            sb.append("}\n\n")
        }

        model.boneControllers.forEachIndexed { controllerIndex, controller ->
            val boneName = model.bones.getOrNull(controller.bone)?.name ?: "bone${controller.bone}"
            val type = controller.type and STUDIO_RLOOP.inv()
            val rloop = if ((controller.type and STUDIO_RLOOP) != 0) " rloop" else ""
            val controllerName = controllerTypeName(type)
            sb.append("\$controller ").append(controller.index).append(' ').append(qcString(boneName)).append(' ')
                .append(qcString(controllerName)).append(' ')
                .append(fmt(controller.start)).append(' ').append(fmt(controller.end)).append(' ')
                .append(controller.rest).append(rloop).append('\n')
            if (controllerIndex == model.boneControllers.lastIndex) sb.append('\n')
        }

        model.hitboxes.forEach { hb ->
            val boneName = model.bones.getOrNull(hb.bone)?.name ?: "bone${hb.bone}"
            sb.append("\$hbox ").append(hb.group).append(' ').append(qcString(boneName)).append(' ')
                .append(vec(hb.bbMin)).append(' ').append(vec(hb.bbMax)).append('\n')
        }
        if (model.hitboxes.isNotEmpty()) sb.append('\n')

        model.attachments.forEachIndexed { index, att ->
            val boneName = model.bones.getOrNull(att.bone)?.name ?: "bone${att.bone}"
            sb.append("\$attachment ").append(index).append(' ').append(qcString(boneName)).append(' ')
                .append(vec(att.org)).append('\n')
        }
        if (model.attachments.isNotEmpty()) sb.append('\n')

        for (plan in animations) {
            val seq = plan.seq
            val label = seq.label.ifBlank { "sequence_${plan.index}" }
            sb.append("\$sequence ").append(qcString(label)).append(' ').append(qcString(plan.fileName))
                .append(" fps ").append(fmt(if (seq.fps > 0.01f) seq.fps else 24f))
                .append(" numframes ").append(seq.numFrames.coerceAtLeast(1))
                .append(' ').append(activityName(seq.activity)).append(' ').append(seq.actWeight)
            if ((seq.flags and STUDIO_LOOPING) != 0) sb.append(" loop")
            if ((seq.flags and STUDIO_SNAP) != 0) sb.append(" snap")
            if ((seq.flags and STUDIO_DELTA) != 0) sb.append(" delta")
            if ((seq.flags and STUDIO_AUTOPLAY) != 0) sb.append(" autoplay")
            appendMotion(sb, seq.motionType, seq.linearMovement)
            if (seq.numBlends > 1) {
                sb.append(" +blend").append(' ').append(seq.blendType.getOrElse(0) { 0 })
                    .append(' ').append(fmt(seq.blendStart.getOrElse(0) { 0f }))
                    .append(' ').append(fmt(seq.blendEnd.getOrElse(0) { 0f }))
            }
            val events = seq.events.sortedBy { it.frame }
            if (events.isNotEmpty()) {
                sb.append(" {\n")
                for (event in events) sb.append("\t").append(eventText(event)).append('\n')
                sb.append("}")
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun appendMotion(sb: StringBuilder, motionType: Int, linearMovement: Vec3) {
        if ((motionType and STUDIO_X) != 0) sb.append(" motionX")
        if ((motionType and STUDIO_Y) != 0) sb.append(" motionY")
        if ((motionType and STUDIO_Z) != 0) sb.append(" motionZ")
        if ((motionType and STUDIO_XR) != 0) sb.append(" motionXR")
        if ((motionType and STUDIO_YR) != 0) sb.append(" motionYR")
        if ((motionType and STUDIO_ZR) != 0) sb.append(" motionZR")
        if ((motionType and STUDIO_LX) != 0) sb.append(" motionLX")
        if ((motionType and STUDIO_LY) != 0) sb.append(" motionLY")
        if ((motionType and STUDIO_LZ) != 0) sb.append(" motionLZ")
        if ((motionType and STUDIO_LXR) != 0) sb.append(" motionLXR")
        if ((motionType and STUDIO_LYR) != 0) sb.append(" motionLYR")
        if ((motionType and STUDIO_LZR) != 0) sb.append(" motionLZR")
        if ((motionType and STUDIO_LINEAR) != 0) sb.append(" linear")
        if ((motionType and STUDIO_QUADRATIC_MOTION) != 0) sb.append(" quadratic")
        if (linearMovement.lengthSquared() > 1e-8f) sb.append(" linearmovement ").append(vec(linearMovement))
    }

    private fun eventText(event: AnimEvent): String =
        "event ${event.event} ${event.frame} ${qcString(event.options)}"

    private fun controllerTypeName(type: Int): String = when (type) {
        0 -> "X"
        1 -> "X"
        2 -> "Y"
        4 -> "Z"
        8 -> "XR"
        16 -> "YR"
        32 -> "ZR"
        else -> type.toString()
    }

    private fun activityName(activity: Int): String = activities.getOrElse(activity) { "ACT_RESET" }

    private fun triTextureForMesh(model: MdlModel, textures: List<Texture>, meshSkinRef: Int, names: Map<Int, String>): TriTexture {
        if (textures.isEmpty()) return TriTexture(null, "untitled.bmp")
        val textureIndex = model.textureForSkin(0, meshSkinRef).coerceIn(0, textures.size - 1)
        return TriTexture(textures[textureIndex], names[textureIndex] ?: "untitled.bmp")
    }

    private fun textureFileName(name: String, index: Int): String {
        val base = safeBase(name.substringBeforeLast('.').ifBlank { "texture_$index" })
        return "$base.bmp"
    }

    private fun uniqueName(name: String, used: MutableSet<String>): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot >= 0) name.substring(0, dot) else name
        val ext = if (dot >= 0) name.substring(dot) else ""
        var candidate = name
        var suffix = 1
        while (!used.add(candidate.lowercase())) {
            candidate = "$base${suffix++}$ext"
        }
        return candidate
    }

    private fun safeBase(name: String): String {
        val trimmed = name.trim().substringAfterLast('/').substringAfterLast('\\')
        val noExt = trimmed.substringBeforeLast('.').ifBlank { trimmed }
        val safe = noExt.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_', '.', '-').ifBlank { "untitled" }
        return safe.take(120)
    }

    private fun qcString(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ") + "\""

    private fun utf8(value: String): ByteArray = value.toByteArray(StandardCharsets.UTF_8)

    private fun vec(v: Vec3): String = "${fmt(v.x)} ${fmt(v.y)} ${fmt(v.z)}"

    private fun fmt(value: Float): String {
        if (!value.isFinite()) return "0"
        return String.format(Locale.US, "%.9g", value)
    }

    private fun bmp8(texture: Texture): ByteArray {
        val width = texture.width.coerceAtLeast(1)
        val height = texture.height.coerceAtLeast(1)
        val pixelCount = width * height
        val rowSize = (width + 3) and 3.inv()
        val imageSize = rowSize * height
        val paletteSize = 256 * 4
        val headerSize = 14 + 40
        val fileSize = headerSize + paletteSize + imageSize
        val out = ByteArray(fileSize)
        var p = 0

        out[p++] = 'B'.code.toByte(); out[p++] = 'M'.code.toByte()
        putU32(out, p, fileSize); p += 4
        putU16(out, p, 0); p += 2; putU16(out, p, 0); p += 2
        putU32(out, p, headerSize + paletteSize); p += 4
        putU32(out, p, 40); p += 4
        putU32(out, p, width); p += 4
        putU32(out, p, height); p += 4
        putU16(out, p, 1); p += 2
        putU16(out, p, 8); p += 2
        putU32(out, p, 0); p += 4
        putU32(out, p, imageSize); p += 4
        putU32(out, p, 0); p += 4; putU32(out, p, 0); p += 4
        putU32(out, p, 256); p += 4; putU32(out, p, 0); p += 4

        for (i in 0 until 256) {
            val color = texture.palette.getOrElse(i) { 0xFF000000.toInt() }
            out[p++] = ((color shr 0) and 0xFF).toByte()
            out[p++] = ((color shr 8) and 0xFF).toByte()
            out[p++] = ((color shr 16) and 0xFF).toByte()
            out[p++] = 0
        }

        val pixels = if (texture.pixels.size == pixelCount) texture.pixels else ByteArray(pixelCount)
        val padding = rowSize - width
        for (y in height - 1 downTo 0) {
            for (x in 0 until width) {
                out[p++] = pixels[y * width + x]
            }
            for (i in 0 until padding) out[p++] = 0
        }
        return out
    }

    private fun putU16(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun putU32(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value shr 8) and 0xFF).toByte()
        out[offset + 2] = ((value shr 16) and 0xFF).toByte()
        out[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private val activities = arrayOf(
        "ACT_RESET", "ACT_IDLE", "ACT_GUARD", "ACT_WALK", "ACT_RUN", "ACT_FLY", "ACT_SWIM",
        "ACT_HOP", "ACT_LEAP", "ACT_FALL", "ACT_LAND", "ACT_STRAFE_LEFT", "ACT_STRAFE_RIGHT",
        "ACT_ROLL_LEFT", "ACT_ROLL_RIGHT", "ACT_TURN_LEFT", "ACT_TURN_RIGHT", "ACT_CROUCH",
        "ACT_CROUCHIDLE", "ACT_STAND", "ACT_USE", "ACT_SIGNAL1", "ACT_SIGNAL2", "ACT_SIGNAL3",
        "ACT_TWITCH", "ACT_COWER", "ACT_SMALL_FLINCH", "ACT_BIG_FLINCH", "ACT_RANGE_ATTACK1",
        "ACT_RANGE_ATTACK2", "ACT_MELEE_ATTACK1", "ACT_MELEE_ATTACK2", "ACT_RELOAD", "ACT_ARM",
        "ACT_DISARM", "ACT_EAT", "ACT_DIESIMPLE", "ACT_DIEBACKWARD", "ACT_DIEFORWARD",
        "ACT_DIEVIOLENT", "ACT_BARNACLE_HIT", "ACT_BARNACLE_PULL", "ACT_BARNACLE_CHOMP",
        "ACT_BARNACLE_CHEW", "ACT_SLEEP", "ACT_INSPECT_FLOOR", "ACT_INSPECT_WALL", "ACT_IDLE_ANGRY",
        "ACT_WALK_HURT", "ACT_RUN_HURT", "ACT_HOVER", "ACT_GLIDE", "ACT_FLY_LEFT", "ACT_FLY_RIGHT",
        "ACT_DETECT_SCENT", "ACT_SNIFF", "ACT_BITE", "ACT_THREAT_DISPLAY", "ACT_FEAR_DISPLAY",
        "ACT_EXCITED", "ACT_SPECIAL_ATTACK1", "ACT_SPECIAL_ATTACK2", "ACT_COMBAT_IDLE",
        "ACT_WALK_SCARED", "ACT_RUN_SCARED", "ACT_VICTORY_DANCE", "ACT_DIE_HEADSHOT",
        "ACT_DIE_CHESTSHOT", "ACT_DIE_GUTSHOT", "ACT_DIE_BACKSHOT", "ACT_FLINCH_HEAD",
        "ACT_FLINCH_CHEST", "ACT_FLINCH_STOMACH", "ACT_FLINCH_LEFTARM", "ACT_FLINCH_RIGHTARM",
        "ACT_FLINCH_LEFTLEG", "ACT_FLINCH_RIGHTLEG"
    )
}
