package dev.hlmv.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

@Composable
fun InfoTab(
    vm: MdlViewModel,
    onSave: () -> Unit,
    onSaveTextures: () -> Unit = {},
    onDecompileFolder: () -> Unit = {},
    onDecompileZip: () -> Unit = {}
) {
    val state = vm.state
    val doc = state.document ?: return
    val model = doc.model
    val h = model.header
    val spacing = inspectorSpacing()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = spacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard(
            stringResource(R.string.insp_info_diag_title),
            stringResource(R.string.insp_info_diag_subtitle)
        ) {
            InfoLine(stringResource(R.string.insp_info_name), h.name)
            InfoLine(
                stringResource(R.string.insp_info_file),
                doc.displayName + if (state.dirty) stringResource(R.string.insp_info_modified_suffix) else ""
            )
            InfoLine(stringResource(R.string.insp_info_version), "${h.version}   magic 0x${Integer.toHexString(h.id)}")
            InfoLine(stringResource(R.string.insp_info_flags), "0x${Integer.toHexString(h.flags)}")
            InfoLine(
                stringResource(R.string.insp_info_length),
                stringResource(R.string.insp_info_length_value_format, h.length)
            )
            InfoLine(stringResource(R.string.insp_info_eye), v(h.eyePosition))
            InfoLine(stringResource(R.string.insp_info_bounds), "${v(h.bbMin)}  ->  ${v(h.bbMax)}")
        }

        InspectorCard(
            stringResource(R.string.insp_info_contents_title),
            stringResource(R.string.insp_info_contents_subtitle)
        ) {
            InfoLine(stringResource(R.string.insp_info_bones), "${model.bones.size}")
            InfoLine(stringResource(R.string.insp_info_bone_controllers), "${model.boneControllers.size}")
            InfoLine(stringResource(R.string.insp_info_hitboxes), "${model.hitboxes.size}")
            InfoLine(stringResource(R.string.insp_info_attachments), "${model.attachments.size}")
            InfoLine(stringResource(R.string.insp_info_sequences), "${model.sequences.size}")
            InfoLine(stringResource(R.string.insp_info_sequence_groups), "${model.seqGroups.size}")
            InfoLine(stringResource(R.string.insp_info_skin_families), "${h.numSkinFamilies}")
            InfoLine(stringResource(R.string.insp_info_body_parts), "${model.bodyParts.size}")
            InfoLine(stringResource(R.string.insp_info_triangles), "${model.triangleCount}")
            InfoLine(stringResource(R.string.insp_info_vertices), "${model.vertexCount}")
            InfoLine(stringResource(R.string.insp_info_textures), "${model.textures.size}")
        }

        InspectorCard(
            stringResource(R.string.insp_info_validation_title),
            stringResource(R.string.insp_info_validation_subtitle)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = if (state.warnings.isEmpty()) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.warnings.isEmpty()) {
                        Text(
                            stringResource(R.string.insp_info_no_problems),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        state.warnings.forEach { warning ->
                            Text(
                                "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_info_export_title),
            stringResource(R.string.insp_info_export_subtitle)
        ) {
            Button(
                onClick = onDecompileZip,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !state.decompiling
            ) {
                ButtonLabel(stringResource(R.string.insp_info_decompile))
            }
            OutlinedButton(
                onClick = onDecompileFolder,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !state.decompiling
            ) { ButtonLabel(stringResource(R.string.insp_info_export_folder)) }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel(stringResource(R.string.insp_info_save_mdl))
                }
                if (state.textureDocument != null) {
                    OutlinedButton(
                        onClick = onSaveTextures,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) { ButtonLabel(stringResource(R.string.insp_info_save_tmdl)) }
                }
            }
            Text(
                stringResource(R.string.insp_info_edits_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.textureDocument != null) {
                Text(
                    stringResource(
                        R.string.insp_info_external_textures_format,
                        state.textureDocument.displayName
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
