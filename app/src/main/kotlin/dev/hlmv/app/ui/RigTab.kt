package dev.hlmv.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

@Composable
fun RigTab(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    var expandedBone by remember { mutableIntStateOf(-1) }
    val rigSpacing = inspectorSpacing()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = rigSpacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard(
            stringResource(R.string.insp_rig_view_title),
            stringResource(R.string.insp_rig_view_subtitle)
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                renderModes.forEach { mode ->
                    FilterChip(
                        selected = state.mode == mode.mode,
                        onClick = { vm.setMode(mode.mode) },
                        label = {
                            Text(
                                mode.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
            ToggleRow(stringResource(R.string.insp_rig_viewmodel), state.viewmodelCamera) {
                vm.setViewmodelCamera(it)
            }
            if (state.viewmodelCamera) {
                SliderRow(
                    label = stringResource(R.string.insp_rig_fov),
                    value = state.viewmodelFov,
                    range = 45f..110f,
                    readout = "%.0f°".format(state.viewmodelFov),
                    onChange = { vm.setViewmodelFov(it) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { vm.setViewmodelFov(75f) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { ButtonLabel("75°") }
                    OutlinedButton(
                        onClick = { vm.setViewmodelFov(90f) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { ButtonLabel("90°") }
                    OutlinedButton(
                        onClick = { vm.resetViewmodelCamera() },
                        modifier = Modifier.weight(1f).height(48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { ButtonLabel(stringResource(R.string.insp_rig_reset)) }
                }
                OffsetRow(stringResource(R.string.insp_rig_offset_right), state.viewmodelOffsetX) { vm.setViewmodelOffset(0, it) }
                OffsetRow(stringResource(R.string.insp_rig_offset_up), state.viewmodelOffsetY) { vm.setViewmodelOffset(1, it) }
                OffsetRow(stringResource(R.string.insp_rig_offset_forward), state.viewmodelOffsetZ) { vm.setViewmodelOffset(2, it) }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_rig_skeleton_title),
            stringResource(R.string.insp_rig_skeleton_subtitle)
        ) {
            ToggleRow(stringResource(R.string.insp_rig_skeleton), state.showBones) { vm.toggleBones() }
            ToggleRow(stringResource(R.string.insp_rig_hitboxes), state.showHitboxes) { vm.toggleHitboxes() }
            ToggleRow(stringResource(R.string.insp_rig_attachments), state.showAttachments) { vm.toggleAttachments() }
            ToggleRow(stringResource(R.string.insp_rig_grid), state.showGrid) { vm.toggleGrid() }
        }

        InspectorCard(
            stringResource(R.string.insp_rig_bones_title_format, model.bones.size),
            stringResource(R.string.insp_rig_bones_subtitle)
        ) {
            model.bones.forEachIndexed { i, bone ->
                val open = expandedBone == i
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { expandedBone = if (open) -1 else i }
                        .padding(vertical = 4.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "$i  ${bone.name.ifBlank { stringResource(R.string.insp_rig_bone_unnamed) }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "parent ${bone.parent}  flags 0x${Integer.toHexString(bone.flags)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                if (open) {
                                    stringResource(R.string.insp_rig_hide)
                                } else {
                                    stringResource(R.string.insp_rig_edit)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (open) {
                            for (c in 0 until 6) {
                                val range = if (c < 3) -128f..128f else -3.15f..3.15f
                                SliderRow(
                                    label = channelName(c),
                                    value = bone.value[c].coerceIn(range.start, range.endInclusive),
                                    range = range,
                                    readout = "%.2f".format(bone.value[c]),
                                    onChange = { vm.setBoneValue(i, c, it) }
                                )
                            }
                            OutlinedButton(
                                onClick = { vm.resetBone(i) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) { ButtonLabel(stringResource(R.string.insp_rig_reset_bone)) }
                        }
                    }
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_rig_hitboxes_title_format, model.hitboxes.size),
            stringResource(R.string.insp_rig_hitboxes_subtitle)
        ) {
            model.hitboxes.forEachIndexed { i, hb ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            stringResource(R.string.insp_rig_hitbox_format, i),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.insp_rig_bone_format, hb.bone),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 4.dp)
                            )
                            MiniStepper(
                                onMinus = { vm.setHitboxBone(i, hb.bone - 1) },
                                onPlus = { vm.setHitboxBone(i, hb.bone + 1) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.insp_rig_group_format, hb.group),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 4.dp)
                            )
                            MiniStepper(
                                onMinus = { vm.setHitboxGroup(i, hb.group - 1) },
                                onPlus = { vm.setHitboxGroup(i, hb.group + 1) }
                            )
                        }
                    }
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_rig_attachments_title_format, model.attachments.size),
            stringResource(R.string.insp_rig_attachments_subtitle)
        ) {
            model.attachments.forEachIndexed { i, att ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$i ${att.name}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            MiniStepper(
                                onMinus = { vm.setAttachmentBone(i, att.bone - 1) },
                                onPlus = { vm.setAttachmentBone(i, att.bone + 1) }
                            )
                        }
                        Text(
                            stringResource(R.string.insp_rig_bone_format, att.bone),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
