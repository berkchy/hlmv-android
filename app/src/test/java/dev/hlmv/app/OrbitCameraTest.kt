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
        // Default facing +Y (GoldSrc) rotated -25 degrees for a three-quarter view.
        assertEquals(155f, camera.yaw, 1f)
        assertEquals(12f, camera.pitch, 0.001f)
    }

    @Test
    fun resetAlignsCameraWithModelFacingDirection() {
        val camera = OrbitCamera()

        // Model authored facing +X (GoldSrc): camera starts in front of it,
        // offset by the same -25 degree three-quarter turn.
        camera.reset(characterBounds(), Vec3(1f, 0f, 0f))
        assertEquals(65f, camera.yaw, 1f)

        // Model facing -Y (backwards convention): camera goes to the other side.
        camera.reset(characterBounds(), Vec3(0f, -1f, 0f))
        assertEquals(-25f, camera.yaw, 1f)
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
