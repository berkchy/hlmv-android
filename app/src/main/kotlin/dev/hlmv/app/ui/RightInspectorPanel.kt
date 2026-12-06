package dev.hlmv.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel

@OptIn(ExperimentalMaterial3Api::class)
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
    val tabs = listOf("Anim", "Body", "Textures", "Rig", "Info")
    val density = LocalDensity.current
    val minWidth = 200.dp.coerceAtMost(maxWidth * 0.9f)
    val dragHandle = Modifier.pointerInput(maxWidth, expanded, panelWidth) {
        detectHorizontalDragGestures { change, dragAmount ->
            change.consume()
            if (!expanded) onExpandedChange(true)
            val delta = with(density) { (-dragAmount).toDp() }
            onWidthChange((panelWidth + delta).coerceIn(minWidth, maxWidth * 0.92f))
        }
    }

    Row(
        modifier = modifier
            .width(if (expanded) panelWidth else 26.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(26.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(dragHandle),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.size(24.dp).clickable { onExpandedChange(!expanded) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (expanded) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                        contentDescription = if (expanded) "Collapse inspector" else "Expand inspector",
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    modifier = Modifier.width(4.dp).height(40.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.outlineVariant
                ) {}
            }
        }

        if (expanded) {
            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(Modifier.fillMaxSize()) {
                    ScrollableTabRow(
                        selectedTabIndex = tab,
                        modifier = Modifier.fillMaxWidth(),
                        edgePadding = 8.dp,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        divider = {}
                    ) {
                        tabs.forEachIndexed { i, title ->
                            Tab(
                                selected = tab == i,
                                onClick = { onTabSelected(i) },
                                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.height(48.dp),
                                text = {
                                    Text(
                                        title,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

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
        }
    }
}
