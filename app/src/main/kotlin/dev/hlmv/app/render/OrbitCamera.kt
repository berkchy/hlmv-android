package dev.hlmv.app.render

import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class OrbitCamera {
    var yaw = 45f
    var pitch = 18f
    var distance = 220f
    var target = Vec3(0f, 40f, 0f)
    var minDistance = 4f
    var maxDistance = 40000f
    var worldExtent = 256f
    var gridStep = 16f
    var gridExtent = 1024f
    var gridY = 0f

    fun reset(bounds: Array<Vec3>) {
        if (bounds.size < 2) {
            yaw = 45f
            pitch = 18f
            distance = 220f
            target = Vec3(0f, 40f, 0f)
            worldExtent = 256f
            gridStep = 16f
            gridExtent = 1024f
            gridY = 0f
            return
        }
        val min = bounds[0]
        val maxB = bounds[1]
        val cx = (min.x + maxB.x) * 0.5f
        val cy = (min.y + maxB.y) * 0.5f
        val cz = (min.z + maxB.z) * 0.5f
        target = Vec3(cx, cz, -cy)
        val extent = max(maxB.x - min.x, max(maxB.y - min.y, maxB.z - min.z))
        distance = max(extent * 1.7f, 48f)
        minDistance = max(extent * 0.05f, 2f)
        maxDistance = max(extent * 30f, 4000f)
        worldExtent = max(extent, 1f)
        gridStep = (worldExtent / 16f).coerceAtLeast(0.25f)
        gridExtent = max(max(worldExtent * 4f, distance * 4f), 64f)
        gridY = min.z - max(0.01f, worldExtent * 0.0005f)
        yaw = 35f
        pitch = 15f
    }

    fun eye(): Vec3 {
        val yr = Math.toRadians(yaw.toDouble()).toFloat()
        val pr = Math.toRadians(pitch.toDouble()).toFloat()
        val dir = Vec3(
            cos(pr) * sin(yr),
            sin(pr),
            cos(pr) * cos(yr)
        )
        return target + dir * distance
    }

    fun viewMatrix(): Mat4 = Mat4.lookAt(eye(), target, Vec3.UP)

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.4f
        pitch = (pitch + dy * 0.4f).coerceIn(-89f, 89f)
    }

    fun zoom(scale: Float) {
        if (scale <= 0f) return
        distance = (distance / scale).coerceIn(minDistance, maxDistance)
    }

    fun pan(dx: Float, dy: Float) {
        val forward = (target - eye()).normalized()
        val right = forward.cross(Vec3.UP).normalized()
        val up = right.cross(forward).normalized()
        val factor = distance * 0.0016f
        target = target - right * (dx * factor) + up * (dy * factor)
    }
}
