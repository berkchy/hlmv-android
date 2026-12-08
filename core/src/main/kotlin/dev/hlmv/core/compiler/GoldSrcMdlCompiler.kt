package dev.hlmv.core.compiler

import dev.hlmv.core.concurrent.parallelMapInOrder
import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Quat
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.Texture
import dev.hlmv.core.texture.TextureQuantizer
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CompileLog(val message: String, val progress: Float? = null)

object GoldSrcMdlCompiler {
    private const val IDST = 0x54534449
    private const val VERSION = 10
    private const val HEADER_SIZE = 244
    private const val BONE_SIZE = 112
    private const val CONTROLLER_SIZE = 24
    private const val HITBOX_SIZE = 32
    private const val ATTACHMENT_SIZE = 88
    private const val SEQGROUP_SIZE = 104
    private const val SEQUENCE_SIZE = 176
    private const val EVENT_SIZE = 76
    private const val TEXTURE_SIZE = 80
    private const val BODYPART_SIZE = 76
    private const val SUBMODEL_SIZE = 112
    private const val MESH_SIZE = 20
    private const val ANIM_SIZE = 12

    fun compile(
        qcText: String,
        smdProvider: (String) -> String?,
        imageProvider: (String) -> TextureImage?,
        onLog: (CompileLog) -> Unit = {}
    ): ByteArray {
        val qc = QcParser.parse(qcText)
        onLog(CompileLog("Parsed QC: ${qc.modelname}", 0.02f))
        onLog(CompileLog("Parallel workers: ${Runtime.getRuntime().availableProcessors()}", 0.03f))
        val scale = if (qc.scale.isFinite() && abs(qc.scale) > 1e-8f) qc.scale else 1f
        val origin = vec3(qc.origin)
        val references = ArrayList<PendingModel>()
        val bodyparts = ArrayList<PendingBodyPart>()

        val rawBodyParts = ArrayList<QcBody>()
        qc.bodies.forEach { rawBodyParts.add(it) }
        qc.bodygroups.forEach { group -> rawBodyParts.add(QcBody(group.name, "", false)) }
        if (qc.bodies.isEmpty() && qc.bodygroups.isEmpty()) throw IllegalArgumentException("QC has no \$body or \$bodygroup")
        onLog(CompileLog("Loading reference SMD files", 0.05f))

        if (qc.bodies.isNotEmpty() || qc.bodygroups.isNotEmpty()) {
            val groups = ArrayList<PendingBodyPart>()
            val plainBodies = qc.bodies.filterNot { it.blank }
            val plainLoaded = parallelMapInOrder(plainBodies) { body ->
                loadReference(body, smdProvider, scale, origin)
            }
            plainBodies.zip(plainLoaded).forEach { (body, pending) ->
                groups.add(PendingBodyPart(body.name.ifBlank { "studio" }, listOf(pending)))
            }
            for (group in qc.bodygroups) {
                val nonBlankBodies = group.models.filterNot { it.blank || it.file.equals("blank", true) }
                val models = parallelMapInOrder(nonBlankBodies) { body ->
                    loadReference(body, smdProvider, scale, origin)
                }.toMutableList()
                val blankSeen = group.models.any { it.blank || it.file.equals("blank", true) }
                if (blankSeen) {
                    models.add(PendingModel("blank", emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 0f))
                }
                groups.add(PendingBodyPart(group.name, models))
            }
            bodyparts.addAll(groups)
        }

        if (bodyparts.isEmpty()) throw IllegalArgumentException("No reference SMD models found")
        bodyparts.forEach { references.addAll(it.models) }
        onLog(CompileLog("Loaded ${references.size} reference model(s), ${bodyparts.size} body part(s)", 0.12f))

        val nodeNames = LinkedHashMap<String, SmdNode>()
        references.forEach { model -> model.nodes.forEach { nodeNames[it.name] = it } }
        val referenceNodes = ArrayList<SmdNode>()
        for (model in references) {
            if (model.nodes.size > referenceNodes.size) referenceNodes.addAll(model.nodes.drop(referenceNodes.size))
        }
        val boneCount = referenceNodes.size.coerceAtLeast(1)
        val bones = Array(boneCount) { i ->
            val node = referenceNodes.getOrNull(i)
            val rest = findRest(model = references, node = node?.index ?: i)
            CompileBone(
                name = node?.name ?: if (i == 0) "root" else "bone$i",
                parent = node?.parent ?: if (i == 0) -1 else 0,
                value = rest,
                scale = FloatArray(6) { 1f }
            )
        }
        if (bones.isNotEmpty()) {
            bones[0].parent = -1
            for (i in bones.indices) if (bones[i].parent >= boneCount || bones[i].parent == i) bones[i].parent = if (i == 0) -1 else 0
        }

        val textureNames = LinkedHashMap<String, Unit>()
        references.forEach { model ->
            model.triangles.forEach { tri -> textureNames[safeTextureName(tri.texture)] = Unit }
        }
        qc.texRenderModes.forEach { textureNames[safeTextureName(it.texture)] = Unit }
        qc.texturegroups.forEach { group ->
            group.families.forEach { family -> family.forEach { textureNames[safeTextureName(it)] = Unit } }
        }
        val qcTextureNames = textureNames.keys.toMutableList()
        if (qcTextureNames.isEmpty()) qcTextureNames.add("untitled.bmp")

        val textureFlags = HashMap<String, Int>()
        for (mode in qc.texRenderModes) {
            val key = safeTextureName(mode.texture)
            textureFlags[key] = (textureFlags[key] ?: 0) or modeFlag(mode.mode)
        }

        val compiledTextures = parallelMapInOrder(qcTextureNames.withIndex().toList()) { (textureNumber, name) ->
            val image = imageProvider(name) ?: imageProvider(name.removeSuffix(".bmp")) ?: imageProvider(name + ".png")
            val quantized = if (image?.indexedPixels != null && image.indexedPalette != null && image.width * image.height == image.indexedPixels.size) {
                TextureQuantizer.Quantized(
                    palette = image.indexedPalette.copyOf(256),
                    pixels = image.indexedPixels.copyOf(),
                    usedColors = 256,
                    hasAlpha = true
                )
            } else {
                TextureQuantizer.quantize(image?.clamped()?.argb ?: IntArray(1) { 0xFFFFFFFF.toInt() }, forceMasked = true)
            }
            val flags = (textureFlags[name] ?: 0) or if (quantized.hasAlpha) Texture.FLAG_MASKED else 0
            val compiled = CompiledTexture(
                name = name,
                palette = quantized.palette.copyOf(256),
                pixels = quantized.pixels,
                flags = flags,
                width = image?.width?.coerceAtLeast(1) ?: quantized.pixels.size.coerceAtLeast(1),
                height = image?.height?.coerceAtLeast(1) ?: 1
            )
            onLog(
                CompileLog(
                    "Texture ${textureNumber + 1}/${qcTextureNames.size}: $name ${image?.width ?: 1}x${image?.height ?: 1} -> 8-bit palette",
                    0.12f + 0.23f * (textureNumber + 1) / qcTextureNames.size
                )
            )
            compiled
        }

        val numSkinRef = (compiledTextures.size).coerceAtLeast(1)
        val numSkinFamilies = qc.texturegroups.firstOrNull()?.families?.size?.coerceAtLeast(1) ?: 1
        val skinRefs = IntArray(numSkinRef * numSkinFamilies) { it % numSkinRef }
        val textureGroup = qc.texturegroups.firstOrNull()
        if (textureGroup != null) {
            for (family in 0 until numSkinFamilies) {
                val names = textureGroup.families.getOrNull(family).orEmpty()
                for (slot in names.indices) {
                    val idx = qcTextureNames.indexOf(safeTextureName(names[slot]))
                    val target = family * numSkinRef + slot
                    if (idx >= 0 && target < skinRefs.size) skinRefs[target] = idx
                }
            }
        }

        val sequences = parallelMapInOrder(qc.sequences.withIndex().toList()) { (index, seq) ->
            val animationText = seq.animationPaths.firstNotNullOfOrNull { smdProvider(it) }
                ?: throw IllegalArgumentException("Missing animation SMD for ${seq.name}: ${seq.animationPaths.joinToString()}")
            val animation = SmdParser.parseAnimation(animationText)
            val frames = animation.frames
            val frameCount = (seq.numFrames?.coerceAtLeast(1) ?: frames.size.coerceAtLeast(1)).coerceAtMost(10000)
            val compiledFrames = buildFrames(frames, bones, frameCount, scale)
            val numFrames = compiledFrames.size.coerceAtLeast(1)
            val motionType = seq.motionType
            val motionBone = seq.motionBone.coerceIn(0, boneCount - 1)
            val flags = (if (seq.loop) 1 else 0) or (if (seq.snap) 2 else 0) or (if (seq.delta) 4 else 0) or (if (seq.autoplay) 8 else 0)
            val compiled = CompiledSequence(
                label = seq.name.ifBlank { "sequence_$index" },
                fps = if (seq.fps > 0.01f) seq.fps else 24f,
                flags = flags,
                activity = seq.activity,
                actWeight = seq.actWeight,
                events = seq.events.map { CompiledEvent(it.frame, it.event, it.type, it.options) },
                numFrames = numFrames,
                motionType = motionType,
                motionBone = motionBone,
                linearMovement = vec3(seq.linearMovement) * scale,
                numBlends = 1,
                blendParent = -1,
                frames = compiledFrames,
                animation = emptyList()
            )
            onLog(
                CompileLog(
                    "Sequence ${index + 1}/${qc.sequences.size}: ${seq.name.ifBlank { "sequence_$index" }} ($numFrames frames)",
                    0.35f + 0.3f * (index + 1) / qc.sequences.size.coerceAtLeast(1)
                )
            )
            compiled
        }

        computeBoneScales(bones, sequences)
        onLog(CompileLog("Computed bone scales for ${bones.size} bone(s)", 0.68f))

        val controllers = qc.controllers.map { controller ->
            val bone = boneIndex(bones, controller.bone)
            val rest = (controller.rest).coerceIn(0, 255)
            CompiledController(
                bone = bone,
                type = controller.type or if (controller.rloop) 0x8000 else 0,
                start = controller.start,
                end = controller.end,
                rest = rest,
                index = controller.index
            )
        }
        for (controller in controllers) {
            val bone = controller.bone
            val channel = when {
                (controller.type and 0x1) != 0 -> 0
                (controller.type and 0x2) != 0 -> 1
                (controller.type and 0x4) != 0 -> 2
                (controller.type and 0x8) != 0 -> 3
                (controller.type and 0x10) != 0 -> 4
                else -> 5
            }
            if (bone in bones.indices) bones[bone].controller[channel] = controller.index
        }

        val hitboxes = qc.hitboxes.map { QcHitbox(it.group, it.bone, it.bbMin, it.bbMax) }
            .map { CompiledHitbox(it.group, boneIndex(bones, it.bone), vec3(it.bbMin) * scale, vec3(it.bbMax) * scale) }
        val attachments = qc.attachments.map { CompiledAttachment(it.index, it.bone.ifBlank { bones.getOrNull(0)?.name ?: "root" }, it.type, vec3(it.org) * scale + origin, it.bone) }

        val modelBounds = modelBounds(references)
        onLog(CompileLog("Packing GoldSrc v10 IDST (${boneCount} bones, ${sequences.size} sequences, ${compiledTextures.size} textures)", 0.72f))
        val packed = packMdl(
            modelName = qc.modelname,
            eyeposition = vec3(qc.eyeposition) * scale + origin,
            min = modelBounds.first + origin,
            max = modelBounds.second + origin,
            bones = bones,
            controllers = controllers,
            hitboxes = hitboxes,
            attachments = attachments.map { it.copy(bone = boneIndex(bones, it.boneName)) },
            sequences = sequences,
            textures = compiledTextures,
            skinRefs = skinRefs,
            numSkinRef = numSkinRef,
            numSkinFamilies = numSkinFamilies,
            bodyParts = bodyparts,
            origin = origin
        )
        onLog(CompileLog("Packed ${packed.size} bytes", 0.95f))
        return packed
    }

    private data class PendingModel(
        val name: String,
        val nodes: List<SmdNode>,
        val skeleton: List<SmdBoneFrame>,
        val triangles: List<SmdTriangle>,
        val nodePositions: List<Float>,
        val nodeRotations: List<Float>,
        val radius: Float
    )

    private data class PendingBodyPart(val name: String, val models: List<PendingModel>)

    private class CompileBone(
        val name: String,
        var parent: Int,
        val value: FloatArray,
        val scale: FloatArray,
        val controller: IntArray = IntArray(6) { -1 }
    )

    private data class CompiledTexture(
        val name: String,
        val palette: IntArray,
        val pixels: ByteArray,
        val flags: Int,
        val width: Int,
        val height: Int
    )

    private data class CompiledEvent(val frame: Int, val event: Int, val type: Int, val options: String)

    private data class CompiledSequence(
        val label: String,
        val fps: Float,
        val flags: Int,
        val activity: Int,
        val actWeight: Int,
        val events: List<CompiledEvent>,
        val numFrames: Int,
        val motionType: Int,
        val motionBone: Int,
        val linearMovement: Vec3,
        val numBlends: Int,
        val blendParent: Int,
        val frames: List<List<FloatArray>>,
        var animation: List<List<FloatArray>>
    )

    private data class CompiledController(val bone: Int, val type: Int, val start: Float, val end: Float, val rest: Int, val index: Int)
    private data class CompiledHitbox(val group: Int, val bone: Int, val bbMin: Vec3, val bbMax: Vec3)
    private data class CompiledAttachment(val index: Int, val name: String, val type: Int, val org: Vec3, val boneName: String, val bone: Int = 0) {
        fun copy(bone: Int) = CompiledAttachment(index, name, type, org, boneName, bone)
    }

    private fun loadReference(body: QcBody, smdProvider: (String) -> String?, scale: Float, origin: Vec3): PendingModel {
        val path = body.file.ifBlank { body.name }
        val text = smdProvider(path) ?: smdProvider(body.name) ?: throw IllegalArgumentException("Missing reference SMD: $path")
        val smd = SmdParser.parseReference(text)
        val triangles = smd.triangles.map { tri ->
            SmdTriangle(
                texture = tri.texture,
                a = transformSmdVertex(tri.a, scale, origin),
                b = transformSmdVertex(tri.b, scale, origin),
                c = transformSmdVertex(tri.c, scale, origin)
            )
        }
        return PendingModel(
            name = body.name.ifBlank { smd.nodes.firstOrNull()?.name ?: path },
            nodes = smd.nodes,
            skeleton = smd.skeleton,
            triangles = triangles,
            nodePositions = emptyList(),
            nodeRotations = emptyList(),
            radius = 0f
        )
    }

    private fun transformSmdVertex(v: SmdVertex, scale: Float, origin: Vec3): SmdVertex =
        v.copy(
            x = v.x * scale + origin.x,
            y = v.y * scale + origin.y,
            z = v.z * scale + origin.z
        )

    private fun findRest(model: List<PendingModel>, node: Int): FloatArray {
        val out = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f)
        for (m in model) {
            val frame = m.skeleton.firstOrNull { it.node == node } ?: continue
            out[0] = frame.x; out[1] = frame.y; out[2] = frame.z
            out[3] = frame.rx; out[4] = frame.ry; out[5] = frame.rz
            return out
        }
        return out
    }

    private fun buildFrames(frames: List<List<SmdBoneFrame>>, bones: Array<CompileBone>, count: Int, scale: Float): List<List<FloatArray>> {
        val n = bones.size
        val out = ArrayList<List<FloatArray>>(count)
        for (frameIndex in 0 until count) {
            val source = frames.getOrNull(frameIndex) ?: frames.lastOrNull().orEmpty()
            val byNode = source.associateBy { it.node }
            val pose = ArrayList<FloatArray>(n)
            for (bone in 0 until n) {
                val f = byNode[bone]
                val rest = bones[bone].value
                val values = FloatArray(6)
                if (f == null) {
                    System.arraycopy(rest, 0, values, 0, 6)
                } else {
                    values[0] = f.x * scale; values[1] = f.y * scale; values[2] = f.z * scale
                    values[3] = f.rx; values[4] = f.ry; values[5] = f.rz
                }
                pose.add(values)
            }
            out.add(pose)
        }
        return out
    }

    private fun computeBoneScales(bones: Array<CompileBone>, sequences: List<CompiledSequence>) {
        parallelMapInOrder(bones.indices.toList()) { b ->
            for (c in 0 until 6) {
                var min = bones[b].value[c]
                var max = bones[b].value[c]
                for (seq in sequences) {
                    for (frame in seq.frames) {
                        val v = frame[b][c]
                        if (v < min) min = v
                        if (v > max) max = v
                    }
                }
                val range = abs(max - min)
                bones[b].scale[c] = if (range > 1e-8f) range / 32767f else 1f
            }
            Unit
        }
    }

    private fun packMdl(
        modelName: String,
        eyeposition: Vec3,
        min: Vec3,
        max: Vec3,
        bones: Array<CompileBone>,
        controllers: List<CompiledController>,
        hitboxes: List<CompiledHitbox>,
        attachments: List<CompiledAttachment>,
        sequences: List<CompiledSequence>,
        textures: List<CompiledTexture>,
        skinRefs: IntArray,
        numSkinRef: Int,
        numSkinFamilies: Int,
        bodyParts: List<PendingBodyPart>,
        origin: Vec3
    ): ByteArray {
        val buf = MdlBuffer()
        repeat(HEADER_SIZE) { buf.u8(0) }
        buf.patchCString(8, modelName, 64)
        val boneIndex = buf.pos
        for (b in bones) {
            buf.cstr(b.name, 32); buf.i32(b.parent); buf.i32(0)
            for (v in b.controller) buf.i32(v)
            for (v in b.value) buf.f32(v)
            for (v in b.scale) buf.f32(v)
        }
        val controllerIndex = buf.pos
        for (c in controllers) { buf.i32(c.bone); buf.i32(c.type); buf.f32(c.start); buf.f32(c.end); buf.i32(c.rest); buf.i32(c.index) }
        val hitboxIndex = buf.pos
        for (h in hitboxes) { buf.i32(h.bone); buf.i32(h.group); buf.vec3(h.bbMin); buf.vec3(h.bbMax) }
        val attachmentIndex = buf.pos
        for (a in attachments) {
            buf.cstr("", 32); buf.i32(a.type); buf.i32(a.bone); buf.vec3(a.org)
            buf.vec3(Vec3(1f, 0f, 0f)); buf.vec3(Vec3(0f, 1f, 0f)); buf.vec3(Vec3(0f, 0f, 1f))
        }
        val seqGroupIndex = buf.pos
        buf.cstr("", 32); buf.cstr("", 64); buf.padTo(seqGroupIndex + SEQGROUP_SIZE)
        val sequenceIndex = buf.pos
        val seqOffsets = IntArray(sequences.size)
        val eventPatches = ArrayList<Pair<Int, CompiledSequence>>()
        for (i in sequences.indices) {
            seqOffsets[i] = buf.pos
            val s = sequences[i]
            buf.cstr(s.label, 32); buf.f32(s.fps); buf.i32(s.flags); buf.i32(s.activity); buf.i32(s.actWeight)
            buf.i32(s.events.size); buf.i32(0); buf.i32(s.numFrames); buf.i32(0); buf.i32(0)
            buf.i32(s.motionType); buf.i32(s.motionBone); buf.vec3(s.linearMovement); buf.i32(0); buf.i32(0)
            buf.vec3(min); buf.vec3(max); buf.i32(s.numBlends); buf.i32(0)
            buf.i32(0); buf.i32(0); buf.f32(0f); buf.f32(0f); buf.f32(0f); buf.f32(0f); buf.i32(s.blendParent); buf.i32(0)
            buf.i32(0); buf.i32(0); buf.i32(0); buf.i32(0)
            eventPatches.add(seqOffsets[i] + 52 to s)
        }
        for ((eventOffset, s) in eventPatches) {
            val eventIndex = buf.pos
            for (e in s.events) { buf.i32(e.frame); buf.i32(e.event); buf.i32(e.type); buf.cstr(e.options, 64) }
            buf.patchI32(eventOffset, eventIndex)
        }
        val textureIndex = buf.pos
        for (t in textures) { buf.cstr(t.name, 64); buf.i32(t.flags); buf.i32(t.width); buf.i32(t.height); buf.i32(0) }
        val skinIndex = buf.pos
        for (v in skinRefs) buf.i16(v)
        val bodyPartIndex = buf.pos
        val bodyPatches = ArrayList<Int>()
        for (part in bodyParts) {
            buf.cstr(part.name, 64); buf.i32(part.models.size); buf.i32(1); buf.i32(0)
            bodyPatches.add(buf.pos - 4)
        }

        for (partIndex in bodyParts.indices) {
            val part = bodyParts[partIndex]
            buf.patchI32(bodyPatches[partIndex], buf.pos)
            val subStarts = IntArray(part.models.size)
            for (i in part.models.indices) {
                subStarts[i] = buf.pos
                writeSubModelHeader(buf, part.models[i])
            }
            for (i in part.models.indices) writeSubModelData(buf, subStarts[i], buf.pos, part.models[i], bones, textures, origin)
        }

        for (seqIndex in sequences.indices) {
            val seq = sequences[seqIndex]
            val animBase = buf.pos
            buf.patchI32(seqOffsets[seqIndex] + 124, animBase)
            buf.advance(bones.size * ANIM_SIZE)
            for (bone in bones.indices) {
                val animOff = animBase + bone * ANIM_SIZE
                for (c in 0 until 6) {
                    val rest = bones[bone].value[c]
                    val scale = bones[bone].scale[c]
                    val values = ArrayList<Int>(seq.numFrames)
                    for (frame in seq.frames) values.add(((frame[bone][c] - rest) / scale).roundToInt().coerceIn(-32768, 32767))
                    if (values.all { it == 0 }) continue
                    val animOffset = buf.pos - animOff
                    buf.patchI16(animOff + c * 2, animOffset.coerceIn(1, 65535))
                    writeRle(buf, values)
                }
            }
        }

        for (t in textures) {
            val texOff = buf.pos
            buf.patchI32(textureIndex + textures.indexOf(t) * TEXTURE_SIZE + 76, texOff)
            for (v in t.pixels) buf.u8(v.toInt() and 0xFF)
            for (i in 0 until 256) {
                val color = t.palette.getOrElse(i) { 0xFF000000.toInt() }
                buf.u8((color shr 16) and 0xFF); buf.u8((color shr 8) and 0xFF); buf.u8(color and 0xFF)
            }
        }

        val length = buf.pos
        buf.patchI32(0, IDST); buf.patchI32(4, VERSION); buf.patchI32(72, length)
        buf.patchVec3(76, eyeposition); buf.patchVec3(88, min); buf.patchVec3(100, max); buf.patchVec3(112, min); buf.patchVec3(124, max)
        buf.patchI32(136, 0)
        buf.patchI32(140, bones.size); buf.patchI32(144, boneIndex)
        buf.patchI32(148, controllers.size); buf.patchI32(152, controllerIndex)
        buf.patchI32(156, hitboxes.size); buf.patchI32(160, hitboxIndex)
        buf.patchI32(164, sequences.size); buf.patchI32(168, sequenceIndex)
        buf.patchI32(172, 1); buf.patchI32(176, seqGroupIndex)
        buf.patchI32(180, textures.size); buf.patchI32(184, textureIndex); buf.patchI32(188, 0)
        buf.patchI32(192, numSkinRef); buf.patchI32(196, numSkinFamilies); buf.patchI32(200, skinIndex)
        buf.patchI32(204, bodyParts.size); buf.patchI32(208, bodyPartIndex)
        buf.patchI32(212, attachments.size); buf.patchI32(216, attachmentIndex)
        buf.patchI32(220, 0); buf.patchI32(224, 0); buf.patchI32(228, 0); buf.patchI32(232, 0)
        buf.patchI32(236, 1); buf.patchI32(240, buf.pos)
        if (buf.pos > length) buf.patchI32(72, buf.pos)
        buf.patchI32(240, length)
        val transition = buf.pos
        buf.u8(1)
        buf.patchI32(240, transition)
        buf.patchI32(72, buf.pos)
        return buf.toByteArray()
    }

    private fun writeSubModelHeader(buf: MdlBuffer, model: PendingModel) {
        val subStart = buf.pos
        buf.cstr(if (model.name == "blank") "blank" else model.name, 64); buf.i32(0); buf.f32(0f)
        repeat(10) { buf.i32(0) }
        buf.padTo(subStart + SUBMODEL_SIZE)
    }

    private fun writeSubModelData(buf: MdlBuffer, subStart: Int, dataStart: Int, model: PendingModel, bones: Array<CompileBone>, textures: List<CompiledTexture>, origin: Vec3) {
        if (model.triangles.isEmpty()) return

        val worlds = computeWorlds(bones)
        val vertices = ArrayList<CompiledVertex>()
        val normals = ArrayList<CompiledVertex>()
        val meshes = ArrayList<PendingMesh>()
        val vertexKeys = HashMap<String, Int>()
        val normalKeys = HashMap<String, Int>()
        val meshMap = HashMap<String, PendingMesh>()

        for (tri in model.triangles) {
            val key = safeTextureName(tri.texture)
            val mesh = meshMap.getOrPut(key) { PendingMesh(key, ArrayList()).also { meshes.add(it) } }
            for (corner in listOf(tri.a, tri.b, tri.c)) {
                val bone = corner.bone.coerceIn(0, bones.size - 1)
                val localPos = worldInverse(worlds[bone]).transformPoint(Vec3(corner.x, corner.y, corner.z))
                val localNorm = worldInverse(worlds[bone]).transformDirection(Vec3(corner.nx, corner.ny, corner.nz)).normalized()
                val vk = "$bone|${localPos.x}|${localPos.y}|${localPos.z}"
                val nk = "$bone|${localNorm.x}|${localNorm.y}|${localNorm.z}"
                val vi = vertexKeys.getOrPut(vk) {
                    vertices.add(CompiledVertex(bone, localPos.x, localPos.y, localPos.z, corner.u, corner.v, safeTextureName(tri.texture), null))
                    vertices.size - 1
                }
                val ni = normalKeys.getOrPut(nk) {
                    normals.add(CompiledVertex(bone, localNorm.x, localNorm.y, localNorm.z, 0f, 0f, "", null))
                    normals.size - 1
                }
                mesh.corners.add(CompiledCorner(vi, ni, corner.u, corner.v, key))
            }
        }

        val numMesh = meshes.size
        val meshArea = numMesh * MESH_SIZE
        val numVerts = vertices.size
        val numNorms = normals.size
        val meshIndex = dataStart
        val vertInfoIndex = meshIndex + meshArea
        val vertIndex = vertInfoIndex + vertices.size
        val normInfoIndex = vertIndex + vertices.size * 12
        val normIndex = normInfoIndex + normals.size
        val triDataStart = normIndex + normals.size * 12

        val numVertsPatch = subStart + 80
        val vertInfoPatch = subStart + 84
        val vertPatch = subStart + 88
        val numNormsPatch = subStart + 92
        val normInfoPatch = subStart + 96
        val normPatch = subStart + 100
        val meshPatch = subStart + 76
        val numMeshPatch = subStart + 72

        val meshTriStarts = IntArray(numMesh)
        var meshStartCursor = triDataStart
        for (meshIndexInList in meshes.indices) {
            val corners = meshes[meshIndexInList].corners.size
            meshTriStarts[meshIndexInList] = meshStartCursor
            meshStartCursor += (corners / 3) * 2 + corners * 8 + 2
        }

        for (meshIndexInList in meshes.indices) {
            val mesh = meshes[meshIndexInList]
            val triStart = meshTriStarts[meshIndexInList]
            val texIndex = textures.indexOfFirst { it.name == mesh.texture }.coerceAtLeast(0)
            val texWidth = textures.getOrNull(texIndex)?.width?.coerceAtLeast(1) ?: 256
            val texHeight = textures.getOrNull(texIndex)?.height?.coerceAtLeast(1) ?: 256
            mesh.texWidth = texWidth
            mesh.texHeight = texHeight
            buf.i32(mesh.corners.size / 3); buf.i32(triStart); buf.i32(texIndex); buf.i32(0); buf.i32(normIndex)
        }
        for (v in vertices) buf.u8(v.bone.coerceIn(0, 255))
        for (v in vertices) { buf.f32(v.x); buf.f32(v.y); buf.f32(v.z) }
        for (v in normals) buf.u8(v.bone.coerceIn(0, 255))
        for (v in normals) { buf.f32(v.x); buf.f32(v.y); buf.f32(v.z) }

        for (mesh in meshes) {
            var i = 0
            while (i + 2 < mesh.corners.size) {
                buf.i16(3)
                for (k in 0 until 3) {
                    val c = mesh.corners[i + k]
                    buf.i16(c.vertIndex); buf.i16(c.normIndex)
                    buf.i16((c.u * mesh.texWidth).roundToInt().coerceIn(0, 32767))
                    buf.i16(((1f - c.v) * mesh.texHeight).roundToInt().coerceIn(0, 32767))
                }
                i += 3
            }
            buf.i16(0)
        }

        buf.patchI32(numMeshPatch, numMesh); buf.patchI32(meshPatch, meshIndex)
        buf.patchI32(numVertsPatch, numVerts); buf.patchI32(vertInfoPatch, vertInfoIndex); buf.patchI32(vertPatch, vertIndex)
        buf.patchI32(numNormsPatch, numNorms); buf.patchI32(normInfoPatch, normInfoIndex); buf.patchI32(normPatch, normIndex)
    }

    private fun meshTextureIndex(textureName: String): Int = 0

    private data class PendingMesh(val texture: String, val corners: ArrayList<CompiledCorner>, var texWidth: Int = 256, var texHeight: Int = 256)
    private data class CompiledCorner(val vertIndex: Int, val normIndex: Int, val u: Float, val v: Float, val texture: String)
    private data class CompiledVertex(val bone: Int, val x: Float, val y: Float, val z: Float, val u: Float, val v: Float, val texture: String, val normal: Vec3?)

    private fun writeRle(buf: MdlBuffer, values: List<Int>) {
        var start = 0
        while (start < values.size) {
            val count = minOf(255, values.size - start)
            buf.i16(count or (count shl 8))
            for (i in 0 until count) buf.i16(values[start + i])
            start += count
        }
    }

    private fun computeWorlds(bones: Array<CompileBone>): Array<Mat4> {
        val n = bones.size
        val memo = arrayOfNulls<Mat4>(n)
        val visiting = BooleanArray(n)
        fun compute(i: Int): Mat4 {
            memo[i]?.let { return it }
            if (visiting[i]) return Mat4.identity()
            visiting[i] = true
            val v = bones[i].value
            val local = Mat4.fromQuatPosition(Quat.fromEulerRadians(v[3], v[4], v[5]), Vec3(v[0], v[1], v[2]))
            val parent = bones[i].parent
            val world = if (parent >= 0 && parent < n && parent != i) compute(parent) * local else local
            visiting[i] = false; memo[i] = world; return world
        }
        return Array(n) { compute(it) }
    }

    private fun worldInverse(m: Mat4): Mat4 {
        val r00 = m.m[0]; val r01 = m.m[4]; val r02 = m.m[8]
        val r10 = m.m[1]; val r11 = m.m[5]; val r12 = m.m[9]
        val r20 = m.m[2]; val r21 = m.m[6]; val r22 = m.m[10]
        val tx = m.m[12]; val ty = m.m[13]; val tz = m.m[14]
        return Mat4(floatArrayOf(
            r00, r01, r02, 0f,
            r10, r11, r12, 0f,
            r20, r21, r22, 0f,
            -(r00 * tx + r10 * ty + r20 * tz), -(r01 * tx + r11 * ty + r21 * tz), -(r02 * tx + r12 * ty + r22 * tz), 1f
        ))
    }

    private fun modelBounds(references: List<PendingModel>): Pair<Vec3, Vec3> {
        var min = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        var max = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (model in references) for (tri in model.triangles) for (v in listOf(tri.a, tri.b, tri.c)) {
            min = Vec3(minOf(min.x, v.x), minOf(min.y, v.y), minOf(min.z, v.z))
            max = Vec3(maxOf(max.x, v.x), maxOf(max.y, v.y), maxOf(max.z, v.z))
        }
        if (min.x > max.x) return Vec3.ZERO to Vec3.ZERO
        return min to max
    }

    private fun boneIndex(bones: Array<CompileBone>, name: String): Int = bones.indexOfFirst { it.name == name }.coerceAtLeast(0)

    private fun safeTextureName(name: String): String {
        val base = name.trim().substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').ifBlank { "untitled" }
        return base.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "untitled" }.take(64) + ".bmp"
    }

    private fun modeFlag(mode: String): Int = when (mode.lowercase()) {
        "masked" -> Texture.FLAG_MASKED
        "additive" -> Texture.FLAG_ADDITIVE
        "chrome" -> Texture.FLAG_CHROME
        "flatshade" -> Texture.FLAG_FLATSHADE
        "fullbright" -> Texture.FLAG_FULLBRIGHT
        "nomip", "nomips" -> Texture.FLAG_NOMIPS
        "alpha" -> Texture.FLAG_ALPHA
        else -> 0
    }

    private fun vec3(v: FloatArray): Vec3 = Vec3(v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f }, v.getOrElse(2) { 0f })

    private fun modelName(modelName: String): String = modelName

    private class MdlBuffer {
        private var data = ByteArray(4096)
        private var size = 0
        val pos: Int get() = size

        private fun ensure(extra: Int) {
            val needed = size + extra
            if (needed <= data.size) return
            var capacity = data.size
            while (capacity < needed) {
                capacity = if (capacity > Int.MAX_VALUE / 2) needed else capacity * 2
            }
            data = data.copyOf(capacity)
        }

        fun u8(v: Int) { ensure(1); data[size++] = (v and 0xFF).toByte() }
        fun i16(v: Int) { u8(v); u8(v shr 8) }
        fun patchI16(offset: Int, value: Int) { patch(offset, value and 0xFF); patch(offset + 1, (value shr 8) and 0xFF) }
        fun i32(v: Int) { u8(v); u8(v shr 8); u8(v shr 16); u8(v shr 24) }
        fun patchI32(offset: Int, value: Int) { patch(offset, value and 0xFF); patch(offset + 1, (value shr 8) and 0xFF); patch(offset + 2, (value shr 16) and 0xFF); patch(offset + 3, (value shr 24) and 0xFF) }
        fun f32(v: Float) = i32(v.toRawBits())
        fun patchVec3(offset: Int, v: Vec3) { patchF32(offset, v.x); patchF32(offset + 4, v.y); patchF32(offset + 8, v.z) }
        fun patchF32(offset: Int, v: Float) = patchI32(offset, v.toRawBits())
        fun vec3(v: Vec3) { f32(v.x); f32(v.y); f32(v.z) }
        fun cstr(value: String, length: Int) {
            val b = value.toByteArray(StandardCharsets.UTF_8).copyOf(length)
            for (v in b) u8(v.toInt() and 0xFF)
        }
        fun patchCString(offset: Int, value: String, length: Int) {
            val b = value.toByteArray(StandardCharsets.UTF_8).copyOf(length)
            for (i in 0 until length) patch(offset + i, b[i].toInt() and 0xFF)
        }
        fun advance(count: Int) { ensure(count); size += count }
        fun padTo(target: Int) { if (target > size) { ensure(target - size); size = target } }
        private fun patch(offset: Int, value: Int) {
            if (offset < 0 || offset >= size) return
            data[offset] = value.toByte()
        }
        fun toByteArray(): ByteArray = data.copyOf(size)
    }
}
