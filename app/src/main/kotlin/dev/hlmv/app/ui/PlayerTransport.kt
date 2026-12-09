package dev.hlmv.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

val TransportBarHeight = 60.dp
val FrameScrubberHeight = 44.dp

private val SpeedPresets = listOf(
    0.25f to "0.25x",
    0.5f to "0.5x",
    1f to "1.0x",
    1.5f to "1.5x",
    2f to "2.0x",
    3f to "3.0x"
)

@Composable
fun TransportBar(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    val seq = model.sequences.getOrNull(state.sequenceIndex) ?: return
    var sequenceMenuOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TransportBarHeight)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledIconButton(
            onClick = { vm.togglePlay() },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(if (vm.playing) R.string.transport_pause else R.string.transport_play)
            )
        }
        Spacer(Modifier.width(12.dp))

        // Two-line sequence block: label on top, counter + frame count below.
        Box(Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { sequenceMenuOpen = true }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = seq.label.ifBlank { stringResource(R.string.insp_unnamed) },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.transport_sequence_meta_format,
                            state.sequenceIndex + 1,
                            model.sequences.size,
                            seq.numFrames
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = stringResource(R.string.transport_sequence),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = sequenceMenuOpen,
                onDismissRequest = { sequenceMenuOpen = false }
            ) {
                model.sequences.forEachIndexed { index, s ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = s.label.ifBlank { stringResource(R.string.insp_unnamed) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            if (index == state.sequenceIndex) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            vm.setSequence(index)
                            sequenceMenuOpen = false
                        }
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))

        IconButton(
            onClick = { vm.setLoop(!state.loop) },
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (state.loop) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        ) {
            Icon(
                imageVector = Icons.Filled.Loop,
                contentDescription = stringResource(R.string.transport_loop)
            )
        }

        Box {
            TextButton(onClick = { speedMenuOpen = true }) {
                Text(
                    text = formatSpeed(state.speed),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            DropdownMenu(
                expanded = speedMenuOpen,
                onDismissRequest = { speedMenuOpen = false }
            ) {
                SpeedPresets.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        leadingIcon = {
                            if (kotlin.math.abs(state.speed - value) < 0.001f) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            vm.setSpeed(value)
                            speedMenuOpen = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun FrameScrubber(vm: MdlViewModel) {
    val max = vm.maxFrame
    if (max <= 0f) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FrameScrubberHeight)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Slider(
            value = vm.frame.coerceIn(0f, max),
            onValueChange = { vm.seek(it) },
            valueRange = 0f..max,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "%.0f/%d".format(vm.frame, max.toInt()),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun formatSpeed(speed: Float): String {
    val trimmed = "%.2f".format(speed).trimEnd('0').trimEnd('.')
    return if (trimmed.contains('.')) "${trimmed}x" else "${trimmed}.0x"
}
