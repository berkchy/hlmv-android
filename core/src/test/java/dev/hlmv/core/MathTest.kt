package dev.hlmv.core

import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

class MathTest {

    @Test
    fun vec3CrossDotAndNormalize() {
        val x = Vec3(1f, 0f, 0f)
        val y = Vec3(0f, 1f, 0f)
        assertEquals(Vec3(0f, 0f, 1f), x.cross(y))
        assertEquals(0f, x.dot(y), 1e-6f)
        assertEquals(5f, Vec3(3f, 4f, 0f).length(), 1e-6f)
        val n = Vec3(3f, 4f, 0f).normalized()
        assertEquals(1f, n.length(), 1e-6f)
        assertEquals(Vec3.ZERO, Vec3.ZERO.normalized())
    }

    @Test
    fun vec3LerpMidpoint() {
        val mid = Vec3.lerp(Vec3(0f, 0f, 0f), Vec3(10f, 20f, 30f), 0.5f)
        assertEquals(Vec3(5f, 10f, 15f), mid)
    }

    @Test
    fun identityLeavesPointUnchanged() {
        val p = Vec3(1f, -2f, 3.5f)
        assertEquals(p, Mat4.identity().transformPoint(p))
    }

    @Test
    fun goldSrcToGlBasisSwapsYAndZWithSign() {
        val out = Mat4.basisGoldSrcToGl().transformPoint(Vec3(1f, 2f, 3f))
        assertEquals(Vec3(1f, 3f, -2f), out)
    }

    @Test
    fun matrixMultiplyByIdentityIsNeutral() {
        val m = Mat4.basisGoldSrcToGl()
        val product = Mat4.identity() * m
        for (i in 0 until 16) {
            assertEquals(m.m[i], product.m[i], 1e-6f)
        }
    }

    @Test
    fun perspectiveFocalLengthForNinetyDegreeFov() {
        // f = 1 / tan(fov/2); tan(45°) = 1, so m[5] must be ~1.
        val p = Mat4.perspective(Math.PI.toFloat() / 2f, aspect = 2f, near = 0.1f, far = 100f)
        assertEquals(1f, p.m[5], 1e-4f)
        assertEquals(0.5f, p.m[0], 1e-4f)
    }
}
