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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HlmvApp(vm: MdlViewModel = viewModel()) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val state = vm.state
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showToolchain by rememberSaveable { mutableStateOf(false) }
    var showUpdates by rememberSaveable { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableIntStateOf(-1) }
    var cameraResetTick by remember { mutableIntStateOf(0) }
    val requestCameraReset: () -> Unit = { cameraResetTick++ }
    var compileDialogDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(state.compiling) {
        if (state.compiling) compileDialogDismissed = false
    }
    val showCompileDialog = (state.compiling || state.compileLogs.isNotEmpty()) && !compileDialogDismissed

    // Bottom sheet expansion (0 = collapsed to handle+tabs, 1 = fully expanded)
    val sheetScope = rememberCoroutineScope()
    var sheetExpanded by rememberSaveable { mutableStateOf(false) }
    val sheetAnim = remember { Animatable(if (sheetExpanded) 1f else 0f) }
    fun animateSheetTo(target: Float) {
        sheetScope.launch {
            sheetAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
        }
        sheetExpanded = target > 0.5f
    }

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
    ) {
        val index = pendingExport
        pendingExport = -1
        if (it != null && index >= 0) {
            val bitmap = vm.textureBitmap(index)
            if (bitmap == null) {
                vm.notify("No texture to export")
            } else {
                runCatching {
                    resolver.openOutputStream(it)?.use { out ->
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
    val saveTextures = {
        saveTextureLauncher.launch(vm.state.textureDocument?.displayName ?: "T.mdl")
    }
    val onDecompileFolder = { decompileFolderLauncher.launch(null) }
    val onDecompileZip = {
        val name = vm.state.document?.displayName?.substringBeforeLast('.')?.ifBlank { null } ?: "model"
        decompileZipLauncher.launch("$name-decompiled.zip")
    }
    val onCompileQc = { compileSourceLauncher.launch(null) }

    Box(Modifier.fillMaxSize()) {
        if (showUpdates) {
            UpdateScreen(onBack = { showUpdates = false })
        } else if (showToolchain) {
            ToolchainScreen(
                state = state,
                onBack = { showToolchain = false },
                onCompileRequest = onCompileQc,
                onDecompileFolder = onDecompileFolder,
                onDecompileZip = onDecompileZip
            )
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    if (!fullscreen) {
                        HlmvTopBar(
                            vm = vm,
                            onOpen = openModel,
                            onSave = saveMain,
                            onToolchain = { showToolchain = true },
                            onUpdates = { showUpdates = true },
                            onResetView = requestCameraReset,
                            onSaveTextures = if (state.textureDocument != null) saveTextures else null
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                BoxWithConstraints(
                    Modifier.fillMaxSize().padding(padding)
                ) {
                    val doc = state.document
                    val seq = doc?.model?.sequences?.getOrNull(state.sequenceIndex)
                    val showScrubber = seq != null && seq.numFrames > 1
                    val sheetContentMax = (maxHeight * 0.55f).coerceAtLeast(160.dp)
                    val bottomChrome = if (doc == null || fullscreen) {
                        0.dp
                    } else {
                        TransportBarHeight +
                            (if (showScrubber) FrameScrubberHeight else 0.dp) +
                            SheetHandleHeight + SheetTabBarHeight +
                            sheetContentMax * sheetAnim.value + 12.dp
                    }

                    Viewport(
                        vm = vm,
                        modifier = Modifier.fillMaxSize(),
                        modelViewportBottom = bottomChrome,
                        cameraResetRequest = cameraResetTick
                    )

                    if (doc != null && !fullscreen) {
                        OrientationGizmo(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                        )
                    }

                    Column(
                        Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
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
                        EmptyState(
                            onOpen = openModel,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    if (doc != null) {
                        ViewportToolbar(
                            vm = vm,
                            onResetCamera = requestCameraReset,
                            fullscreen = fullscreen,
                            onToggleFullscreen = { fullscreen = !fullscreen },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp, bottom = bottomChrome)
                        )
                    }

                    if (doc != null && !fullscreen) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shadowElevation = 12.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                TransportBar(vm)
                                if (showScrubber) FrameScrubber(vm)
                                InspectorSheet(
                                    expandedFraction = sheetAnim.value,
                                    onDragFraction = { fraction ->
                                        sheetScope.launch { sheetAnim.snapTo(fraction) }
                                    },
                                    onSnapRequest = { target -> animateSheetTo(target) },
                                    onToggleRequest = {
                                        animateSheetTo(if (sheetAnim.value > 0.5f) 0f else 1f)
                                    },
                                    tab = tab,
                                    onTabSelected = { tab = it },
                                    maxContentHeight = sheetContentMax
                                ) { selectedTab ->
                                    when (selectedTab) {
                                        0 -> AnimationsTab(vm)
                                        1 -> BodyTab(vm)
                                        2 -> TexturesTab(
                                            vm,
                                            TextureActions(
                                                openTextures = { openTextureLauncher.launch(arrayOf("*/*")) },
                                                saveTextures = saveTextures,
                                                exportPng = { index ->
                                                    pendingExport = index
                                                    val name = vm.textures.getOrNull(index)?.name
                                                        ?.substringBeforeLast('.') ?: "texture"
                                                    exportPngLauncher.launch("$name.png")
                                                },
                                                replacePng = { replaceTextureLauncher.launch(arrayOf("image/*")) }
                                            )
                                        )
                                        3 -> RigTab(vm)
                                        else -> InfoTab(
                                            vm,
                                            onSave = saveMain,
                                            onSaveTextures = saveTextures,
                                            onDecompileFolder = onDecompileFolder,
                                            onDecompileZip = onDecompileZip
                                        )
                                    }
                                }
                            }
                        }
                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HlmvTopBar(
    vm: MdlViewModel,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onToolchain: () -> Unit,
    onUpdates: () -> Unit,
    onResetView: () -> Unit,
    onSaveTextures: (() -> Unit)?
) {
    val state = vm.state
    val doc = state.document
    var menuOpen by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Column {
                Text(
                    text = doc?.displayName ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (doc != null) {
                    Text(
                        text = stringResource(
                            R.string.model_stats_format,
                            doc.model.triangleCount.toString(),
                            doc.model.bones.size.toString()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = stringResource(R.string.no_model_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = onOpen) {
                Icon(
                    Icons.Filled.FolderOpen,
                    contentDescription = stringResource(R.string.action_open_model)
                )
            }
            IconButton(onClick = onSave, enabled = doc != null) {
                Icon(
                    Icons.Filled.Save,
                    contentDescription = stringResource(R.string.action_save_model)
                )
            }
            IconButton(onClick = onToolchain) {
                Icon(
                    Icons.Filled.Build,
                    contentDescription = stringResource(R.string.action_toolchain)
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.action_more)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_reset_view)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                        },
                        enabled = doc != null,
                        onClick = {
                            onResetView()
                            menuOpen = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.update_title)) },
                        leadingIcon = {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                        },
                        onClick = {
                            onUpdates()
                            menuOpen = false
                        }
                    )
                    if (onSaveTextures != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_save_model)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                                onSaveTextures()
                                menuOpen = false
                            }
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
private fun EmptyState(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.padding(24.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                stringResource(R.string.empty_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                stringResource(R.string.empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Text(stringResource(R.string.empty_open))
            }
        }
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.compile_dialog_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    if (compiling) {
                        stringResource(R.string.compile_dialog_running)
                    } else {
                        stringResource(R.string.compile_dialog_done_state)
                    },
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
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.compile_dialog_dismiss))
                    }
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
