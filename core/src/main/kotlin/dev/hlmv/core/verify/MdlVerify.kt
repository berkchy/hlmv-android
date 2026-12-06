package dev.hlmv.core.verify

import dev.hlmv.core.anim.AnimationEvaluator
import dev.hlmv.core.math.Mat4
import dev.hlmv.core.parser.MdlParser
import dev.hlmv.core.render.MeshBuilder
import dev.hlmv.core.texture.TextureQuantizer
import dev.hlmv.core.writer.MdlDocument
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        println("usage: MdlVerify <model.mdl>")
        exitProcess(2)
    }
    val file = File(args[0])
    if (!file.isFile) {
        println("not found: ${file.path}")
        exitProcess(2)
    }
    val bytes = file.readBytes()
    val model = try {
        MdlParser.parse(bytes)
    } catch (t: Throwable) {
        println("PARSE FAILED: ${t.message}")
        exitProcess(1)
    }
    println("file: ${file.name} (${bytes.size} bytes)")
    println("magic/version: ${Integer.toHexString(model.header.id)} / ${model.header.version}")
    println("name: ${model.header.name}")
    println("bones=${model.bones.size} controllers=${model.boneControllers.size} hitboxes=${model.hitboxes.size} attachments=${model.attachments.size}")
    println("seqgroups=${model.seqGroups.size} sequences=${model.sequences.size} textures=${model.textures.size} skinrefs=${model.skinRefs.size} families=${model.header.numSkinFamilies}")
    println("bodyparts=${model.bodyParts.size} triangles=${model.triangleCount} vertices=${model.vertexCount}")

    var problems = 0
    for (bp in model.bodyParts) {
        println("  bodypart '${bp.name}' models=${bp.numModels} base=${bp.base}")
        for ((i, sm) in bp.models.withIndex()) {
            val tris = sm.meshes.sumOf { it.triangleCount }
            println("    model[$i] '${sm.name}' meshes=${sm.meshes.size} verts=${sm.positions.size / 3} norms=${sm.normals.size / 3} tris=$tris")
        }
    }
    for (s in model.sequences.take(5)) {
        println("  seq '${s.label}' frames=${s.numFrames} fps=${s.fps} blends=${s.numBlends} events=${s.events.size} anim=${s.animIndex}")
    }
    for (t in model.textures) {
        val decoded = TextureQuantizer.decode(t)
        val nonzero = decoded.count { (it and 0xFFFFFF) != 0 }
        println("  texture '${t.name}' ${t.width}x${t.height} flags=0x${Integer.toHexString(t.flags)} pixels=${t.pixels.size} nonblack=$nonzero")
    }

    if (model.bones.isNotEmpty()) {
        val seq = model.sequences.firstOrNull()
        if (seq != null) {
            val frames = listOf(0f, 1f, (seq.numFrames - 1).coerceAtLeast(0).toFloat() / 2f)
            for (f in frames) {
                val pose = AnimationEvaluator.evaluate(model, seq, f, 0.5f, 0.5f)
                val worlds = AnimationEvaluator.worldTransforms(model, pose, Mat4.basisGoldSrcToGl())
                var bad = 0
                for (m in worlds) {
                    if (m.m.any { !it.isFinite() }) bad++
                }
                println("  pose frame=$f badMatrices=$bad bone0=${AnimationEvaluator.boneWorldPosition(worlds, 0)}")
                if (bad > 0) problems++
            }
        }
    }

    val selection = IntArray(model.bodyParts.size)
    val built = MeshBuilder.build(model, selection, 0, model.textures)
    println("built batches=${built.batches.size} triangles=${built.triangleCount} vertices=${built.vertexCount}")
    for (b in built.batches) {
        if (b.vertices.any { !it.isFinite() }) {
            println("    NONFINITE batch texture=${b.textureIndex}")
            problems++
        }
    }

    val doc = MdlDocument(model, bytes, file.name)
    val problemsList = doc.validate()
    for (p in problemsList) println("  WARN $p")
    problems += problemsList.size

    val rebuilt = doc.buildBytes()
    val reparsed = try {
        MdlParser.parse(rebuilt)
    } catch (t: Throwable) {
        println("ROUNDTRIP PARSE FAILED: ${t.message}")
        exitProcess(1)
    }
    println("roundtrip: bytes=${rebuilt.size} bones=${reparsed.bones.size} textures=${reparsed.textures.size} ok=${reparsed.header.name == model.header.name}")

    if (problems == 0) {
        println("RESULT: OK")
    } else {
        println("RESULT: $problems issue(s)")
        exitProcess(1)
    }
}
