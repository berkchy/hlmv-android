package dev.hlmv.core.render

import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Texture

object MeshBuilder {
    const val STRIDE = 9

    class DrawBatch(
        val textureIndex: Int,
        val vertices: FloatArray,
        val lineIndices: IntArray
    ) {
        val vertexCount: Int get() = vertices.size / STRIDE
        val triangleCount: Int get() = vertexCount / 3
    }

    class BuiltMesh(
        val batches: List<DrawBatch>,
        val triangleCount: Int,
        val vertexCount: Int
    )

    fun build(
        model: MdlModel,
        selection: IntArray,
        skinFamily: Int,
        textures: List<Texture>
    ): BuiltMesh {
        val groups = LinkedHashMap<Int, ArrayList<Float>>()
        var triangles = 0
        for (bpi in model.bodyParts.indices) {
            val bp = model.bodyParts[bpi]
            if (bp.models.isEmpty()) continue
            val sel = selection.getOrElse(bpi) { 0 }.coerceIn(0, bp.models.size - 1)
            val sub = bp.models[sel]
            for (mesh in sub.meshes) {
                if (mesh.corners.size < 3) continue
                val texIdx = model.textureForSkin(skinFamily, mesh.skinRef)
                val tex = textures.getOrNull(texIdx)
                val tw = (tex?.width ?: 64).toFloat()
                val th = (tex?.height ?: 64).toFloat()
                val list = groups.getOrPut(texIdx) { ArrayList() }
                val corners = mesh.corners
                var i = 0
                while (i + 2 < corners.size) {
                    for (k in 0 until 3) {
                        val c = corners[i + k]
                        val vi = c.vertIndex
                        val ni = c.normIndex
                        val px = sub.positions.getOrElse(vi * 3) { 0f }
                        val py = sub.positions.getOrElse(vi * 3 + 1) { 0f }
                        val pz = sub.positions.getOrElse(vi * 3 + 2) { 0f }
                        val nx = sub.normals.getOrElse(ni * 3) { 0f }
                        val ny = sub.normals.getOrElse(ni * 3 + 1) { 0f }
                        val nz = sub.normals.getOrElse(ni * 3 + 2) { 1f }
                        val u = c.s / tw
                        val v = c.t / th
                        val bone = sub.vertexBones.getOrElse(vi) { 0 }
                        list.add(px); list.add(py); list.add(pz)
                        list.add(nx); list.add(ny); list.add(nz)
                        list.add(u); list.add(v)
                        list.add(bone.toFloat())
                    }
                    i += 3
                    triangles++
                }
            }
        }

        val batches = ArrayList<DrawBatch>(groups.size)
        var vertices = 0
        for ((texIdx, list) in groups) {
            val vcount = list.size / STRIDE
            val lines = IntArray((vcount / 3) * 6)
            var li = 0
            var t = 0
            while (t + 2 < vcount) {
                lines[li++] = t
                lines[li++] = t + 1
                lines[li++] = t + 1
                lines[li++] = t + 2
                lines[li++] = t + 2
                lines[li++] = t
                t += 3
            }
            batches.add(DrawBatch(texIdx, list.toFloatArray(), lines))
            vertices += vcount
        }
        return BuiltMesh(batches, triangles, vertices)
    }
}
