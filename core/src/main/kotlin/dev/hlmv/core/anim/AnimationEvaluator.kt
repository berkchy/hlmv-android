package dev.hlmv.core.anim

import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Quat
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Sequence
import dev.hlmv.core.parser.BinaryReader
import dev.hlmv.core.parser.MdlFormatException
import kotlin.math.abs
import kotlin.math.floor

object AnimationEvaluator {
    class Pose(val positions: FloatArray, val rotations: FloatArray) {
        fun position(i: Int) = Vec3(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2])
        fun rotation(i: Int) = Quat(rotations[i * 4], rotations[i * 4 + 1], rotations[i * 4 + 2], rotations[i * 4 + 3])
    }

    fun evaluate(
        model: MdlModel,
        sequenceIndex: Int,
        frame: Float,
        blend0: Float = 0.5f,
        blend1: Float = 0.5f
    ): Pose {
        if (model.sequences.isEmpty()) {
            return restPose(model)
        }
        val seq = model.sequences[sequenceIndex.coerceIn(0, model.sequences.size - 1)]
        return evaluate(model, seq, frame, blend0, blend1)
    }

    fun evaluate(
        model: MdlModel,
        seq: Sequence,
        frame: Float,
        blend0: Float = 0.5f,
        blend1: Float = 0.5f,
        ignoreSeqGroup: Boolean = false
    ): Pose {
        val boneCount = model.bones.size
        if (boneCount == 0) return Pose(FloatArray(0), FloatArray(0))
        if (seq.seqGroup != 0 && !ignoreSeqGroup) return restPose(model)
        val maxFrame = (seq.numFrames - 1).coerceAtLeast(0)
        val f = frame.coerceIn(0f, maxFrame.toFloat())
        val frameInt = floor(f).toInt()
        val s = f - frameInt
        val reader = BinaryReader(model.bytes)

        val base = computeBlend(model, seq, 0, frameInt, s, reader)
        if (seq.numBlends <= 1) return base

        val b1 = computeBlend(model, seq, 1, frameInt, s, reader)
        slerpBones(base, b1, blend0.coerceIn(0f, 1f))
        if (seq.numBlends < 4) return base

        val b2 = computeBlend(model, seq, 2, frameInt, s, reader)
        val b3 = computeBlend(model, seq, 3, frameInt, s, reader)
        slerpBones(b2, b3, blend0.coerceIn(0f, 1f))
        slerpBones(base, b2, blend1.coerceIn(0f, 1f))
        return base
    }

    fun restPose(model: MdlModel): Pose {
        val n = model.bones.size
        val pos = FloatArray(n * 3)
        val rot = FloatArray(n * 4)
        for (i in 0 until n) {
            val b = model.bones[i]
            pos[i * 3] = b.value[0]
            pos[i * 3 + 1] = b.value[1]
            pos[i * 3 + 2] = b.value[2]
            val q = Quat.fromEulerRadians(b.value[3], b.value[4], b.value[5])
            rot[i * 4] = q.x
            rot[i * 4 + 1] = q.y
            rot[i * 4 + 2] = q.z
            rot[i * 4 + 3] = q.w
        }
        return Pose(pos, rot)
    }

    private fun computeBlend(
        model: MdlModel,
        seq: Sequence,
        blend: Int,
        frame: Int,
        s: Float,
        reader: BinaryReader
    ): Pose {
        val n = model.bones.size
        val positions = FloatArray(n * 3)
        val rotations = FloatArray(n * 4)
        val animBase = seq.animIndex + blend * n * 12
        val a = FloatArray(6)
        val b = FloatArray(6)
        val needNext = s > 1e-6f
        for (i in 0 until n) {
            val bone = model.bones[i]
            val animOff = animBase + i * 12
            for (c in 0 until 6) {
                val offset = reader.u16(animOff + c * 2)
                if (offset == 0) {
                    a[c] = bone.value[c]
                    b[c] = bone.value[c]
                } else {
                    val raw = sampleChannel(reader, animOff + offset, frame, needNext)
                    a[c] = bone.value[c] + raw.first * bone.scale[c]
                    b[c] = if (needNext) bone.value[c] + raw.second * bone.scale[c] else a[c]
                }
            }
            positions[i * 3] = a[0] + (b[0] - a[0]) * s
            positions[i * 3 + 1] = a[1] + (b[1] - a[1]) * s
            positions[i * 3 + 2] = a[2] + (b[2] - a[2]) * s
            val q = if (a[3] == b[3] && a[4] == b[4] && a[5] == b[5]) {
                Quat.fromEulerRadians(a[3], a[4], a[5])
            } else {
                val q1 = Quat.fromEulerRadians(a[3], a[4], a[5])
                val q2 = Quat.fromEulerRadians(b[3], b[4], b[5])
                Quat.slerp(q1, q2, s)
            }
            rotations[i * 4] = q.x
            rotations[i * 4 + 1] = q.y
            rotations[i * 4 + 2] = q.z
            rotations[i * 4 + 3] = q.w
        }
        applyMotionType(model, seq, positions)
        return Pose(positions, rotations)
    }

    private fun sampleChannel(
        reader: BinaryReader,
        valuesOffset: Int,
        frame: Int,
        needNext: Boolean
    ): Pair<Float, Float> {
        var p = valuesOffset
        var k = frame
        var valid = reader.u8(p)
        var total = reader.u8(p + 1)
        if (total < valid) k = 0
        var guard = 0
        while (total <= k) {
            if (++guard > 1_000_000) throw MdlFormatException("RLE loop at $valuesOffset")
            k -= total
            p += (valid + 1) * 2
            valid = reader.u8(p)
            total = reader.u8(p + 1)
            if (total < valid) k = 0
        }
        val v1: Int
        val v2: Int
        if (valid > k) {
            v1 = reader.i16(p + (k + 1) * 2)
            v2 = when {
                !needNext -> v1
                valid > k + 1 -> reader.i16(p + (k + 2) * 2)
                total > k + 1 -> v1
                else -> reader.i16(p + (valid + 2) * 2)
            }
        } else {
            v1 = reader.i16(p + valid * 2)
            v2 = if (!needNext || total > k + 1) v1 else reader.i16(p + (valid + 2) * 2)
        }
        return Pair(v1.toFloat(), v2.toFloat())
    }

    private fun applyMotionType(model: MdlModel, seq: Sequence, positions: FloatArray) {
        val bone = seq.motionBone
        if (bone < 0 || bone >= model.bones.size) return
        if ((seq.motionType and 0x1) != 0) positions[bone * 3] = 0f
        if ((seq.motionType and 0x2) != 0) positions[bone * 3 + 1] = 0f
        if ((seq.motionType and 0x4) != 0) positions[bone * 3 + 2] = 0f
    }

    private fun slerpBones(dst: Pose, src: Pose, t: Float) {
        if (t <= 0f) return
        val n = dst.positions.size / 3
        if (t >= 1f) {
            System.arraycopy(src.positions, 0, dst.positions, 0, dst.positions.size)
            System.arraycopy(src.rotations, 0, dst.rotations, 0, dst.rotations.size)
            return
        }
        for (i in 0 until n) {
            dst.positions[i * 3] += (src.positions[i * 3] - dst.positions[i * 3]) * t
            dst.positions[i * 3 + 1] += (src.positions[i * 3 + 1] - dst.positions[i * 3 + 1]) * t
            dst.positions[i * 3 + 2] += (src.positions[i * 3 + 2] - dst.positions[i * 3 + 2]) * t
            val q = Quat.slerp(dst.rotation(i), src.rotation(i), t)
            dst.rotations[i * 4] = q.x
            dst.rotations[i * 4 + 1] = q.y
            dst.rotations[i * 4 + 2] = q.z
            dst.rotations[i * 4 + 3] = q.w
        }
    }

    fun blended(a: Pose, b: Pose, t: Float): Pose {
        val out = Pose(a.positions.copyOf(), a.rotations.copyOf())
        slerpBones(out, b, t.coerceIn(0f, 1f))
        return out
    }

    fun lockRootMotion(model: MdlModel, seq: Sequence, pose: Pose) {
        if (model.bones.isEmpty()) return
        val root = if (seq.motionBone in model.bones.indices) seq.motionBone else 0
        val bone = model.bones[root]
        if (root * 3 + 2 >= pose.positions.size) return
        pose.positions[root * 3] = bone.value[0]
        pose.positions[root * 3 + 1] = bone.value[1]
        pose.positions[root * 3 + 2] = bone.value[2]
    }

    fun worldTransforms(model: MdlModel, pose: Pose, basis: Mat4? = null): Array<Mat4> {
        val n = model.bones.size
        val memo = arrayOfNulls<Mat4>(n)
        val visiting = BooleanArray(n)
        fun compute(i: Int): Mat4 {
            memo[i]?.let { return it }
            if (visiting[i]) return Mat4.identity()
            visiting[i] = true
            val local = Mat4.fromQuatPosition(pose.rotation(i), pose.position(i))
            val parent = model.bones[i].parent
            val world = if (parent >= 0 && parent < n && parent != i) compute(parent) * local else local
            visiting[i] = false
            memo[i] = world
            return world
        }
        val out = Array(n) { compute(it) }
        if (basis != null) {
            for (i in out.indices) out[i] = basis * out[i]
        }
        return out
    }

    fun boneWorldPosition(worlds: Array<Mat4>, index: Int): Vec3 {
        if (index < 0 || index >= worlds.size) return Vec3.ZERO
        return worlds[index].transformPoint(Vec3.ZERO)
    }

    fun playRateForFps(seq: Sequence): Float = if (seq.fps > 0.01f) seq.fps else 24f

    fun blendValue(seq: Sequence, which: Int, t: Float): Float {
        val start = seq.blendStart.getOrElse(which) { 0f }
        val end = seq.blendEnd.getOrElse(which) { 0f }
        return start + (end - start) * t.coerceIn(0f, 1f)
    }

    fun clampFrame(seq: Sequence, frame: Float): Float =
        frame.coerceIn(0f, (seq.numFrames - 1).coerceAtLeast(0).toFloat())

    fun loopFrame(seq: Sequence, frame: Float): Float {
        val max = (seq.numFrames - 1).coerceAtLeast(0)
        if (max <= 0) return 0f
        var f = frame % max
        if (f < 0f) f += max
        return f
    }

    fun angleEquals(a: Quat, b: Quat): Boolean = abs(a.x - b.x) < 1e-7f && abs(a.y - b.y) < 1e-7f
}
