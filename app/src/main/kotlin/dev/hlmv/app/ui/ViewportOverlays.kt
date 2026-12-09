package dev.hlmv.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

/** Decorative axes gizmo shown in the viewport's top-right corner. */
@Composable
fun OrientationGizmo(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(56.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        shadowElevation = 4.dp
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val stroke = 2.5.dp.toPx()
            // Y (up, blue), X (right, green), Z (down-left, red)
            drawLine(Color(0xFF6FB1FF), Offset(cx, cy), Offset(cx, 2f), stroke, StrokeCap.Round)
            drawLine(Color(0xFF7BD88A), Offset(cx, cy), Offset(size.width - 2f, cy), stroke, StrokeCap.Round)
            drawLine(
                Color(0xFFFF8A7A),
                Offset(cx, cy),
                Offset(cx - size.width * 0.22f, cy + size.height * 0.22f),
                stroke,
                StrokeCap.Round
            )
        }
    }
}

/** Floating pill (bottom-right of the viewport) with the current render mode and view actions. */
@Composable
fun RenderModePill(
    vm: MdlViewModel,
    onResetCamera: () -> Unit,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val modeNameRes = when (vm.state.mode) {
        1 -> R.string.render_mode_flat
        2 -> R.string.render_mode_wireframe
        3 -> R.string.render_mode_texture_wire
        else -> R.string.render_mode_textured
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Text(
                        text = stringResource(modeNameRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = stringResource(R.string.render_mode_change),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    val modes = listOf(
                        0 to R.string.render_mode_textured,
                        1 to R.string.render_mode_flat,
                        2 to R.string.render_mode_wireframe,
                        3 to R.string.render_mode_texture_wire
                    )
                    modes.forEach { (mode, labelRes) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(labelRes)) },
                            leadingIcon = {
                                if (vm.state.mode == mode) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            onClick = {
                                vm.setMode(mode)
                                menuOpen = false
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onResetCamera) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = stringResource(R.string.action_reset_view)
                )
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = stringResource(
                        if (fullscreen) R.string.render_mode_exit_fullscreen else R.string.render_mode_enter_fullscreen
                    )
                )
            }
        }
    }
}
