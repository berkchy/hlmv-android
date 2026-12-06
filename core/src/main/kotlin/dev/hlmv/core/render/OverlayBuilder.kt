package dev.hlmv.core.render

import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.MdlModel

object OverlayBuilder {
    fun bones(model: MdlModel, worlds: Array<Mat4>, jointSize: Float = 1.5f): FloatArray {
        val out = ArrayList<Float>()
        for (i in model.bones.indices) {
            val p = worldPos(worlds, i)
            val parent = model.bones[i].parent
            if (parent >= 0 && parent < worlds.size) {
                val pp = worldPos(worlds, parent)
                line(out, p, pp)
            }
            line(out, p, p + Vec3(jointSize, 0f, 0f))
            line(out, p, p + Vec3(0f, jointSize, 0f))
            line(out, p, p + Vec3(0f, 0f, jointSize))
        }
        return out.toFloatArray()
    }

    fun hitboxes(model: MdlModel, worlds: Array<Mat4>): FloatArray {
        val out = ArrayList<Float>()
        for (hb in model.hitboxes) {
            if (hb.bone < 0 || hb.bone >= worlds.size) continue
            val m = worlds[hb.bone]
            val min = hb.bbMin
            val max = hb.bbMax
            val c = arrayOf(
                Vec3(min.x, min.y, min.z),
                Vec3(max.x, min.y, min.z),
                Vec3(max.x, max.y, min.z),
                Vec3(min.x, max.y, min.z),
                Vec3(min.x, min.y, max.z),
                Vec3(max.x, min.y, max.z),
                Vec3(max.x, max.y, max.z),
                Vec3(min.x, max.y, max.z)
            ).map { m.transformPoint(it) }
            val edges = intArrayOf(
                0, 1, 1, 2, 2, 3, 3, 0,
                4, 5, 5, 6, 6, 7, 7, 4,
                0, 4, 1, 5, 2, 6, 3, 7
            )
            var i = 0
            while (i < edges.size) {
                line(out, c[edges[i]], c[edges[i + 1]])
                i += 2
            }
        }
        return out.toFloatArray()
    }

    fun attachments(model: MdlModel, worlds: Array<Mat4>, axisSize: Float = 4f): FloatArray {
        val out = ArrayList<Float>()
        for (att in model.attachments) {
            if (att.bone < 0 || att.bone >= worlds.size) continue
            val m = worlds[att.bone]
            val origin = m.transformPoint(att.org)
            for (v in att.vectors) {
                val e = m.transformPoint(att.org + v * axisSize)
                line(out, origin, e)
            }
        }
        return out.toFloatArray()
    }

    fun modelBounds(model: MdlModel): Array<Vec3> {
        var min = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        var max = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (bp in model.bodyParts) {
            for (sub in bp.models) {
                var i = 0
                while (i + 2 < sub.positions.size) {
                    val x = sub.positions[i]
                    val y = sub.positions[i + 1]
                    val z = sub.positions[i + 2]
                    if (x < min.x) min = min.copy(x = x)
                    if (y < min.y) min = min.copy(y = y)
                    if (z < min.z) min = min.copy(z = z)
                    if (x > max.x) max = max.copy(x = x)
                    if (y > max.y) max = max.copy(y = y)
                    if (z > max.z) max = max.copy(z = z)
                    i += 3
                }
            }
        }
        if (min.x > max.x) {
            val h = model.header
            return arrayOf(h.bbMin, h.bbMax)
        }
        return arrayOf(min, max)
    }

    private fun worldPos(worlds: Array<Mat4>, i: Int): Vec3 = worlds[i].transformPoint(Vec3.ZERO)

    private fun line(out: ArrayList<Float>, a: Vec3, b: Vec3) {
        out.add(a.x); out.add(a.y); out.add(a.z)
        out.add(b.x); out.add(b.y); out.add(b.z)
    }
}
