package dev.hlmv.app

import dev.hlmv.app.render.OrbitCamera
import dev.hlmv.core.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitCameraTest {

    private fun characterBounds() = arrayOf(
        Vec3(-20f, -20f, 0f),
        Vec3(20f, 20f, 72f)
    )

    @Test
    fun resetFramesCharacterCloseEnoughToFillViewport() {
        val camera = OrbitCamera()
        camera.reset(characterBounds())
        // Height fit: (72/2)/tan(22.5°) * 1.18 ~= 103. The old bounding-sphere
        // formula put the camera ~175 away for this model, making it tiny.
        assertTrue("distance=${camera.distance}", camera.distance in 85f..120f)
        assertEquals(160f, camera.yaw, 0.001f)
        assertEquals(12f, camera.pitch, 0.001f)
    }

    @Test
    fun portraitAspectRefitsFartherThanLandscape() {
        val camera = OrbitCamera()
        camera.reset(characterBounds())
        val squareDistance = camera.distance

        camera.onAspectChanged(0.5f)
        assertTrue("distance=${camera.distance}", camera.distance > squareDistance)
    }
}
