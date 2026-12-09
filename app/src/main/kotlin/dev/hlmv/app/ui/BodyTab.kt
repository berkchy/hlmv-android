package dev.hlmv.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R

@Composable
fun BodyTab(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    val spacing = inspectorSpacing()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = spacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard(
            stringResource(R.string.insp_body_title),
            stringResource(R.string.insp_body_subtitle)
        ) {
            if (model.bodyParts.isEmpty()) {
                Text(stringResource(R.string.insp_body_empty), style = MaterialTheme.typography.bodySmall)
            }
            model.bodyParts.forEachIndexed { i, bp ->
                val sel = state.selection.getOrElse(i) { 0 }
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        bp.name.ifBlank { stringResource(R.string.insp_body_bodypart_fallback, i) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { vm.setBodySelection(i, sel - 1) },
                            enabled = sel > 0,
                            modifier = Modifier.size(36.dp)
                        ) { Icon(Icons.Default.Remove, contentDescription = null) }
                        Text(
                            "${sel + 1} / ${bp.models.size}   base ${bp.base}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { vm.setBodySelection(i, sel + 1) },
                            enabled = sel < bp.models.size - 1,
                            modifier = Modifier.size(36.dp)
                        ) { Icon(Icons.Default.Add, contentDescription = null) }
                    }
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_skin_title),
            stringResource(R.string.insp_skin_subtitle)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { vm.setSkinFamily(state.skinFamily - 1) },
                    enabled = state.skinFamily > 0,
                    modifier = Modifier.size(48.dp)
                ) { Icon(Icons.Default.ChevronLeft, contentDescription = null) }
                Text(
                    "${state.skinFamily + 1} / ${model.header.numSkinFamilies}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                IconButton(
                    onClick = { vm.setSkinFamily(state.skinFamily + 1) },
                    enabled = state.skinFamily < model.header.numSkinFamilies - 1,
                    modifier = Modifier.size(48.dp)
                ) { Icon(Icons.Default.ChevronRight, contentDescription = null) }
            }
            InfoLine(
                stringResource(R.string.insp_body_value_label),
                "${model.bodyValueForSelection(state.selection.toIntArray())}"
            )
            InfoLine(
                stringResource(R.string.insp_skin_refs_label),
                stringResource(
                    R.string.insp_skin_refs_value_format,
                    model.skinRefs.size,
                    model.header.numSkinRef
                )
            )
        }

        InspectorCard(
            stringResource(R.string.insp_active_title),
            stringResource(R.string.insp_active_subtitle)
        ) {
            model.bodyParts.forEachIndexed { i, bp ->
                val sel = state.selection.getOrElse(i) { 0 }.coerceIn(0, (bp.models.size - 1).coerceAtLeast(0))
                val sub = bp.models.getOrNull(sel)
                if (sub != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            "${bp.name}: ${sub.name}  (${sub.positions.size / 3} verts, ${sub.meshes.sumOf { it.triangleCount }} tris)",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}
