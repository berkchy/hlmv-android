package dev.hlmv.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hlmv.app.MdlViewModel

private data class InspectorTabSpec(val title: String, val icon: ImageVector)

private val InspectorTabs = listOf(
    InspectorTabSpec("Anim", Icons.Default.DirectionsRun),
    InspectorTabSpec("Body", Icons.Default.Person),
    InspectorTabSpec("Textures", Icons.Default.Palette),
    InspectorTabSpec("Rig", Icons.Default.AccessibilityNew),
    InspectorTabSpec("Info", Icons.Default.Info)
)

@Composable
fun RightInspectorPanel(
    vm: MdlViewModel,
    tab: Int,
    onTabSelected: (Int) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    panelWidth: Dp,
    visibleWidth: Dp,
    onVisibleWidthChange: (Dp) -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    maxWidth: Dp,
    onSave: () -> Unit,
    onSaveTextures: () -> Unit,
    onDecompileFolder: () -> Unit,
    onDecompileZip: () -> Unit,
    onOpenTextures: () -> Unit,
    onExportPng: (Int) -> Unit,
    onReplacePng: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Gesture state is read through updated states and the pointerInput has a
    // stable (Unit) key. Changing the key mid-drag would cancel the ongoing
    // gesture, which made the panel lag behind the finger and stop early.
    val currentMaxWidth by rememberUpdatedState(maxWidth)
    val currentVisibleWidth by rememberUpdatedState(visibleWidth)
    val currentExpanded by rememberUpdatedState(expanded)
    val currentOnVisibleWidthChange by rememberUpdatedState(onVisibleWidthChange)
    val currentOnExpandedChange by rememberUpdatedState(onExpandedChange)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val tapHandle = Modifier.pointerInput(Unit) {
        detectTapGestures(
            onTap = {
                currentOnExpandedChange(!currentExpanded)
            }
        )
    }
    val dragHandle = Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { currentOnDragStart() },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                val delta = (-dragAmount).toDp()
                val maxPanelWidth = currentMaxWidth * 0.62f
                currentOnVisibleWidthChange(
                    (currentVisibleWidth + delta).coerceIn(24.dp, maxPanelWidth)
                )
            },
            onDragEnd = { currentOnDragEnd() },
            onDragCancel = { currentOnDragEnd() }
        )
    }

    Box(
        modifier = modifier
            .width(if (expanded) panelWidth else 24.dp)
            .graphicsLayer {
                translationX = if (expanded) {
                    (panelWidth - visibleWidth).toPx()
                } else {
                    0f
                }
            }
    ) {
        if (expanded) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(Modifier.fillMaxSize()) {
                    InspectorTabStrip(
                        selectedTab = tab.coerceIn(0, InspectorTabs.lastIndex),
                        onTabSelected = onTabSelected
                    )
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (tab) {
                            0 -> AnimationsTab(vm)
                            1 -> BodyTab(vm)
                            2 -> TexturesTab(
                                vm,
                                TextureActions(
                                    openTextures = onOpenTextures,
                                    saveTextures = onSaveTextures,
                                    exportPng = onExportPng,
                                    replacePng = onReplacePng
                                )
                            )
                            3 -> RigTab(vm)
                            else -> InfoTab(
                                vm,
                                onSave = onSave,
                                onSaveTextures = onSaveTextures,
                                onDecompileFolder = onDecompileFolder,
                                onDecompileZip = onDecompileZip
                            )
                        }
                    }
                }
            }

            EdgeHandle(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-12).dp)
                    .then(tapHandle)
                    .then(dragHandle)
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().then(tapHandle).then(dragHandle),
                contentAlignment = Alignment.Center
            ) {
                EdgeHandleVisual()
            }
        }
    }
}

@Composable
private fun EdgeHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(width = 24.dp, height = 64.dp),
        contentAlignment = Alignment.Center
    ) {
        EdgeHandleVisual()
    }
}

@Composable
private fun EdgeHandleVisual() {
    Surface(
        modifier = Modifier.width(10.dp).height(56.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 4.dp,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
        )
    ) {}
}

@Composable
private fun InspectorTabStrip(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tabWidth = maxWidth / InspectorTabs.size
        val labelFontSize = when {
            tabWidth < 32.dp -> 8.sp
            tabWidth < 36.dp -> 8.5.sp
            tabWidth < 44.dp -> 10.sp
            else -> 11.sp
        }
        val iconSize = if (tabWidth < 40.dp) 18.dp else 20.dp

        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(54.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                InspectorTabs.forEachIndexed { index, spec ->
                    val selected = index == selectedTab
                    val tint = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onTabSelected(index) }
                            .padding(top = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            spec.icon,
                            contentDescription = spec.title,
                            tint = tint,
                            modifier = Modifier.size(iconSize)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            spec.title,
                            color = tint,
                            fontSize = labelFontSize,
                            lineHeight = labelFontSize,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth()) {
                InspectorTabs.indices.forEach { index ->
                    Box(
                        modifier = Modifier.weight(1f).height(5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (index == selectedTab) {
                            Box(
                                Modifier
                                    .width(22.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        } else {
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                thickness = 1.dp
            )
        }
    }
}
