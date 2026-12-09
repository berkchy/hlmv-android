package dev.hlmv.app

import android.content.ContentResolver
import android.content.Context

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.documentfile.provider.DocumentFile
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.hlmv.app.render.Scene
import dev.hlmv.app.util.Saf
import dev.hlmv.app.util.TextureImages
import dev.hlmv.core.anim.AnimationEvaluator
import dev.hlmv.core.compiler.BmpReader
import dev.hlmv.core.compiler.CompileLog
import dev.hlmv.core.compiler.GoldSrcMdlCompiler
import dev.hlmv.core.compiler.QcParser
import dev.hlmv.core.compiler.TextureImage
import dev.hlmv.core.math.Mat4
import dev.hlmv.core.math.Vec3
import dev.hlmv.core.model.MdlModel
import dev.hlmv.core.model.Texture
import dev.hlmv.core.parser.MdlParser
import dev.hlmv.core.render.MeshBuilder
import dev.hlmv.core.render.OverlayBuilder
import dev.hlmv.core.texture.TextureQuantizer
import dev.hlmv.core.writer.DecompiledFile
import dev.hlmv.core.writer.DecompileResult
import dev.hlmv.core.writer.GoldSrcDecompiler
import dev.hlmv.core.writer.MdlDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val VIEWMODEL_DEFAULT_OFFSET_X = 6.5f
private const val VIEWMODEL_DEFAULT_OFFSET_Y = -4.5f
private const val VIEWMODEL_DEFAULT_OFFSET_Z = -9f

data class HlmvUiState(
    val document: MdlDocument? = null,
    val textureDocument: MdlDocument? = null,
    val selection: List<Int> = emptyList(),
    val skinFamily: Int = 0,
    val sequenceIndex: Int = 0,
    val speed: Float = 1f,
    val loop: Boolean = true,
    val blend0: Float = 0.5f,
    val blend1: Float = 0.5f,
    val mode: Int = 0,
    val viewmodelCamera: Boolean = false,
    val viewmodelFov: Float = 90f,
    val viewmodelOffsetX: Float = VIEWMODEL_DEFAULT_OFFSET_X,
    val viewmodelOffsetY: Float = VIEWMODEL_DEFAULT_OFFSET_Y,
    val viewmodelOffsetZ: Float = VIEWMODEL_DEFAULT_OFFSET_Z,
    val lockRootMotion: Boolean = false,
    val showBones: Boolean = false,
    val showHitboxes: Boolean = false,
    val showAttachments: Boolean = false,
    val showGrid: Boolean = true,
    val selectedTexture: Int = 0,
    val textureVersion: Int = 0,
    val revision: Int = 0,
    val dirty: Boolean = false,
    val loading: Boolean = false,
    val message: String? = null,
    val warnings: List<String> = emptyList(),
    val decompiling: Boolean = false,
    val decompileProgress: Float = 0f,
    val decompileMessage: String? = null,
    val compiling: Boolean = false,
    val compileProgress: Float = 0f,
    val compileLogs: List<String> = emptyList(),
    val compileMessage: String? = null
)

class MdlViewModel : ViewModel() {
    var state by mutableStateOf(HlmvUiState())
        private set
    var frame by mutableFloatStateOf(0f)
        private set
    var playing by mutableStateOf(false)
        private set

    private var meshCache: MeshBuilder.BuiltMesh? = null
    private var meshKeyDoc: MdlDocument? = null
    private var meshKeyTex: MdlDocument? = null
    private var meshKeySelection: List<Int> = emptyList()
    private var meshKeySkin = -1
    private var originalBones: List<FloatArray> = emptyList()

    val model: MdlModel? get() = state.document?.model
    val textures: List<Texture> get() = renderTextures()
    val currentSequence get() = model?.sequences?.getOrNull(state.sequenceIndex)
    val maxFrame: Float get() = ((currentSequence?.numFrames ?: 1) - 1).coerceAtLeast(0).toFloat()

    fun openModel(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            state = state.copy(loading = true, message = null)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Saf.takeReadPermission(resolver, uri)
                    val bytes = Saf.readBytes(resolver, uri)
                    val name = Saf.displayName(resolver, uri)
                    val parsed = MdlParser.parse(bytes)
                    Triple(bytes, name, parsed)
                }
            }
            result.fold(
                onSuccess = { (bytes, name, parsed) ->
                    val doc = MdlDocument(parsed, bytes, name)
                    CrashState.setLastLoadedMdl(doc.displayName)
                    originalBones = parsed.bones.map { it.value.copyOf() }
                    meshCache = null
                    frame = 0f
                    playing = true
                    val external = parsed.textures.isEmpty()
                    val isViewmodel = name.substringAfterLast('/').lowercase().startsWith("v_")
                    state = state.copy(
                        document = doc,
                        textureDocument = null,
                        selection = List(parsed.bodyParts.size) { 0 },
                        skinFamily = 0,
                        sequenceIndex = 0,
                        selectedTexture = 0,
                        viewmodelCamera = isViewmodel,
                        viewmodelFov = 90f,
                        viewmodelOffsetX = VIEWMODEL_DEFAULT_OFFSET_X,
                        viewmodelOffsetY = VIEWMODEL_DEFAULT_OFFSET_Y,
                        viewmodelOffsetZ = VIEWMODEL_DEFAULT_OFFSET_Z,
                        lockRootMotion = false,
                        revision = state.revision + 1,
                        textureVersion = state.textureVersion + 1,
                        dirty = false,
                        loading = false,
                        warnings = doc.validate(),
                        message = if (external) {
                            "Model uses external textures. Load T.mdl from the Textures tab."
                        } else {
                            "Loaded $name"
                        }
                    )
                },
                onFailure = { t ->
                    state = state.copy(loading = false, message = "Open failed: ${t.message}")
                }
            )
        }
    }

    fun openTextures(resolver: ContentResolver, uri: Uri) {
        val doc = state.document ?: return
        viewModelScope.launch {
            state = state.copy(loading = true, message = null)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Saf.takeReadPermission(resolver, uri)
                    val bytes = Saf.readBytes(resolver, uri)
                    val name = Saf.displayName(resolver, uri)
                    val parsed = MdlParser.parse(bytes)
                    if (parsed.textures.isEmpty()) throw IllegalStateException("No textures in file")
                    Triple(bytes, name, parsed)
                }
            }
            result.fold(
                onSuccess = { (bytes, name, parsed) ->
                    val texDoc = MdlDocument(parsed, bytes, name)
                    meshCache = null
                    state = state.copy(
                        textureDocument = texDoc,
                        selectedTexture = 0,
                        textureVersion = state.textureVersion + 1,
                        revision = state.revision + 1,
                        loading = false,
                        message = "Loaded textures from $name"
                    )
                    if (doc.model.textures.isNotEmpty()) {
                        state = state.copy(message = "Loaded $name (model has internal textures; internal ones are used)")
                    }
                },
                onFailure = { t ->
                    state = state.copy(loading = false, message = "Texture load failed: ${t.message}")
                }
            )
        }
    }

    fun saveMain(resolver: ContentResolver, uri: Uri) {
        val doc = state.document ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = doc.buildBytes()
                    Saf.writeBytes(resolver, uri, bytes)
                    Saf.takeWritePermission(resolver, uri)
                    bytes.size
                }
            }
            result.fold(
                onSuccess = { size ->
                    state = state.copy(dirty = false, message = "Saved ${doc.displayName} ($size bytes)")
                },
                onFailure = { t ->
                    state = state.copy(message = "Save failed: ${t.message}")
                }
            )
        }
    }

    fun saveTextures(resolver: ContentResolver, uri: Uri) {
        val doc = state.textureDocument ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = doc.buildBytes()
                    Saf.writeBytes(resolver, uri, bytes)
                    Saf.takeWritePermission(resolver, uri)
                    bytes.size
                }
            }
            result.fold(
                onSuccess = { size ->
                    state = state.copy(message = "Saved ${doc.displayName} ($size bytes)")
                },
                onFailure = { t ->
                    state = state.copy(message = "Texture save failed: ${t.message}")
                }
            )
        }
    }

    fun consumeMessage() {
        if (state.message != null) state = state.copy(message = null)
    }

    fun notify(text: String) {
        state = state.copy(message = text)
    }

    fun togglePlay() {
        if (!playing && frame >= maxFrame - 0.001f) frame = 0f
        playing = !playing
    }

    fun setPlayback(value: Boolean) {
        playing = value
    }

    fun seek(value: Float) {
        frame = value.coerceIn(0f, maxFrame)
    }

    fun advance(dt: Float) {
        if (!playing) return
        if (!dt.isFinite() || dt <= 0f) return
        val seq = currentSequence ?: return
        val fps = if (seq.fps > 0.01f) seq.fps else 24f
        val max = (seq.numFrames - 1).coerceAtLeast(0).toFloat()
        if (max <= 0f) {
            frame = 0f
            return
        }
        val step = dt.coerceIn(0f, 0.1f) * fps * state.speed
        if (step <= 0f) return
        if (state.loop) {
            val loopMax = seq.numFrames.coerceAtLeast(1).toFloat()
            var next = (frame + step) % loopMax
            if (next < 0f) next += loopMax
            frame = next
        } else {
            val next = frame + step
            if (next >= max) {
                frame = max
                playing = false
            } else {
                frame = next
            }
        }
    }

    fun setSequence(index: Int) {
        val count = model?.sequences?.size ?: return
        val i = index.coerceIn(0, (count - 1).coerceAtLeast(0))
        frame = 0f
        playing = true
        state = state.copy(sequenceIndex = i)
    }

    fun setSpeed(value: Float) {
        state = state.copy(speed = value.coerceIn(0.05f, 3f))
    }

    fun setLoop(value: Boolean) {
        state = state.copy(loop = value)
    }

    fun setBlend(which: Int, value: Float) {
        state = if (which == 0) {
            state.copy(blend0 = value.coerceIn(0f, 1f))
        } else {
            state.copy(blend1 = value.coerceIn(0f, 1f))
        }
    }

    fun setBodySelection(index: Int, value: Int) {
        val parts = model?.bodyParts ?: return
        if (index !in parts.indices) return
        val count = parts[index].models.size
        if (count <= 0) return
        val list = state.selection.toMutableList()
        while (list.size < parts.size) list.add(0)
        list[index] = value.coerceIn(0, count - 1)
        state = state.copy(selection = list)
    }

    fun setSkinFamily(value: Int) {
        val families = model?.header?.numSkinFamilies ?: return
        state = state.copy(skinFamily = value.coerceIn(0, (families - 1).coerceAtLeast(0)))
    }

    fun setMode(mode: Int) {
        state = state.copy(mode = mode.coerceIn(0, 3))
    }

    fun setViewmodelCamera(value: Boolean) {
        state = state.copy(viewmodelCamera = value)
    }

    fun setViewmodelFov(value: Float) {
        state = state.copy(viewmodelFov = value.coerceIn(45f, 110f))
    }

    fun setViewmodelOffset(axis: Int, value: Float) {
        val v = value.coerceIn(-64f, 64f)
        state = when (axis) {
            0 -> state.copy(viewmodelOffsetX = v)
            1 -> state.copy(viewmodelOffsetY = v)
            else -> state.copy(viewmodelOffsetZ = v)
        }
    }

    fun resetViewmodelCamera() {
        state = state.copy(
            viewmodelFov = 90f,
            viewmodelOffsetX = VIEWMODEL_DEFAULT_OFFSET_X,
            viewmodelOffsetY = VIEWMODEL_DEFAULT_OFFSET_Y,
            viewmodelOffsetZ = VIEWMODEL_DEFAULT_OFFSET_Z
        )
    }

    fun setLockRootMotion(value: Boolean) {
        state = state.copy(lockRootMotion = value)
    }

    fun toggleBones() {
        state = state.copy(showBones = !state.showBones)
    }

    fun toggleHitboxes() {
        state = state.copy(showHitboxes = !state.showHitboxes)
    }

    fun toggleAttachments() {
        state = state.copy(showAttachments = !state.showAttachments)
    }

    fun toggleGrid() {
        state = state.copy(showGrid = !state.showGrid)
    }

    fun selectTexture(index: Int) {
        state = state.copy(selectedTexture = index.coerceAtLeast(0))
    }

    fun setTextureFlag(index: Int, flag: Int, on: Boolean) {
        val doc = textureDocument() ?: return
        val tex = doc.model.textures.getOrNull(index) ?: return
        val flags = if (on) tex.flags or flag else tex.flags and flag.inv()
        doc.setTextureFlags(index, flags)
        state = state.copy(
            textureVersion = state.textureVersion + 1,
            revision = state.revision + 1,
            dirty = true
        )
    }

    fun replaceTextureFromBitmap(index: Int, bitmap: Bitmap) {
        val doc = textureDocument() ?: return
        val tex = doc.model.textures.getOrNull(index) ?: return
        val argb = TextureImages.argbAtSize(bitmap, tex.width, tex.height)
        val quantized = TextureQuantizer.quantize(argb, forceMasked = tex.isMasked)
        if (!doc.replaceTexture(index, quantized)) {
            state = state.copy(message = "Texture replace failed (size mismatch)")
            return
        }
        state = state.copy(
            textureVersion = state.textureVersion + 1,
            revision = state.revision + 1,
            dirty = true,
            message = "Replaced texture ${tex.name}"
        )
    }

    fun textureBitmap(index: Int): Bitmap? {
        val tex = renderTextures().getOrNull(index) ?: return null
        return TextureImages.bitmap(tex)
    }

    fun setBoneValue(index: Int, channel: Int, value: Float) {
        val doc = state.document ?: return
        val bone = doc.model.bones.getOrNull(index) ?: return
        if (channel !in 0 until 6) return
        bone.value[channel] = value
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun setBoneScale(index: Int, channel: Int, value: Float) {
        val doc = state.document ?: return
        val bone = doc.model.bones.getOrNull(index) ?: return
        if (channel !in 0 until 6) return
        bone.scale[channel] = value
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun resetBone(index: Int) {
        val doc = state.document ?: return
        val bone = doc.model.bones.getOrNull(index) ?: return
        val original = originalBones.getOrNull(index) ?: return
        original.copyInto(bone.value)
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun setHitboxBone(index: Int, value: Int) {
        val doc = state.document ?: return
        val hb = doc.model.hitboxes.getOrNull(index) ?: return
        hb.bone = value.coerceIn(0, (doc.model.bones.size - 1).coerceAtLeast(0))
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun setHitboxGroup(index: Int, value: Int) {
        val doc = state.document ?: return
        val hb = doc.model.hitboxes.getOrNull(index) ?: return
        hb.group = value
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun setAttachmentBone(index: Int, value: Int) {
        val doc = state.document ?: return
        val att = doc.model.attachments.getOrNull(index) ?: return
        att.bone = value.coerceIn(0, (doc.model.bones.size - 1).coerceAtLeast(0))
        doc.markGeometryModified()
        state = state.copy(dirty = true, revision = state.revision + 1)
    }

    fun decompileToFolder(context: Context, resolver: ContentResolver, treeUri: Uri) {
        val doc = state.document ?: return
        viewModelScope.launch {
            state = state.copy(decompiling = true, decompileProgress = 0f, decompileMessage = null)
            try {
                val result = withContext(Dispatchers.IO) { buildDecompile(doc) { updateDecompileProgress(it) } }
                Saf.takeWritePermission(resolver, treeUri)
                withContext(Dispatchers.IO) { writeDecompiledFolder(context, resolver, treeUri, result) }
                state = state.copy(
                    decompiling = false,
                    decompileProgress = 1f,
                    decompileMessage = "Decompiled ${result.files.size} files to ${result.modelName}",
                    message = "Decompiled ${result.files.size} files"
                )
            } catch (t: Throwable) {
                state = state.copy(
                    decompiling = false,
                    decompileMessage = "Decompile failed: ${t.message}",
                    message = "Decompile failed: ${t.message}"
                )
            }
        }
    }

    fun decompileToZip(resolver: ContentResolver, zipUri: Uri) {
        val doc = state.document ?: return
        viewModelScope.launch {
            state = state.copy(decompiling = true, decompileProgress = 0f, decompileMessage = null)
            try {
                val result = withContext(Dispatchers.IO) { buildDecompile(doc) { updateDecompileProgress(it) } }
                withContext(Dispatchers.IO) { writeDecompiledZip(resolver, zipUri, result) }
                state = state.copy(
                    decompiling = false,
                    decompileProgress = 1f,
                    decompileMessage = "Decompiled ${result.files.size} files to ZIP",
                    message = "Decompiled ${result.files.size} files to ZIP"
                )
            } catch (t: Throwable) {
                state = state.copy(
                    decompiling = false,
                    decompileMessage = "Decompile failed: ${t.message}",
                    message = "Decompile failed: ${t.message}"
                )
            }
        }
    }

    private fun buildDecompile(doc: MdlDocument, onProgress: (dev.hlmv.core.writer.DecompileProgress) -> Unit): DecompileResult {
        val modelName = doc.displayName.substringBeforeLast('.').ifBlank { doc.model.header.name.ifBlank { "model" } }
        return GoldSrcDecompiler.decompile(
            model = doc.model,
            textures = renderTextures(),
            modelName = modelName,
            onProgress = onProgress
        )
    }

    private fun updateDecompileProgress(progress: dev.hlmv.core.writer.DecompileProgress) {
        state = state.copy(
            decompileProgress = if (progress.totalFiles > 0) progress.filesDone.toFloat() / progress.totalFiles else 0f,
            decompileMessage = "${progress.filesDone}/${progress.totalFiles} ${progress.message}"
        )
    }

    private fun writeDecompiledFolder(context: Context, resolver: ContentResolver, treeUri: Uri, result: DecompileResult) {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: error("Cannot open output folder")
        val root = tree.findFile(result.modelName) ?: tree.createDirectory(result.modelName)
            ?: error("Cannot create output directory")
        for (file in result.files) writeDecompiledFile(resolver, root, file)
    }

    private fun writeDecompiledFile(resolver: ContentResolver, root: DocumentFile, file: DecompiledFile) {
        val mimeType = when {
            file.relativePath.endsWith(".qc", true) -> "text/plain"
            file.relativePath.endsWith(".smd", true) -> "text/plain"
            file.relativePath.endsWith(".bmp", true) -> "image/bmp"
            else -> "application/octet-stream"
        }
        val parts = file.relativePath.split('/').filter { it.isNotBlank() }
        var dir = root
        for (part in parts.dropLast(1)) {
            dir = dir.findFile(part) ?: dir.createDirectory(part) ?: error("Cannot create directory $part")
        }
        val fileName = parts.lastOrNull() ?: file.relativePath
        val target = dir.findFile(fileName) ?: dir.createFile(mimeType, fileName)
            ?: error("Cannot create ${file.relativePath}")
        resolver.openOutputStream(target.uri, "wt")?.use { it.write(file.bytes) }
            ?: error("Cannot open ${file.relativePath}")
    }

    private fun writeDecompiledZip(resolver: ContentResolver, zipUri: Uri, result: DecompileResult) {
        val output = resolver.openOutputStream(zipUri, "wt") ?: error("Cannot open ZIP output")
        output.use { raw ->
            ZipOutputStream(raw).use { zip ->
                for (file in result.files) {
                    zip.putNextEntry(ZipEntry("${result.modelName}/${file.relativePath}"))
                    zip.write(file.bytes)
                    zip.closeEntry()
                }
                zip.finish()
            }
        }
    }

    fun compileQc(context: Context, resolver: ContentResolver, sourceTreeUri: Uri, outputTreeUri: Uri) {
        viewModelScope.launch {
            state = state.copy(compiling = true, compileProgress = 0f, compileLogs = listOf("Starting QC compile"), compileMessage = null)
            try {
                val (bytes, path) = withContext(Dispatchers.IO) { compileQcInternal(context, resolver, sourceTreeUri, outputTreeUri) }
                state = state.copy(
                    compiling = false,
                    compileProgress = 1f,
                    compileLogs = state.compileLogs + "Wrote ${bytes.size} bytes to $path",
                    compileMessage = "Saved $path",
                    message = "Saved $path"
                )
            } catch (t: Throwable) {
                val error = "Compile failed: ${t.message ?: t::class.java.simpleName}"
                val details = t.stackTraceToString().lineSequence().take(12).toList()
                state = state.copy(
                    compiling = false,
                    compileLogs = (state.compileLogs + error + details).takeLast(500),
                    compileMessage = error,
                    message = error
                )
            } finally {
                if (state.compiling) {
                    state = state.copy(compiling = false, compileMessage = "Compile stopped")
                }
                appendCompileLog("Compile finished (${if (state.compileMessage?.startsWith("Saved") == true) "completed" else "failed"})")
            }
        }
    }

    private fun compileQcInternal(context: Context, resolver: ContentResolver, sourceTreeUri: Uri, outputTreeUri: Uri): Pair<ByteArray, String> {
        Saf.takeReadPermission(resolver, sourceTreeUri)
        val root = DocumentFile.fromTreeUri(context, sourceTreeUri) ?: error("Cannot open source folder")
        val qcDoc = findQc(root) ?: error("No .qc file in source folder")
        val qcBytes = Saf.readBytes(resolver, qcDoc.uri)
        val qcText = String(qcBytes, Charsets.UTF_8)
        val qc = QcParser.parse(qcText)
        val sourceRoot = qcDoc.parentFile ?: root
        val cd = qc.cd.ifBlank { "." }
        val cdtexture = qc.cdtexture.ifBlank { "." }

        fun readDoc(doc: DocumentFile): ByteArray = Saf.readBytes(resolver, doc.uri)
        val resolveCache = ConcurrentHashMap<String, Optional<DocumentFile>>()
        fun resolve(root: DocumentFile, base: String, name: String, texture: Boolean = false): DocumentFile? {
            val normalized = name.trim().removePrefix("./").removePrefix(".\\").replace('\\', '/')
            val effectiveBase = if (texture) cdtexture else cd
            val cacheKey = "${root.uri}|$effectiveBase|$normalized"
            resolveCache[cacheKey]?.let { return it.orElse(null) }
            val candidates = listOfNotNull(
                normalized,
                if (effectiveBase != "." && effectiveBase != "/") effectiveBase.trimEnd('/') + "/" + normalized else normalized,
                normalized.substringAfterLast('/'),
                normalized.substringAfterLast('/').substringBeforeLast('.'),
                normalized.substringAfterLast('/').substringBeforeLast('.') + ".bmp",
                normalized.substringAfterLast('/').substringBeforeLast('.') + ".png"
            )
            for (candidate in candidates) {
                val parts = candidate.split('/').filter { it.isNotBlank() && it != "." }
                var current: DocumentFile? = root
                for (part in parts) {
                    current = current?.findFile(part) ?: current?.findFile(part.lowercase())
                    if (current == null) break
                }
                if (current?.isFile == true) {
                    resolveCache[cacheKey] = Optional.of(current)
                    return current
                }
            }
            resolveCache[cacheKey] = Optional.empty()
            return null
        }

        val mdl = GoldSrcMdlCompiler.compile(
            qcText = qcText,
            smdProvider = { path ->
                resolve(sourceRoot, cd, path)?.let { doc -> runCatching { String(readDoc(doc), Charsets.UTF_8) }.getOrNull() }
                    ?: resolve(root, cd, path)?.let { doc -> runCatching { String(readDoc(doc), Charsets.UTF_8) }.getOrNull() }
            },
            imageProvider = { name ->
                val doc = resolve(sourceRoot, cdtexture, name, texture = true) ?: resolve(root, cdtexture, name, texture = true)
                doc?.let { imageDoc -> readImage(resolver, imageDoc) }
            },
            onLog = { log -> publishCompileLog(log) }
        )
        val base = qc.modelname.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            .ifBlank { qcDoc.name?.substringBeforeLast('.')?.ifBlank { null } ?: "compiled" }
        val safeBase = base.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "compiled" }
        val fileName = "$safeBase.mdl"
        Saf.takeWritePermission(resolver, outputTreeUri)
        val outTree = DocumentFile.fromTreeUri(context, outputTreeUri)
            ?: error("Cannot open output folder")
        publishCompileLog(CompileLog("Target directory: ${outTree.name ?: outputTreeUri}", 0.96f))
        val target = outTree.findFile(fileName)
            ?: outTree.createFile("application/octet-stream", fileName)
            ?: error("Cannot create $fileName in output folder")
        resolver.openOutputStream(target.uri, "wt")?.use { it.write(mdl) }
            ?: error("Cannot open output file $fileName")
        val path = "${outTree.name ?: "output"}/$fileName"
        publishCompileLog(CompileLog("Wrote $path (${mdl.size} bytes)", 0.99f))
        return mdl to path
    }

    private fun readImage(resolver: ContentResolver, doc: DocumentFile): TextureImage? {
        val bytes = readQuietly(resolver, doc.uri) ?: return null
        BmpReader.parse(bytes)?.let { return it }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val width = bitmap.width.coerceAtLeast(1)
        val height = bitmap.height.coerceAtLeast(1)
        val argb = IntArray(width * height)
        bitmap.getPixels(argb, 0, width, 0, 0, width, height)
        bitmap.recycle()
        return TextureImage(width, height, argb)
    }

    private fun readQuietly(resolver: ContentResolver, uri: Uri): ByteArray? = runCatching { Saf.readBytes(resolver, uri) }.getOrNull()

    private fun findQc(doc: DocumentFile): DocumentFile? {
        if (doc.isFile && doc.name?.endsWith(".qc", true) == true) return doc
        if (doc.isDirectory) {
            doc.listFiles().forEach { child -> findQc(child)?.let { return it } }
        }
        return null
    }

    private fun appendCompileLog(message: String) {
        state = state.copy(compileLogs = (state.compileLogs + message).takeLast(500))
    }

    private fun publishCompileLog(log: CompileLog) {
        viewModelScope.launch {
            val progress = log.progress
            state = state.copy(
                compileLogs = (state.compileLogs + log.message).takeLast(500),
                compileProgress = if (progress != null && state.compiling) {
                    maxOf(state.compileProgress, progress.coerceIn(0f, 0.99f))
                } else {
                    state.compileProgress
                }
            )
        }
    }

    /**
     * Camera framing bounds: bind-pose vertex bounds unioned with sequence
     * bounding boxes. Some models author the bind pose lying flat (height along
     * X) and only stand up through the root bone animation, so bind-only framing
     * aims at the ground and crops the animated model. Sequence boxes larger
     * than 3x the reference extent (bind or header bounds) are skipped as
     * outliers so corrupt animation data cannot push the camera away.
     */
    fun modelBounds(): Array<Vec3>? {
        val doc = state.document ?: return null
        val bind = OverlayBuilder.modelBounds(doc.model)
        if (bind.size < 2) return bind
        var min = bind[0]
        var max = bind[1]
        val header = doc.model.header
        val headerExtent = maxOf(
            header.bbMax.x - header.bbMin.x,
            header.bbMax.y - header.bbMin.y,
            header.bbMax.z - header.bbMin.z
        )
        val referenceExtent = maxOf(
            maxOf(max.x - min.x, max.y - min.y, max.z - min.z),
            headerExtent
        ).coerceAtLeast(1f)
        for (seq in doc.model.sequences) {
            val a = seq.bbMin
            val b = seq.bbMax
            if (a.x > b.x || a.y > b.y || a.z > b.z) continue
            if (a.x == 0f && a.y == 0f && a.z == 0f && b.x == 0f && b.y == 0f && b.z == 0f) continue
            val seqExtent = maxOf(b.x - a.x, b.y - a.y, b.z - a.z)
            if (seqExtent > referenceExtent * 3f) continue
            min = Vec3(minOf(min.x, a.x), minOf(min.y, a.y), minOf(min.z, a.z))
            max = Vec3(maxOf(max.x, b.x), maxOf(max.y, b.y), maxOf(max.z, b.z))
        }
        return arrayOf(min, max)
    }

    /**
     * Model facing direction in GoldSrc space (x/y plane). The bind-space facing
     * comes from the header eye position when usable, otherwise from the bind
     * layout convention (+Y standing, +Z when authored lying on its back); the
     * first sequence's root-bone rotation then maps it into animated space, which
     * is where custom models that stand up via animation are faced correctly.
     */
    fun facingDirection(): Vec3 {
        val doc = state.document ?: return Vec3(0f, 1f, 0f)
        val model = doc.model
        // Layout detection and eye offset are bind-space concepts, so use the
        // bind-pose bounds here rather than the animated union passed to camera.
        val bounds = OverlayBuilder.modelBounds(model)
        if (bounds.size < 2) return Vec3(0f, 1f, 0f)
        val sizeX = bounds[1].x - bounds[0].x
        val sizeY = bounds[1].y - bounds[0].y
        val sizeZ = bounds[1].z - bounds[0].z
        val centerX = (bounds[0].x + bounds[1].x) * 0.5f
        val centerY = (bounds[0].y + bounds[1].y) * 0.5f
        val eye = model.header.eyePosition
        val eyeFx = eye.x - centerX
        val eyeFy = eye.y - centerY
        val eyeLen = kotlin.math.sqrt(eyeFx * eyeFx + eyeFy * eyeFy)
        val extent = maxOf(sizeX, sizeY, 1f)
        val bindFacing = when {
            eyeLen >= extent * 0.04f -> Vec3(eyeFx / eyeLen, eyeFy / eyeLen, 0f)
            sizeZ < sizeX && sizeZ < sizeY -> Vec3(0f, 0f, 1f)
            else -> Vec3(0f, 1f, 0f)
        }
        val seq = model.sequences.firstOrNull()
        val pose = if (seq != null && model.bones.isNotEmpty()) {
            AnimationEvaluator.evaluate(model, seq, 0f, 0.5f, 0.5f)
        } else {
            AnimationEvaluator.restPose(model)
        }
        val worlds = AnimationEvaluator.worldTransforms(model, pose, Mat4.identity())
        val root = worlds.firstOrNull() ?: return Vec3(0f, 1f, 0f)
        val animated = root.transformDirection(bindFacing)
        val len = kotlin.math.sqrt(animated.x * animated.x + animated.y * animated.y)
        if (len < 0.1f) return Vec3(0f, 1f, 0f)
        return Vec3(animated.x / len, animated.y / len, 0f)
    }

    fun cameraFrame(): Pair<Array<Vec3>, Vec3>? {
        val bounds = modelBounds() ?: return null
        return bounds to facingDirection()
    }

    fun buildScene(): Scene? {
        val doc = state.document ?: return null
        val model = doc.model
        val renderTextures = renderTextures()
        val seq = model.sequences.getOrNull(state.sequenceIndex)
        var pose = if (seq != null && model.bones.isNotEmpty()) {
            AnimationEvaluator.evaluate(model, seq, frame, state.blend0, state.blend1)
        } else {
            AnimationEvaluator.restPose(model)
        }
        if (seq != null && model.bones.isNotEmpty()) {
            val blendT = if (playing && state.loop) loopCrossfade(seq, frame) else 0f
            if (blendT > 0f) {
                val first = AnimationEvaluator.evaluate(model, seq, 0f, state.blend0, state.blend1)
                pose = AnimationEvaluator.blended(pose, first, smoothstep(blendT))
            }
            if (state.lockRootMotion) AnimationEvaluator.lockRootMotion(model, seq, pose)
        }
        val worlds = if (model.bones.isNotEmpty()) {
            AnimationEvaluator.worldTransforms(model, pose, Mat4.basisGoldSrcToGl())
        } else {
            emptyArray()
        }
        val matrices = FloatArray(worlds.size * 16)
        for (i in worlds.indices) {
            worlds[i].m.copyInto(matrices, i * 16)
        }
        val boneLines = if (state.showBones && worlds.isNotEmpty()) {
            OverlayBuilder.bones(model, worlds)
        } else {
            FloatArray(0)
        }
        val hitboxLines = if (state.showHitboxes && worlds.isNotEmpty()) {
            OverlayBuilder.hitboxes(model, worlds)
        } else {
            FloatArray(0)
        }
        val attachmentLines = if (state.showAttachments && worlds.isNotEmpty()) {
            OverlayBuilder.attachments(model, worlds)
        } else {
            FloatArray(0)
        }
        val mesh = meshFor(doc, renderTextures)
        return Scene(
            textures = renderTextures,
            mesh = mesh,
            boneMatrices = matrices,
            boneLines = boneLines,
            hitboxLines = hitboxLines,
            attachmentLines = attachmentLines,
            showBones = state.showBones,
            showHitboxes = state.showHitboxes,
            showAttachments = state.showAttachments,
            showGrid = state.showGrid,
            mode = state.mode,
            textureVersion = state.textureVersion
        )
    }

    private fun loopCrossfade(seq: dev.hlmv.core.model.Sequence, frame: Float): Float {
        val max = (seq.numFrames - 1).coerceAtLeast(0)
        if (max < 4) return 0f
        val fps = if (seq.fps > 0.01f) seq.fps else 24f
        val blendFrames = (fps * 0.12f).coerceIn(1f, max / 3f)
        val start = max.toFloat() - blendFrames
        if (frame <= start) return 0f
        return ((frame - start) / blendFrames).coerceIn(0f, 1f)
    }

    private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

    private fun meshFor(doc: MdlDocument, textures: List<Texture>): MeshBuilder.BuiltMesh {
        val cached = meshCache
        if (cached != null &&
            meshKeyDoc === doc &&
            meshKeyTex === state.textureDocument &&
            meshKeySelection == state.selection &&
            meshKeySkin == state.skinFamily
        ) {
            return cached
        }
        val selection = IntArray(state.selection.size) { state.selection[it] }
        val built = MeshBuilder.build(doc.model, selection, state.skinFamily, textures)
        meshCache = built
        meshKeyDoc = doc
        meshKeyTex = state.textureDocument
        meshKeySelection = state.selection
        meshKeySkin = state.skinFamily
        return built
    }

    private fun renderTextures(): List<Texture> {
        val doc = state.document ?: return emptyList()
        if (doc.model.textures.isNotEmpty()) return doc.model.textures
        return state.textureDocument?.model?.textures ?: emptyList()
    }

    private fun textureDocument(): MdlDocument? {
        val doc = state.document ?: return null
        return if (doc.model.textures.isNotEmpty()) doc else state.textureDocument
    }
}
