package dev.hlmv.app.render

import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class OrbitCamera {
    var yaw = 160f
    var pitch = 12f
    var distance = 220f
    var target = Vec3(0f, 40f, 0f)
    var minDistance = 4f
    var maxDistance = 40000f
    var worldExtent = 256f
    var gridStep = 16f
    var gridExtent = 1024f
    var gridY = 0f
    var aspect = 1f
    private var modelExtent = 256f
    private var modelSize = Vec3(256f, 256f, 256f)
    private var userZoomed = false

    fun reset(bounds: Array<Vec3>, facingGold: Vec3 = Vec3(0f, 1f, 0f)) {
        if (bounds.size < 2) {
            yaw = 160f
            pitch = 12f
            distance = 220f
            target = Vec3(0f, 40f, 0f)
            worldExtent = 256f
            gridStep = 16f
            gridExtent = 1024f
            gridY = 0f
            modelExtent = 256f
            modelSize = Vec3(256f, 256f, 256f)
            userZoomed = false
            return
        }
        val min = bounds[0]
        val maxB = bounds[1]
        val cx = (min.x + maxB.x) * 0.5f
        val cy = (min.y + maxB.y) * 0.5f
        val cz = (min.z + maxB.z) * 0.5f
        target = Vec3(cx, cz, -cy)
        val size = Vec3(maxB.x - min.x, maxB.y - min.y, maxB.z - min.z)
        modelSize = size
        val extent = max(size.x, max(size.y, size.z))
        modelExtent = extent
        userZoomed = false
        distance = fitDistance(size)
        minDistance = max(extent * 0.05f, 2f)
        maxDistance = max(extent * 30f, 4000f)
        worldExtent = max(extent, 1f)
        gridStep = (worldExtent / 16f).coerceAtLeast(0.25f)
        gridExtent = max(max(worldExtent * 4f, distance * 4f), 64f)
        gridY = min.z - max(0.01f, worldExtent * 0.0005f)
        // Start in front of the model: align the camera with its facing direction
        // (GoldSrc +Y is the convention, but custom models may face +X), rotated
        // 25 degrees for a three-quarter view. Facing maps to GL as (x, 0, -y).
        val facingGl = Vec3(facingGold.x, 0f, -facingGold.y)
        val turn = Math.toRadians(-25.0).toFloat()
        val cosTurn = kotlin.math.cos(turn)
        val sinTurn = kotlin.math.sin(turn)
        val viewX = facingGl.x * cosTurn + facingGl.z * sinTurn
        val viewZ = -facingGl.x * sinTurn + facingGl.z * cosTurn
        yaw = Math.toDegrees(kotlin.math.atan2(viewX, viewZ).toDouble()).toFloat()
        pitch = 12f
    }

    fun onAspectChanged(newAspect: Float) {
        if (newAspect <= 0f) return
        val changed = kotlin.math.abs(newAspect - aspect) > 0.01f
        aspect = newAspect
        if (changed && !userZoomed) {
            distance = fitDistance(modelSize)
        }
    }

    /**
     * Distance that frames the model in the viewport rect: fits the model's height
     * (GoldSrc Z size, GL up) against the vertical FOV and its footprint against the
     * aspect-corrected horizontal FOV, with a small margin. The old bounding-sphere
     * formula placed the camera roughly 2.4x the largest dimension away, which made
     * upright characters look tiny.
     */
    private fun fitDistance(size: Vec3): Float {
        val fovTan = 0.41421356f
        val upSize = size.z.coerceAtLeast(1f)
        val flatSize = max(size.x, size.y).coerceAtLeast(1f)
        val distForHeight = (upSize * 0.5f) / fovTan
        val distForWidth = (flatSize * 0.5f) / (fovTan * aspect.coerceAtLeast(0.05f))
        return max(distForHeight, distForWidth) * 1.18f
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
        userZoomed = true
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
