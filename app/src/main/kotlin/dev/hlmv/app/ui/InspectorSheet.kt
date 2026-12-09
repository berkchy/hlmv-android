package dev.hlmv.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hlmv.app.R

val SheetHandleHeight = 20.dp
val SheetTabBarHeight = 52.dp

private data class SheetTabSpec(
    @param:StringRes val titleRes: Int,
    val icon: ImageVector
)

/** Our own tab semantics and order: Anim / Body / Textures / Rig / Overview. */
private val SheetTabs = listOf(
    SheetTabSpec(R.string.tab_anim, Icons.AutoMirrored.Filled.DirectionsRun),
    SheetTabSpec(R.string.tab_body, Icons.Filled.Person),
    SheetTabSpec(R.string.tab_textures, Icons.Filled.Palette),
    SheetTabSpec(R.string.tab_rig, Icons.Filled.AccessibilityNew),
    SheetTabSpec(R.string.tab_overview, Icons.Filled.Info)
)

/**
 * Bottom-sheet section of the floating deck: drag handle, tab chips row and the
 * tab content reveal. [expandedFraction] is 0 when collapsed (only handle + chips
 * visible) and 1 when fully expanded to [maxContentHeight].
 */
@Composable
fun InspectorSheet(
    expandedFraction: Float,
    onDragFraction: (Float) -> Unit,
    onSnapRequest: (Float) -> Unit,
    onToggleRequest: () -> Unit,
    tab: Int,
    onTabSelected: (Int) -> Unit,
    maxContentHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit
) {
    var dragStartFraction by remember { mutableFloatStateOf(0f) }
    var accumulatedDragPx by remember { mutableFloatStateOf(0f) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Drag handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SheetHandleHeight)
                .pointerInput(maxContentHeight) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragStartFraction = expandedFraction
                            accumulatedDragPx = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDragPx -= dragAmount
                            val rangePx = maxContentHeight.toPx().coerceAtLeast(1f)
                            onDragFraction(
                                (dragStartFraction + accumulatedDragPx / rangePx).coerceIn(0f, 1f)
                            )
                        },
                        onDragEnd = {
                            onSnapRequest(if (expandedFraction > 0.5f) 1f else 0f)
                        },
                        onDragCancel = {
                            onSnapRequest(if (expandedFraction > 0.5f) 1f else 0f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
            )
        }

        // Tab chips row (horizontally scrollable) + expand chevron
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SheetTabBarHeight)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetTabs.forEachIndexed { index, spec ->
                    FilterChip(
                        selected = index == tab,
                        onClick = {
                            onTabSelected(index)
                            if (expandedFraction < 0.99f) onSnapRequest(1f)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                modifier = Modifier.width(18.dp).height(18.dp)
                            )
                        },
                        label = { Text(stringResource(spec.titleRes)) }
                    )
                }
            }
            IconButton(onClick = onToggleRequest) {
                Icon(
                    imageVector = if (expandedFraction > 0.5f) {
                        Icons.Filled.KeyboardArrowDown
                    } else {
                        Icons.Filled.KeyboardArrowUp
                    },
                    contentDescription = stringResource(
                        if (expandedFraction > 0.5f) R.string.sheet_collapse else R.string.sheet_expand
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Tab content reveal: always composed at full height, bottom-anchored and
        // clipped from the top while the sheet expands. Keeping it composed
        // preserves scroll states across collapse.
        val fraction = expandedFraction.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxContentHeight * fraction)
                .clipToBounds()
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(maxContentHeight)
            ) {
                content(tab.coerceIn(0, SheetTabs.lastIndex))
            }
        }
    }
}
