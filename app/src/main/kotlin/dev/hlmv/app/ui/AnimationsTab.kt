package dev.hlmv.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R
import kotlin.math.abs

@Composable
fun AnimationsTab(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    val seq = model.sequences.getOrNull(state.sequenceIndex)
    if (seq == null) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.insp_anim_no_sequences))
        }
        return
    }
    val seqCount = model.sequences.size
    val sequenceIndex = state.sequenceIndex
    val showPlaybackControls = seq.numFrames > 1
    var menuOpen by remember { mutableStateOf(false) }
    val spacing = inspectorSpacing()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = spacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard(
            stringResource(R.string.insp_anim_sequence_title),
            stringResource(R.string.insp_anim_sequence_subtitle)
        ) {
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        seq.label.ifBlank { stringResource(R.string.insp_unnamed) },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.heightIn(max = 340.dp)
                ) {
                    model.sequences.forEachIndexed { i, s ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "$i  ${s.label}",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .background(
                                    if (i == sequenceIndex) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    MaterialTheme.shapes.small
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            onClick = {
                                vm.setSequence(i)
                                menuOpen = false
                            }
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
            ) {
                SequenceNavButton(
                    enabled = sequenceIndex > 0,
                    description = stringResource(R.string.insp_anim_previous_sequence),
                    icon = Icons.Default.ChevronLeft,
                    onClick = { vm.setSequence(sequenceIndex - 1) }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(30.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "#$sequenceIndex",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        "/$seqCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SequenceNavButton(
                    enabled = sequenceIndex < seqCount - 1,
                    description = stringResource(R.string.insp_anim_next_sequence),
                    icon = Icons.Default.ChevronRight,
                    onClick = { vm.setSequence(sequenceIndex + 1) }
                )
            }
        }

        if (showPlaybackControls) {
            InspectorCard(
                stringResource(R.string.insp_playback_title),
                stringResource(R.string.insp_playback_subtitle)
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            stringResource(R.string.insp_lock_root_motion),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.lockRootMotion, onCheckedChange = { vm.setLockRootMotion(it) })
                    }
                }
            }
        }

        if (seq.numBlends > 1) {
            InspectorCard(
                stringResource(R.string.insp_blends_title),
                stringResource(R.string.insp_blends_subtitle)
            ) {
                SliderRow(
                    label = stringResource(R.string.insp_blend_0),
                    value = state.blend0,
                    range = 0f..1f,
                    readout = "%.2f".format(state.blend0),
                    onChange = { vm.setBlend(0, it) }
                )
                if (seq.numBlends >= 4) {
                    SliderRow(
                        label = stringResource(R.string.insp_blend_1),
                        value = state.blend1,
                        range = 0f..1f,
                        readout = "%.2f".format(state.blend1),
                        onChange = { vm.setBlend(1, it) }
                    )
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_seqinfo_title),
            stringResource(R.string.insp_seqinfo_subtitle)
        ) {
            InfoLine(stringResource(R.string.insp_seqinfo_label), seq.label)
            InfoLine(stringResource(R.string.insp_seqinfo_activity), "${seq.activity}")
            InfoLine(stringResource(R.string.insp_seqinfo_blends), "${seq.numBlends}")
            InfoLine(stringResource(R.string.insp_seqinfo_motion), "type ${seq.motionType} bone ${seq.motionBone}")
            InfoLine(stringResource(R.string.insp_seqinfo_group), "${seq.seqGroup}")
            InfoLine(stringResource(R.string.insp_seqinfo_bounds), "${fmt(seq.bbMin.x)}, ${fmt(seq.bbMin.y)}, ${fmt(seq.bbMin.z)}  ->  ${fmt(seq.bbMax.x)}, ${fmt(seq.bbMax.y)}, ${fmt(seq.bbMax.z)}")
        }

        InspectorCard(
            stringResource(R.string.insp_events_title),
            stringResource(R.string.insp_events_subtitle)
        ) {
            val near = seq.events.filter { abs(it.frame - vm.frame) <= 1.01f }
            if (seq.events.isEmpty()) {
                Text(stringResource(R.string.insp_events_none_sequence), fontSize = 12.sp)
            } else if (near.isEmpty()) {
                Text(
                    stringResource(R.string.insp_events_none_here_format, seq.events.size),
                    fontSize = 12.sp
                )
            } else {
                near.forEach { e ->
                    Text(
                        "frame ${e.frame}  event ${e.event}  type ${e.type}  ${e.options}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
