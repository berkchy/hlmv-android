package dev.hlmv.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.tabIndicatorOffset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel

private val InspectorTabTitles = listOf("Anim", "Body", "Textures", "Rig", "Info")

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
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(Modifier.fillMaxSize()) {
                    InspectorTabStrip(
                        selectedTab = tab.coerceIn(0, InspectorTabTitles.lastIndex),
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InspectorTabStrip(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    ScrollableTabRow(
        selectedTabIndex = selectedTab,
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        edgePadding = 4.dp,
        divider = {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                thickness = 1.dp
            )
        },
        indicator = { tabPositions ->
            if (selectedTab in tabPositions.indices) {
                TabRowDefaults.Indicator(
                    modifier = Modifier
                        .tabIndicatorOffset(tabPositions[selectedTab])
                        .padding(horizontal = 8.dp)
                        .height(3.dp),
                    height = 3.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    ) {
        InspectorTabTitles.forEachIndexed { index, title ->
            val selected = index == selectedTab
            Tab(
                selected = selected,
                onClick = { onTabSelected(index) },
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(min = 58.dp, max = 92.dp)
                    .height(44.dp)
                    .padding(horizontal = 2.dp),
                text = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}
