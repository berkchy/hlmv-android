package dev.hlmv.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HlmvApp(vm: MdlViewModel = viewModel()) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val state = vm.state
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var panelExpanded by rememberSaveable { mutableStateOf(true) }
    var panelWidthFraction by rememberSaveable { mutableFloatStateOf(0.47f) }
    var pendingExport by remember { mutableIntStateOf(-1) }
    var cameraResetTick by remember { mutableIntStateOf(0) }
    val requestCameraReset: () -> Unit = { cameraResetTick++ }
    var compileDialogDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(state.compiling) {
        if (state.compiling) compileDialogDismissed = false
    }
    val showCompileDialog = (state.compiling || state.compileLogs.isNotEmpty()) && !compileDialogDismissed

    val openModelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.openModel(resolver, uri)
    }
    val saveModelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) vm.saveMain(resolver, uri)
    }
    val openTextureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.openTextures(resolver, uri)
    }
    val saveTextureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) vm.saveTextures(resolver, uri)
    }
    val exportPngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val index = pendingExport
        pendingExport = -1
        if (uri != null && index >= 0) {
            val bitmap = vm.textureBitmap(index)
            if (bitmap == null) {
                vm.notify("No texture to export")
            } else {
                runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: throw IllegalStateException("Cannot open output stream")
                }.onFailure { vm.notify("PNG export failed: ${it.message}") }
            }
        }
    }
    val decompileFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) vm.decompileToFolder(context, resolver, uri)
    }
    val decompileZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) vm.decompileToZip(resolver, uri)
    }
    var pendingCompileSource by rememberSaveable { mutableStateOf<String?>(null) }
    val runPendingCompile: () -> Unit = {
        val pending = pendingCompileSource
        pendingCompileSource = null
        if (pending != null) vm.compileQc(context, resolver, Uri.parse(pending))
    }
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            runPendingCompile()
        } else {
            pendingCompileSource = null
            vm.notify("Storage permission denied; cannot write to hlmv/models")
        }
    }
    val writeStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runPendingCompile()
        } else {
            pendingCompileSource = null
            vm.notify("Storage permission denied; cannot write to hlmv/models")
        }
    }
    val requestStorageAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            try {
                allFilesAccessLauncher.launch(appIntent)
            } catch (_: Exception) {
                allFilesAccessLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            writeStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
    val beginCompile: (Uri) -> Unit = { uri ->
        if (hasStorageAccess(context)) {
            vm.compileQc(context, resolver, uri)
        } else {
            pendingCompileSource = uri.toString()
            requestStorageAccess()
        }
    }
    val compileSourceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) beginCompile(uri)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, pendingCompileSource) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                pendingCompileSource != null &&
                hasStorageAccess(context)
            ) {
                runPendingCompile()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val replaceTextureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Cannot open image")
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Unsupported image")
                vm.replaceTextureFromBitmap(vm.state.selectedTexture, bitmap)
            }.onFailure { vm.notify("Replace failed: ${it.message}") }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    LaunchedEffect(vm.playing, state.document, state.sequenceIndex) {
        if (!vm.playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (vm.playing) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
            last = now
            if (dt > 0f) vm.advance(dt)
        }
    }

    val openModel = { openModelLauncher.launch(arrayOf("*/*")) }
    val saveMain = {
        saveModelLauncher.launch(vm.state.document?.displayName ?: "model.mdl")
    }
    val onDecompileFolder = { decompileFolderLauncher.launch(null) }
    val onDecompileZip = {
        val name = vm.state.document?.displayName?.substringBeforeLast('.')?.ifBlank { null } ?: "model"
        decompileZipLauncher.launch("$name-decompiled.zip")
    }
    val onCompileQc = { compileSourceLauncher.launch(null) }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val titleStyle = MaterialTheme.typography.titleMedium
            val subtitleStyle = MaterialTheme.typography.labelSmall
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val compact = screenWidthDp < 420
            val topBarHeight = (if (compact) 88.dp else 96.dp) * maxOf(1f, LocalDensity.current.fontScale)
            val barSpacing = if (compact) 4.dp else 8.dp
            TopAppBar(
                expandedHeight = topBarHeight,
                colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {},
                title = {
                    val model = state.document?.model
                    Row(
                modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(start = if (compact) 4.dp else 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(barSpacing)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                state.document?.displayName ?: "Android HLMV",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = titleStyle.copy(lineHeight = titleStyle.fontSize * 1.25f),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                if (model == null) {
                                    "GoldSrc model viewer"
                                } else {
                                    "v${model.header.version}  ·  ${model.sequences.size} seq  ·  ${model.bones.size} bones  ·  " +
                                        if (state.dirty) "unsaved" else "loaded"
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = subtitleStyle.copy(lineHeight = subtitleStyle.fontSize * 1.25f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val doc = state.document
            val contentMaxWidth = maxWidth
            val panelTargetWidth = (contentMaxWidth * panelWidthFraction)
                .coerceIn(contentMaxWidth * 0.38f, contentMaxWidth * 0.62f)
            val viewportWidth = if (doc != null && panelExpanded) {
                (contentMaxWidth - panelTargetWidth).coerceAtLeast(1.dp)
            } else {
                contentMaxWidth
            }
            Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
            Viewport(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(viewportWidth)
                    .fillMaxHeight(),
                cameraResetRequest = cameraResetTick
            )
            Column(Modifier.align(Alignment.TopStart).width(viewportWidth)) {
            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (state.decompiling) {
                LinearProgressIndicator(
                    progress = { state.decompileProgress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                )
                Text(
                    state.decompileMessage ?: "Decompiling...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            }
            if (doc == null) {
                Card(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Android HLMV", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Load a GoldSrc / Half-Life .mdl to view animations, body groups, skins and textures.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = openModel) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open model")
                        }
                    }
                }
            }
            if (doc != null) {
                RightInspectorPanel(
                    vm = vm,
                    tab = tab,
                    onTabSelected = { tab = it },
                    expanded = panelExpanded,
                    onExpandedChange = { panelExpanded = it },
                    panelWidth = panelTargetWidth,
                    onWidthChange = { width ->
                        panelWidthFraction = (width / contentMaxWidth).coerceIn(0.38f, 0.62f)
                    },
                    maxWidth = contentMaxWidth,
                    onSave = saveMain,
                    onSaveTextures = {
                        saveTextureLauncher.launch(vm.state.textureDocument?.displayName ?: "T.mdl")
                    },
                    onDecompileFolder = onDecompileFolder,
                    onDecompileZip = onDecompileZip,
                    onOpenTextures = { openTextureLauncher.launch(arrayOf("*/*")) },
                    onExportPng = { index ->
                        pendingExport = index
                        val name = vm.textures.getOrNull(index)?.name?.substringBeforeLast('.') ?: "texture"
                        exportPngLauncher.launch("$name.png")
                    },
                    onReplacePng = { replaceTextureLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                )
            }
            }
            StudioHotbar(
                canDecompile = doc != null && !state.decompiling,
                canCompile = !state.compiling,
                canResetView = doc != null,
                onOpen = openModel,
                onDecompile = onDecompileZip,
                onCompile = onCompileQc,
                onResetView = requestCameraReset
            )
        }
    }
}
    if (showCompileDialog) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.60f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
            )
            CompileQcDialog(
                compiling = state.compiling,
                progress = state.compileProgress,
                message = state.compileMessage,
                logs = state.compileLogs,
                onDismiss = { compileDialogDismissed = true }
            )
        }
    }
    }
}

@Composable
private fun StudioHotbar(
    canDecompile: Boolean,
    canCompile: Boolean,
    canResetView: Boolean,
    onOpen: () -> Unit,
    onDecompile: () -> Unit,
    onCompile: () -> Unit,
    onResetView: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HotbarAction(Icons.Default.FolderOpen, "Open", true, onOpen, Modifier.weight(1f))
                HotbarAction(Icons.Default.Archive, "Decompile", canDecompile, onDecompile, Modifier.weight(1f))
                HotbarAction(Icons.Default.Build, "Compile", canCompile, onCompile, Modifier.weight(1f))
                HotbarAction(Icons.Default.Refresh, "Reset View", canResetView, onResetView, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HotbarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(vertical = 2.dp)
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompileQcDialog(
    compiling: Boolean,
    progress: Float,
    message: String?,
    logs: List<String>,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(0.92f),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Compile QC", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (compiling) "Running" else "Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (compiling) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                logs.forEach { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!compiling) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
            }
        }
    }
}

private fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
