package dev.hlmv.app.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.Texture
import dev.hlmv.core.texture.TextureQuantizer
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

class ModelRenderer : GLSurfaceView.Renderer {
    val camera = OrbitCamera()

    @Volatile
    var scene: Scene? = null

    @Volatile
    var viewmodelMode = false

    @Volatile
    var viewmodelFov = 90f

    @Volatile
    var viewmodelOffsets = Vec3.ZERO

    @Volatile
    var surfaceSize: (() -> Pair<Int, Int>?)? = null

    @Volatile
    var modelViewportWidthPx: (() -> Int)? = null

    /** Height in px occupied by bottom chrome (transport + sheet), from the surface's bottom edge. */
    @Volatile
    var modelViewportBottomPx: (() -> Int)? = null

    private var meshProgram = 0
    private var lineProgram = 0
    private var gridProgram = 0
    private var axisProgram = 0
    private var wireProgram = 0
    private var ubo = 0
    private var uMvpMesh = 0
    private var uLight = 0
    private var uMode = 0
    private var uAlphaTest = 0
    private var uFullbright = 0
    private var uFlatShade = 0
    private var uChrome = 0
    private var uCamPos = 0
    private var uTex = 0
    private var uMvpLine = 0
    private var uColor = 0
    private var uMvpGrid = 0
    private var uCenterGrid = 0
    private var uGridY = 0
    private var uGridExtent = 0
    private var uGridStep = 0
    private var uMajorStep = 0
    private var uGridLineWidth = 0
    private var uMinorColor = 0
    private var uMajorColor = 0
    private var uMvpAxis = 0
    private var uAxisColor = 0
    private var uViewport = 0
    private var uAxisLineWidth = 0
    private var uMvpWire = 0
    private var uWireColor = 0

    private var width = 1
    private var height = 1
    private var modelWidth = 1
    private var aspect = 1f

    private var batches = ArrayList<BatchGpu>()
    private var uploadedMesh: dev.hlmv.core.render.MeshBuilder.BuiltMesh? = null
    private var uploadedTextureVersion = -1
    private var textureHandles = IntArray(0)
    private var textureFlags = IntArray(0)
    private var fallbackTexture = 0

    private var boneVbo = 0
    private var hitboxVbo = 0
    private var attachmentVbo = 0
    private var boneCount = 0
    private var hitboxCount = 0
    private var attachmentCount = 0
    private var uploadedOverlayScene: Scene? = null

    private var gridVao = 0
    private var gridVbo = 0
    private var axisVao = 0
    private var axisXbo = 0
    private var axisYbo = 0
    private var axisZbo = 0
    private var lineVao = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.078f, 0.070f, 0.063f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glClearDepthf(1.0f)
        GLES30.glDepthRangef(0.0f, 1.0f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        meshProgram = buildProgram(Shaders.MESH_VERT, Shaders.MESH_FRAG, "mesh")
        lineProgram = buildProgram(Shaders.LINE_VERT, Shaders.LINE_FRAG, "line")
        gridProgram = buildProgram(Shaders.GRID_VERT, Shaders.GRID_FRAG, "grid")
        axisProgram = buildProgram(Shaders.AXIS_LINE_VERT, Shaders.AXIS_LINE_FRAG, "axis")
        wireProgram = buildProgram(Shaders.WIRE_VERT, Shaders.LINE_FRAG, "wire")
        uMvpMesh = GLES30.glGetUniformLocation(meshProgram, "uMvp")
        uLight = GLES30.glGetUniformLocation(meshProgram, "uLight")
        uMode = GLES30.glGetUniformLocation(meshProgram, "uMode")
        uAlphaTest = GLES30.glGetUniformLocation(meshProgram, "uAlphaTest")
        uFullbright = GLES30.glGetUniformLocation(meshProgram, "uFullbright")
        uFlatShade = GLES30.glGetUniformLocation(meshProgram, "uFlatShade")
        uChrome = GLES30.glGetUniformLocation(meshProgram, "uChrome")
        uCamPos = GLES30.glGetUniformLocation(meshProgram, "uCamPos")
        uTex = GLES30.glGetUniformLocation(meshProgram, "uTex")
        uMvpLine = GLES30.glGetUniformLocation(lineProgram, "uMvp")
        uColor = GLES30.glGetUniformLocation(lineProgram, "uColor")
        uMvpGrid = GLES30.glGetUniformLocation(gridProgram, "uMvp")
        uCenterGrid = GLES30.glGetUniformLocation(gridProgram, "uCenter")
        uGridY = GLES30.glGetUniformLocation(gridProgram, "uGridY")
        uGridExtent = GLES30.glGetUniformLocation(gridProgram, "uGridExtent")
        uGridStep = GLES30.glGetUniformLocation(gridProgram, "uGridStep")
        uMajorStep = GLES30.glGetUniformLocation(gridProgram, "uMajorStep")
        uGridLineWidth = GLES30.glGetUniformLocation(gridProgram, "uLineWidthPx")
        uMinorColor = GLES30.glGetUniformLocation(gridProgram, "uMinorColor")
        uMajorColor = GLES30.glGetUniformLocation(gridProgram, "uMajorColor")
        uMvpAxis = GLES30.glGetUniformLocation(axisProgram, "uMvp")
        uAxisColor = GLES30.glGetUniformLocation(axisProgram, "uColor")
        uViewport = GLES30.glGetUniformLocation(axisProgram, "uViewport")
        uAxisLineWidth = GLES30.glGetUniformLocation(axisProgram, "uLineWidthPx")
        uMvpWire = GLES30.glGetUniformLocation(wireProgram, "uMvp")
        uWireColor = GLES30.glGetUniformLocation(wireProgram, "uColor")

        createUbo()
        createFallbackTexture()
        createStaticLines()

        uploadedMesh = null
        uploadedTextureVersion = -1
        uploadedOverlayScene = null
        textureHandles = IntArray(0)
        textureFlags = IntArray(0)
        batches = ArrayList()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w)
        height = max(1, h)
        updateViewportRect()
        GLES30.glViewport(0, 0, width, height)
    }

    private fun updateViewportRect() {
        modelWidth = modelViewportWidthPx?.invoke()?.coerceIn(1, width) ?: width
        val bottom = modelViewportBottomPx?.invoke()?.coerceIn(0, height - 1) ?: 0
        val modelHeight = (height - bottom).coerceAtLeast(1)
        aspect = modelWidth.toFloat() / modelHeight.toFloat()
        camera.onAspectChanged(aspect)
        GLES30.glViewport(0, bottom, modelWidth, modelHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        surfaceSize?.invoke()?.let { (w, h) ->
            if (w != width || h != height) {
                width = w
                height = h
            }
        }
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val s = scene ?: return
        uploadMeshIfNeeded(s)
        uploadTexturesIfNeeded(s)
        uploadBones(s)
        uploadOverlaysIfNeeded(s)

        updateViewportRect()

        val mvp = currentMvp()
        if (s.showGrid) drawGrid(mvp)
        if (s.showBones) drawLines(boneVbo, boneCount, mvp, 1f, 0.85f, 0.25f, 1f)
        if (s.showHitboxes) drawLines(hitboxVbo, hitboxCount, mvp, 1f, 0.25f, 0.25f, 0.9f)
        if (s.showAttachments) drawLines(attachmentVbo, attachmentCount, mvp, 0.25f, 0.9f, 1f, 1f)
        if (s.drawMesh) drawMesh(s, mvp, currentEye())
        if (s.wireframe) drawWireframe(s, mvp)
    }

    private fun currentMvp(): Mat4 {
        val near: Float
        val far: Float
        if (viewmodelMode) {
            near = 0.08f
            far = 8192f
        } else {
            val gridExtent = camera.gridExtent.coerceAtLeast(1f)
            near = max(0.05f, camera.distance * 0.001f)
            far = max(16f, camera.distance + camera.worldExtent + gridExtent * 1.5f + 128f)
        }
        val fov = if (viewmodelMode) viewmodelFov else 45f
        val projection = Mat4.perspective(Math.toRadians(fov.toDouble()).toFloat(), aspect, near, far)
        val view = if (viewmodelMode) viewmodelViewMatrix() else camera.viewMatrix()
        return projection * view
    }

    private fun currentEye(): Vec3 = if (viewmodelMode) viewmodelEye() else camera.eye()

    // Offset semantics (Rig tab sliders): Right/Up shift the weapon on screen,
    // Forward moves the camera along the barrel. The camera looks down the barrel
    // (-Z in GL space, i.e. GoldSrc +Y after the basis transform) from behind and
    // slightly left/above, so the weapon sits bottom-right like a FPS viewmodel.
    private fun viewmodelEye(): Vec3 {
        val o = viewmodelOffsets
        return Vec3(-o.x, -o.y, -o.z)
    }

    private fun viewmodelViewMatrix(): Mat4 {
        val eye = viewmodelEye()
        return Mat4.lookAt(eye, eye + Vec3(0f, 0f, -100f), Vec3.UP)
    }

    private fun createUbo() {
        val arr = IntArray(1)
        GLES30.glGenBuffers(1, arr, 0)
        ubo = arr[0]
        GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, ubo)
        GLES30.glBufferData(GLES30.GL_UNIFORM_BUFFER, MAX_BONES * 64, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 0, ubo)
        val block = GLES30.glGetUniformBlockIndex(meshProgram, "Bones")
        if (block >= 0) GLES30.glUniformBlockBinding(meshProgram, block, 0)
        val wireBlock = GLES30.glGetUniformBlockIndex(wireProgram, "Bones")
        if (wireBlock >= 0) GLES30.glUniformBlockBinding(wireProgram, wireBlock, 0)
    }

    private fun createFallbackTexture() {
        val arr = IntArray(1)
        GLES30.glGenTextures(1, arr, 0)
        fallbackTexture = arr[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallbackTexture)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        val white = IntArray(4) { -1 }
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, IntBuffer.wrap(white)
        )
    }

    private fun createStaticLines() {
        val gridCorners = floatArrayOf(
            -1f, -1f, 1f, -1f, -1f, 1f,
            -1f, 1f, 1f, -1f, 1f, 1f
        )
        val gridVaos = IntArray(1)
        GLES30.glGenVertexArrays(1, gridVaos, 0)
        gridVao = gridVaos[0]
        GLES30.glBindVertexArray(gridVao)
        val gv = IntArray(1)
        GLES30.glGenBuffers(1, gv, 0)
        gridVbo = gv[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, gridVbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, gridCorners.size * 4,
            FloatBuffer.wrap(gridCorners), GLES30.GL_STATIC_DRAW
        )
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glBindVertexArray(0)

        val axisVaos = IntArray(1)
        GLES30.glGenVertexArrays(1, axisVaos, 0)
        axisVao = axisVaos[0]
        val av = IntArray(3)
        GLES30.glGenBuffers(3, av, 0)
        GLES30.glBindVertexArray(axisVao)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 32, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, 32, 28)
        axisXbo = av[0]
        axisYbo = av[1]
        axisZbo = av[2]
        val length = 1024f
        uploadAxis(axisXbo, Vec3.ZERO, Vec3(length, 0f, 0f))
        uploadAxis(axisYbo, Vec3.ZERO, Vec3(0f, length, 0f))
        uploadAxis(axisZbo, Vec3.ZERO, Vec3(0f, 0f, length))
        GLES30.glBindVertexArray(0)

        val ov = IntArray(3)
        GLES30.glGenBuffers(3, ov, 0)
        boneVbo = ov[0]
        hitboxVbo = ov[1]
        attachmentVbo = ov[2]

        val lv = IntArray(1)
        GLES30.glGenVertexArrays(1, lv, 0)
        lineVao = lv[0]
        GLES30.glBindVertexArray(lineVao)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glBindVertexArray(0)
    }

    private fun uploadAxis(vbo: Int, start: Vec3, end: Vec3) {
        val out = FloatArray(48)
        var i = 0
        fun vertex(endSide: Float, side: Float) {
            out[i++] = start.x; out[i++] = start.y; out[i++] = start.z
            out[i++] = end.x; out[i++] = end.y; out[i++] = end.z
            out[i++] = side; out[i++] = endSide
        }
        vertex(0f, -1f)
        vertex(0f, 1f)
        vertex(1f, -1f)
        vertex(1f, -1f)
        vertex(0f, 1f)
        vertex(1f, 1f)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, out.size * 4,
            FloatBuffer.wrap(out), GLES30.GL_STATIC_DRAW
        )
    }

    private fun uploadMeshIfNeeded(s: Scene) {
        if (s.mesh === uploadedMesh) return
        deleteBatches()
        batches = ArrayList(s.mesh.batches.size)
        for (batch in s.mesh.batches) {
            batches.add(createBatch(batch))
        }
        uploadedMesh = s.mesh
    }

    private fun createBatch(batch: dev.hlmv.core.render.MeshBuilder.DrawBatch): BatchGpu {
        val vaoArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        val vao = vaoArr[0]
        GLES30.glBindVertexArray(vao)

        val vboArr = IntArray(1)
        GLES30.glGenBuffers(1, vboArr, 0)
        val vbo = vboArr[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, batch.vertices.size * 4,
            FloatBuffer.wrap(batch.vertices), GLES30.GL_STATIC_DRAW
        )

        val stride = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 32)

        val eboArr = IntArray(1)
        GLES30.glGenBuffers(1, eboArr, 0)
        val lineEbo = eboArr[0]
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, lineEbo)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER, batch.lineIndices.size * 4,
            IntBuffer.wrap(batch.lineIndices), GLES30.GL_STATIC_DRAW
        )

        GLES30.glBindVertexArray(0)
        return BatchGpu(vao, vbo, lineEbo, batch.vertexCount, batch.lineIndices.size, batch.textureIndex)
    }

    private fun deleteBatches() {
        if (batches.isEmpty()) return
        val vaos = IntArray(batches.size) { batches[it].vao }
        val vbos = IntArray(batches.size * 2) { i ->
            val b = batches[i / 2]
            if (i % 2 == 0) b.vbo else b.lineEbo
        }
        GLES30.glDeleteVertexArrays(batches.size, vaos, 0)
        GLES30.glDeleteBuffers(batches.size * 2, vbos, 0)
        batches = ArrayList()
    }

    private fun uploadTexturesIfNeeded(s: Scene) {
        if (s.textureVersion == uploadedTextureVersion) return
        if (textureHandles.isNotEmpty()) {
            GLES30.glDeleteTextures(textureHandles.size, textureHandles, 0)
        }
        val count = s.textures.size
        textureHandles = IntArray(count)
        textureFlags = IntArray(count)
        if (count > 0) {
            GLES30.glGenTextures(count, textureHandles, 0)
            for (i in 0 until count) {
                val tex = s.textures[i]
                textureFlags[i] = tex.flags
                val rgba = TextureQuantizer.rgbaBytes(tex)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureHandles[i])
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                val mip = tex.isNoMips
                GLES30.glTexParameteri(
                    GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
                    if (mip) GLES30.GL_LINEAR else GLES30.GL_LINEAR_MIPMAP_LINEAR
                )
                val direct = java.nio.ByteBuffer.allocateDirect(rgba.size)
                    .order(java.nio.ByteOrder.nativeOrder())
                direct.put(rgba)
                direct.position(0)
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, tex.width, tex.height, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, direct
                )
                if (!mip) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            }
        }
        uploadedTextureVersion = s.textureVersion
    }

    private fun uploadBones(s: Scene) {
        val data = FloatArray(MAX_BONES * 16)
        for (i in 0 until MAX_BONES) {
            val base = i * 16
            data[base] = 1f
            data[base + 5] = 1f
            data[base + 10] = 1f
            data[base + 15] = 1f
        }
        val count = minOf(s.boneMatrices.size, MAX_BONES * 16)
        if (count > 0) System.arraycopy(s.boneMatrices, 0, data, 0, count)
        GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, ubo)
        GLES30.glBufferSubData(
            GLES30.GL_UNIFORM_BUFFER, 0, data.size * 4,
            FloatBuffer.wrap(data)
        )
        GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 0, ubo)
    }

    private fun uploadOverlaysIfNeeded(s: Scene) {
        if (s === uploadedOverlayScene) return
        boneCount = uploadLineBuffer(boneVbo, s.boneLines)
        hitboxCount = uploadLineBuffer(hitboxVbo, s.hitboxLines)
        attachmentCount = uploadLineBuffer(attachmentVbo, s.attachmentLines)
        uploadedOverlayScene = s
    }

    private fun uploadLineBuffer(vbo: Int, data: FloatArray): Int {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, data.size * 4,
            if (data.isEmpty()) null else FloatBuffer.wrap(data), GLES30.GL_DYNAMIC_DRAW
        )
        return data.size / 3
    }

    private fun drawGrid(mvp: Mat4) {
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(gridProgram)
        GLES30.glUniformMatrix4fv(uMvpGrid, 1, false, mvp.m, 0)
        GLES30.glUniform3f(uCenterGrid, camera.target.x, camera.target.y, camera.target.z)
        GLES30.glUniform1f(uGridY, camera.gridY)
        GLES30.glUniform1f(uGridExtent, camera.gridExtent)
        GLES30.glUniform1f(uGridStep, camera.gridStep.coerceAtLeast(0.25f))
        GLES30.glUniform1f(uMajorStep, camera.gridStep.coerceAtLeast(0.25f) * 8f)
        GLES30.glUniform1f(uGridLineWidth, 1.0f)
        GLES30.glUniform4f(uMinorColor, 0.22f, 0.27f, 0.34f, 0.55f)
        GLES30.glUniform4f(uMajorColor, 0.32f, 0.39f, 0.49f, 0.78f)
        GLES30.glBindVertexArray(gridVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)

        val axisLength = camera.worldExtent.coerceAtLeast(1f)
        val lengthScale = axisLength / 1024f
        GLES30.glUseProgram(axisProgram)
        GLES30.glUniformMatrix4fv(uMvpAxis, 1, false, mvp.m, 0)
        GLES30.glUniform2f(uViewport, width.toFloat(), height.toFloat())
        GLES30.glUniform1f(uAxisLineWidth, 1.5f)
        GLES30.glBindVertexArray(axisVao)
        if (lengthScale != 1f) rebuildAxes(axisLength)
        drawAxis(axisXbo, 0.85f, 0.25f, 0.25f, 1f)
        drawAxis(axisYbo, 0.3f, 0.85f, 0.35f, 1f)
        drawAxis(axisZbo, 0.3f, 0.5f, 1f, 1f)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
    }

    private fun rebuildAxes(length: Float) {
        uploadAxis(axisXbo, Vec3.ZERO, Vec3(length, 0f, 0f))
        setAxisAttributes(axisXbo)
        uploadAxis(axisYbo, Vec3.ZERO, Vec3(0f, length, 0f))
        setAxisAttributes(axisYbo)
        uploadAxis(axisZbo, Vec3.ZERO, Vec3(0f, 0f, length))
        setAxisAttributes(axisZbo)
    }

    private fun drawAxis(vbo: Int, r: Float, g: Float, b: Float, a: Float) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        setAxisAttributes(vbo)
        GLES30.glUniform4f(uAxisColor, r, g, b, a)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
    }

    private fun setAxisAttributes(vbo: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 32, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, 32, 28)
    }

    private fun drawArrayLines(vbo: Int, count: Int) {
        drawArrayLinesOffset(vbo, count, 0)
    }

    private fun drawArrayLinesOffset(vbo: Int, count: Int, offsetVertices: Int) {
        GLES30.glBindVertexArray(lineVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glDrawArrays(GLES30.GL_LINES, offsetVertices, count)
        GLES30.glBindVertexArray(0)
    }

    private fun drawLines(vbo: Int, count: Int, mvp: Mat4, r: Float, g: Float, b: Float, a: Float) {
        if (count <= 0) return
        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(uMvpLine, 1, false, mvp.m, 0)
        GLES30.glUniform4f(uColor, r, g, b, a)
        drawArrayLines(vbo, count)
    }

    private fun drawMesh(s: Scene, mvp: Mat4, eye: Vec3) {
        val offsetWireframe = s.wireframe
        if (offsetWireframe) {
            GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
            GLES30.glPolygonOffset(1.0f, 1.0f)
        }
        GLES30.glUseProgram(meshProgram)
        GLES30.glUniformMatrix4fv(uMvpMesh, 1, false, mvp.m, 0)
        GLES30.glUniform3f(uLight, -0.35f, 0.8f, 0.5f)
        GLES30.glUniform3f(uCamPos, eye.x, eye.y, eye.z)
        GLES30.glUniform1i(uMode, if (s.mode == 1) 1 else 0)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        for (batch in batches) {
            val flags = if (batch.textureIndex in textureFlags.indices) textureFlags[batch.textureIndex] else 0
            val masked = (flags and Texture.FLAG_MASKED) != 0
            val alpha = (flags and Texture.FLAG_ALPHA) != 0
            val additive = (flags and Texture.FLAG_ADDITIVE) != 0
            GLES30.glUniform1f(uAlphaTest, if (masked) 1f else 0f)
            GLES30.glUniform1f(
                uFullbright,
                if ((flags and Texture.FLAG_FULLBRIGHT) != 0) 1f else 0f
            )
            GLES30.glUniform1f(
                uFlatShade,
                if ((flags and Texture.FLAG_FLATSHADE) != 0) 1f else 0f
            )
            GLES30.glUniform1f(
                uChrome,
                if ((flags and Texture.FLAG_CHROME) != 0) 1f else 0f
            )
            if (additive) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            } else if (masked || alpha) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            } else {
                GLES30.glDisable(GLES30.GL_BLEND)
            }
            val tex = when {
                textureHandles.isEmpty() -> fallbackTexture
                batch.textureIndex in textureHandles.indices -> textureHandles[batch.textureIndex]
                else -> fallbackTexture
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
            GLES30.glBindVertexArray(batch.vao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, batch.triVertices)
        }
        GLES30.glBindVertexArray(0)
        if (offsetWireframe) GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun drawWireframe(s: Scene, mvp: Mat4) {
        GLES30.glUseProgram(wireProgram)
        GLES30.glUniformMatrix4fv(uMvpWire, 1, false, mvp.m, 0)
        GLES30.glUniform4f(uWireColor, 0.9f, 0.92f, 1f, 0.65f)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        for (batch in batches) {
            GLES30.glBindVertexArray(batch.vao)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, batch.lineEbo)
            GLES30.glDrawElements(GLES30.GL_LINES, batch.lineIndices, GLES30.GL_UNSIGNED_INT, 0)
        }
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun buildProgram(vertex: String, fragment: String, label: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertex, "$label-vertex")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragment, "$label-fragment")
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("HLMV", "Link failed for $label: ${GLES30.glGetProgramInfoLog(program)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, source: String, label: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("HLMV", "Compile failed for $label: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    private class BatchGpu(
        val vao: Int,
        val vbo: Int,
        val lineEbo: Int,
        val triVertices: Int,
        val lineIndices: Int,
        val textureIndex: Int
    )

    companion object {
        private const val MAX_BONES = 256
    }
}
