package dev.hlmv.app.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.app.R
import dev.hlmv.core.model.Texture

@Composable
fun TexturesTab(vm: MdlViewModel, actions: TextureActions) {
    val state = vm.state
    val textures = vm.textures
    val spacing = inspectorSpacing()
    if (textures.isEmpty()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InspectorCard(
                stringResource(R.string.insp_tex_preview_title),
                stringResource(R.string.insp_tex_none_subtitle)
            ) {
                Text(
                    stringResource(R.string.insp_tex_none_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = actions.openTextures, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    ButtonLabel(stringResource(R.string.insp_tex_load_tmdl))
                }
            }
        }
        return
    }
    val index = state.selectedTexture.coerceIn(0, textures.lastIndex)
    val tex = textures[index]
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = spacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard(
            stringResource(R.string.insp_tex_preview_title),
            stringResource(R.string.insp_tex_preview_subtitle)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { vm.selectTexture(index - 1) },
                    enabled = index > 0,
                    modifier = Modifier.size(40.dp)
                ) { Icon(Icons.Default.ChevronLeft, contentDescription = null) }
                Column(Modifier.weight(1f)) {
                    Text(
                        tex.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${tex.width} x ${tex.height}   ${index + 1}/${textures.size}   flags 0x${Integer.toHexString(tex.flags)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { vm.selectTexture(index + 1) },
                    enabled = index < textures.lastIndex,
                    modifier = Modifier.size(40.dp)
                ) { Icon(Icons.Default.ChevronRight, contentDescription = null) }
            }
            val bitmap = remember(tex, state.textureVersion, state.revision) { vm.textureBitmap(index) }
            if (bitmap != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Box(Modifier.padding(4.dp), contentAlignment = Alignment.Center) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = tex.name,
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }

        InspectorCard(
            stringResource(R.string.insp_tex_flags_title),
            stringResource(R.string.insp_tex_flags_subtitle)
        ) {
            FlagRow(stringResource(R.string.insp_flag_masked), tex.isMasked) {
                vm.setTextureFlag(index, Texture.FLAG_MASKED, it)
            }
            FlagRow(stringResource(R.string.insp_flag_fullbright), tex.isFullbright) {
                vm.setTextureFlag(index, Texture.FLAG_FULLBRIGHT, it)
            }
            FlagRow(stringResource(R.string.insp_flag_chrome), tex.isChrome) { vm.setTextureFlag(index, Texture.FLAG_CHROME, it) }
            FlagRow(stringResource(R.string.insp_flag_additive), tex.isAdditive) { vm.setTextureFlag(index, Texture.FLAG_ADDITIVE, it) }
            FlagRow(stringResource(R.string.insp_flag_alpha), tex.isAlpha) { vm.setTextureFlag(index, Texture.FLAG_ALPHA, it) }
            FlagRow(stringResource(R.string.insp_flag_no_mips), tex.isNoMips) { vm.setTextureFlag(index, Texture.FLAG_NOMIPS, it) }
            FlagRow(stringResource(R.string.insp_flag_flatshade), tex.isFlatShade) {
                vm.setTextureFlag(index, Texture.FLAG_FLATSHADE, it)
            }
        }

        InspectorCard(
            stringResource(R.string.insp_tex_image_title),
            stringResource(R.string.insp_tex_image_subtitle)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { actions.exportPng(index) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel(stringResource(R.string.insp_tex_export_png))
                }
                OutlinedButton(
                    onClick = actions.replacePng,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel(stringResource(R.string.insp_tex_replace_image))
                }
            }
            Text(
                "Output ${tex.width} x ${tex.height}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        InspectorCard(
            stringResource(R.string.insp_tex_files_title),
            stringResource(R.string.insp_tex_files_subtitle)
        ) {
            Button(onClick = actions.openTextures, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                ButtonLabel(stringResource(R.string.insp_tex_load_tmdl))
            }
            val texDoc = state.textureDocument
            if (texDoc != null) {
                Text(
                    "External: ${texDoc.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedButton(
                    onClick = actions.saveTextures,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { ButtonLabel(stringResource(R.string.insp_tex_save_tmdl)) }
            }
            if (state.document?.model?.textures?.isEmpty() == true && texDoc == null) {
                Text(
                    stringResource(R.string.insp_tex_no_internal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
