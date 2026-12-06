package dev.hlmv.core.compiler

data class SmdNode(val index: Int, val name: String, val parent: Int)

data class SmdBoneFrame(
    val node: Int,
    val x: Float, val y: Float, val z: Float,
    val rx: Float, val ry: Float, val rz: Float
)

data class SmdVertex(
    val bone: Int,
    val x: Float, val y: Float, val z: Float,
    val nx: Float, val ny: Float, val nz: Float,
    val u: Float, val v: Float
)

data class SmdTriangle(val texture: String, val a: SmdVertex, val b: SmdVertex, val c: SmdVertex)

data class SmdReference(
    val nodes: List<SmdNode>,
    val skeleton: List<SmdBoneFrame>,
    val triangles: List<SmdTriangle>
)

data class SmdAnimation(
    val nodes: List<SmdNode>,
    val frames: List<List<SmdBoneFrame>>
)

object SmdParser {
    fun parseReference(text: String): SmdReference {
        val lines = text.lineSequence().toList()
        val nodes = parseNodes(lines)
        val skeleton = ArrayList<SmdBoneFrame>()
        val triangles = ArrayList<SmdTriangle>()
        var section = ""
        var frameTime: Int? = null
        var pendingTexture: String? = null
        val pending = ArrayList<SmdVertex>()

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("//") || line.startsWith("#")) continue
            when {
                line == "version 1" -> Unit
                line == "nodes" -> { section = "nodes"; continue }
                line == "skeleton" -> { section = "skeleton"; continue }
                line == "triangles" -> { section = "triangles"; pendingTexture = null; pending.clear(); continue }
                line == "end" -> {
                    if (section == "skeleton") frameTime = null
                    section = ""
                    pendingTexture = null
                    pending.clear()
                    continue
                }
                section == "skeleton" && line.startsWith("time") -> {
                    frameTime = line.substringAfter("time").trim().toIntOrNull()
                    continue
                }
                section == "skeleton" && frameTime == 0 -> {
                    skeleton.add(parseBone(line))
                }
                section == "triangles" -> {
                    if (pendingTexture == null) {
                        pendingTexture = line
                    } else {
                        val vertex = parseVertex(line)
                        pending.add(vertex)
                        if (pending.size == 3) {
                            triangles.add(SmdTriangle(pendingTexture, pending[0], pending[1], pending[2]))
                            pending.clear()
                            pendingTexture = null
                        }
                    }
                }
            }
        }
        return SmdReference(nodes, skeleton, triangles)
    }

    fun parseAnimation(text: String): SmdAnimation {
        val lines = text.lineSequence().toList()
        val nodes = parseNodes(lines)
        val frames = ArrayList<List<SmdBoneFrame>>()
        var section = ""
        var current = ArrayList<SmdBoneFrame>()
        var hasCurrent = false

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("#")) continue
            when {
                line == "version 1" -> Unit
                line == "nodes" -> { section = "nodes"; continue }
                line == "skeleton" -> { section = "skeleton"; current = ArrayList(); hasCurrent = false; continue }
                line == "end" -> {
                    if (section == "skeleton" && hasCurrent) frames.add(current)
                    section = ""; hasCurrent = false; current = ArrayList(); continue
                }
                section == "skeleton" && line.startsWith("time") -> {
                    if (hasCurrent) frames.add(current)
                    current = ArrayList(); hasCurrent = true; continue
                }
                section == "skeleton" -> current.add(parseBone(line))
            }
        }
        return SmdAnimation(nodes, frames)
    }

    private fun parseNodes(lines: List<String>): List<SmdNode> {
        val out = ArrayList<SmdNode>()
        var inNodes = false
        for (raw in lines) {
            val line = raw.trim()
            if (line == "nodes") { inNodes = true; continue }
            if (inNodes && line == "end") break
            if (!inNodes || line.isEmpty()) continue
            val namePart = line.indexOf('"')
            if (namePart >= 0) {
                val endQuote = line.indexOf('"', namePart + 1)
                val index = line.substring(0, namePart).trim().toIntOrNull() ?: out.size
                val name = if (endQuote > namePart) line.substring(namePart + 1, endQuote) else "bone$index"
                val parent = line.substring(endQuote + 1).trim().toIntOrNull() ?: -1
                out.add(SmdNode(index, name, parent))
            } else {
                val t = line.split(Regex("\\s+"))
                out.add(SmdNode(t.getOrNull(0)?.toIntOrNull() ?: out.size, t.getOrElse(1) { "bone${out.size}" }, t.getOrNull(2)?.toIntOrNull() ?: -1))
            }
        }
        return out.sortedBy { it.index }
    }

    private fun parseBone(line: String): SmdBoneFrame {
        val t = line.split(Regex("\\s+"))
        return SmdBoneFrame(
            node = t.getOrNull(0)?.toIntOrNull() ?: 0,
            x = t.getOrNull(1)?.toFloatOrNull() ?: 0f,
            y = t.getOrNull(2)?.toFloatOrNull() ?: 0f,
            z = t.getOrNull(3)?.toFloatOrNull() ?: 0f,
            rx = t.getOrNull(4)?.toFloatOrNull() ?: 0f,
            ry = t.getOrNull(5)?.toFloatOrNull() ?: 0f,
            rz = t.getOrNull(6)?.toFloatOrNull() ?: 0f
        )
    }

    private fun parseVertex(line: String): SmdVertex {
        val t = line.split(Regex("\\s+"))
        return SmdVertex(
            bone = t.getOrNull(0)?.toIntOrNull() ?: 0,
            x = t.getOrNull(1)?.toFloatOrNull() ?: 0f,
            y = t.getOrNull(2)?.toFloatOrNull() ?: 0f,
            z = t.getOrNull(3)?.toFloatOrNull() ?: 0f,
            nx = t.getOrNull(4)?.toFloatOrNull() ?: 0f,
            ny = t.getOrNull(5)?.toFloatOrNull() ?: 0f,
            nz = t.getOrNull(6)?.toFloatOrNull() ?: 1f,
            u = t.getOrNull(7)?.toFloatOrNull() ?: 0f,
            v = t.getOrNull(8)?.toFloatOrNull() ?: 0f
        )
    }
}
