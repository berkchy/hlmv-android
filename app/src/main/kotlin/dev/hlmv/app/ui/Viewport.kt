package dev.hlmv.app.ui

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.render.ModelRenderer
import dev.hlmv.app.render.OrbitCamera
import dev.hlmv.core.math.Vec3
import kotlin.math.abs
import kotlin.math.hypot

@Composable
fun Viewport(
    vm: MdlViewModel,
    modifier: Modifier = Modifier,
    modelViewportBottom: Dp = Dp.Unspecified,
    showOrientationGizmo: Boolean = true,
    cameraResetRequest: Int = 0
) {
    val state = vm.state
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val renderer = remember { ModelRenderer() }
    renderer.modelViewportWidthPx = null
    renderer.modelViewportBottomPx = if (modelViewportBottom == Dp.Unspecified) {
        null
    } else {
        { (modelViewportBottom.value * density).toInt().coerceAtLeast(0) }
    }
    val scene = remember(
        state.document,
        state.textureDocument,
        state.sequenceIndex,
        vm.frame,
        state.selection,
        state.skinFamily,
        state.mode,
        state.showBones,
        state.showHitboxes,
        state.showAttachments,
        state.showGrid,
        state.textureVersion,
        state.revision,
        state.blend0,
        state.blend1,
        state.loop,
        state.lockRootMotion,
        vm.playing
    ) {
        vm.buildScene()
    }
    val glView = remember {
        RenderSurfaceView(context, renderer).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 24, 8)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setOnTouchListener(
                TouchHandler(renderer.camera, { vm.cameraFrame() }) { requestRender() }
            )
        }
    }

    fun resetCamera() {
        vm.cameraFrame()?.let { (bounds, facing) -> renderer.camera.reset(bounds, facing) }
        vm.resetViewmodelCamera()
        glView.requestRender()
    }

    Box(modifier = modifier.background(Color(0xFF141210))) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize(),
            update = { it.requestLayout() }
        )
        if (showOrientationGizmo && state.document != null) {
            LiveOrientationGizmo(
                camera = renderer.camera,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            )
        }
    }

    LaunchedEffect(scene) {
        if (scene != null) {
            renderer.scene = scene
            glView.requestRender()
        }
    }

    LaunchedEffect(state.document) {
        vm.cameraFrame()?.let { (bounds, facing) ->
            renderer.camera.reset(bounds, facing)
            glView.requestRender()
        }
    }

    LaunchedEffect(cameraResetRequest) {
        if (cameraResetRequest > 0) resetCamera()
    }

    LaunchedEffect(
        state.viewmodelCamera,
        state.viewmodelFov,
        state.viewmodelOffsetX,
        state.viewmodelOffsetY,
        state.viewmodelOffsetZ
    ) {
        renderer.viewmodelMode = state.viewmodelCamera
        renderer.viewmodelFov = state.viewmodelFov
        renderer.viewmodelOffsets = Vec3(
            state.viewmodelOffsetX,
            state.viewmodelOffsetY,
            state.viewmodelOffsetZ
        )
        glView.requestRender()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(glView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                Lifecycle.Event.ON_RESUME -> {
                    glView.onResume()
                    glView.requestLayout()
                    glView.invalidate()
                    glView.queueEvent { glView.requestRender() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }
}

private class RenderSurfaceView(context: Context, renderer: ModelRenderer) : GLSurfaceView(context) {
    init {
        renderer.surfaceSize = {
            val frame = holder.surfaceFrame
            if (frame.width() > 0 && frame.height() > 0) frame.width() to frame.height() else null
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        super.surfaceChanged(holder, format, width, height)
        queueEvent { requestRender() }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) {
            requestLayout()
            invalidate()
            queueEvent { requestRender() }
        }
    }
}

/** Polls camera yaw/pitch per frame and redraws the gizmo in step with orbit input. */
@Composable
private fun LiveOrientationGizmo(camera: OrbitCamera, modifier: Modifier = Modifier) {
    var angles by remember { mutableStateOf(camera.yaw to camera.pitch) }
    LaunchedEffect(camera) {
        while (true) {
            withFrameNanos { }
            val current = camera.yaw to camera.pitch
            if (current != angles) angles = current
        }
    }
    OrientationGizmo(
        yawDegrees = angles.first,
        pitchDegrees = angles.second,
        modifier = modifier
    )
}

data class RenderMode(val name: String, val mode: Int)

val renderModes = listOf(
    RenderMode("Textured", 0),
    RenderMode("Wireframe", 2),
    RenderMode("Flat", 1),
    RenderMode("Texture+Wire", 3)
)

fun modeName(mode: Int): String = renderModes.firstOrNull { it.mode == mode }?.name ?: "Textured"

private class TouchHandler(
    private val camera: OrbitCamera,
    private val boundsProvider: () -> Pair<Array<Vec3>, Vec3>?,
    private val requestRender: () -> Unit
) : View.OnTouchListener {
    private var lastX = 0f
    private var lastY = 0f
    private var lastDistance = 0f
    private var lastCenterX = 0f
    private var lastCenterY = 0f
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f

    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x
                lastY = e.y
                lastDistance = 0f
                val now = System.currentTimeMillis()
                if (now - lastTapTime < 320 && abs(e.x - lastTapX) < 70f && abs(e.y - lastTapY) < 70f) {
                    boundsProvider()?.let { (bounds, facing) -> camera.reset(bounds, facing) }
                    requestRender()
                }
                lastTapTime = now
                lastTapX = e.x
                lastTapY = e.y
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.pointerCount >= 2) {
                    lastDistance = pointerDistance(e)
                    lastCenterX = pointerCenterX(e)
                    lastCenterY = pointerCenterY(e)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val d = pointerDistance(e)
                    if (lastDistance > 0f && d > 0f) camera.zoom(d / lastDistance)
                    val cx = pointerCenterX(e)
                    val cy = pointerCenterY(e)
                    camera.pan(cx - lastCenterX, cy - lastCenterY)
                    lastDistance = d
                    lastCenterX = cx
                    lastCenterY = cy
                } else {
                    camera.orbit(e.x - lastX, e.y - lastY)
                    lastX = e.x
                    lastY = e.y
                }
                requestRender()
            }
            MotionEvent.ACTION_POINTER_UP -> {
                lastDistance = 0f
                val remaining = if (e.actionIndex == 0) 1 else 0
                if (remaining < e.pointerCount) {
                    lastX = e.getX(remaining)
                    lastY = e.getY(remaining)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastDistance = 0f
            }
        }
        return true
    }

    private fun pointerDistance(e: MotionEvent): Float =
        hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))

    private fun pointerCenterX(e: MotionEvent): Float = (e.getX(0) + e.getX(1)) * 0.5f

    private fun pointerCenterY(e: MotionEvent): Float = (e.getY(0) + e.getY(1)) * 0.5f
}
