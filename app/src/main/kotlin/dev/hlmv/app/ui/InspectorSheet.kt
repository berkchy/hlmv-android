package dev.hlmv.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hlmv.app.R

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
 * Tab section of the floating deck: expanding tab pills plus the tab content reveal.
 * Drag-to-expand lives on the deck's top actions row (see HlmvApp).
 * [expandedFraction] is 0 when collapsed (only the tab pills visible) and 1 when fully
 * expanded to [maxContentHeight].
 */
@Composable
fun InspectorSheet(
    expandedFraction: Float,
    onSnapRequest: (Float) -> Unit,
    onToggleRequest: () -> Unit,
    tab: Int,
    onTabSelected: (Int) -> Unit,
    maxContentHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Tab pills: the selected tab expands to icon+label, the others stay icon-only
        // circles so all five always fit a portrait phone without clipping.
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SheetTabs.forEachIndexed { index, spec ->
                    val selected = index == tab
                    Surface(
                        shape = CircleShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        border = if (selected) {
                            null
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        },
                        modifier = Modifier
                            .height(36.dp)
                            .animateContentSize()
                            .clickable {
                                onTabSelected(index)
                                if (expandedFraction < 0.99f) onSnapRequest(1f)
                            }
                    ) {
                        Row(
                            Modifier.padding(horizontal = if (selected) 12.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = stringResource(spec.titleRes),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (selected) {
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = stringResource(spec.titleRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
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
