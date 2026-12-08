package dev.hlmv.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
    onWidthChange: (Dp) -> Unit,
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
    val density = LocalDensity.current
    val minWidth = maxWidth * 0.38f
    val maxPanelWidth = maxWidth * 0.62f
    val dragHandle = Modifier.pointerInput(maxWidth, expanded, panelWidth) {
        detectHorizontalDragGestures { change, dragAmount ->
            change.consume()
            if (!expanded) onExpandedChange(true)
            val delta = with(density) { (-dragAmount).toDp() }
            onWidthChange((panelWidth + delta).coerceIn(minWidth, maxPanelWidth))
        }
    }

    Box(
        modifier = modifier
            .width(if (expanded) panelWidth else 26.dp)
            .animateContentSize()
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

            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-13).dp)
                    .width(26.dp)
                    .height(72.dp)
                    .then(dragHandle),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
                )
            ) {
                HandleGrip(
                    expanded = true,
                    onToggle = { onExpandedChange(false) }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(dragHandle),
                contentAlignment = Alignment.Center
            ) {
                HandleGrip(
                    expanded = false,
                    onToggle = { onExpandedChange(true) }
                )
            }
        }
    }
}

@Composable
private fun HandleGrip(expanded: Boolean, onToggle: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier.size(24.dp).clickable { onToggle() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (expanded) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                contentDescription = if (expanded) "Collapse inspector" else "Expand inspector",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        Surface(
            modifier = Modifier.width(4.dp).height(34.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        ) {}
    }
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
