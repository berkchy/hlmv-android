package dev.hlmv.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hlmv.app.MdlViewModel
import dev.hlmv.core.model.Texture
import kotlin.math.abs

class TextureActions(
    val openTextures: () -> Unit,
    val saveTextures: () -> Unit,
    val exportPng: (Int) -> Unit,
    val replacePng: () -> Unit
)

@Composable
private fun SequenceNavButton(
    enabled: Boolean,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(30.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
            alpha = if (enabled) 1f else 0.38f
        ),
        onClick = onClick,
        enabled = enabled
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun ButtonLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun AnimationsTab(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    val seq = model.sequences.getOrNull(state.sequenceIndex)
    if (seq == null) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text("This model has no sequences.")
        }
        return
    }
    val max = (seq.numFrames - 1).coerceAtLeast(0).toFloat()
    val frameSliderMax = max.coerceAtLeast(1f)
    val seqCount = model.sequences.size
    val sequenceIndex = state.sequenceIndex
    val showPlaybackControls = seq.numFrames > 1
    var menuOpen by remember { mutableStateOf(false) }
    val spacing = inspectorSpacing()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = spacing, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard("Sequence", "Choose the GoldSrc animation and playback order.") {
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        seq.label.ifBlank { "<unnamed>" },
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
                    description = "Previous sequence",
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
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SequenceNavButton(
                    enabled = sequenceIndex < seqCount - 1,
                    description = "Next sequence",
                    icon = Icons.Default.ChevronRight,
                    onClick = { vm.setSequence(sequenceIndex + 1) }
                )
            }
        }

        if (showPlaybackControls) {
            InspectorCard("Playback", "Play, loop, and keep motion in place.") {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { vm.togglePlay() },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF17453A),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (vm.playing) "Pause" else "Play",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Loop",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.loop, onCheckedChange = { vm.setLoop(it) })
                    }
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "Speed: %.1fx".format(state.speed),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Slider(
                            value = state.speed,
                            onValueChange = { vm.setSpeed(it) },
                            valueRange = 0.05f..3f,
                            modifier = Modifier.fillMaxWidth(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            )
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Lock root motion",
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

            InspectorCard("Info") {
                Text(
                    "Bones: ${model.bones.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Sequences: ${model.sequences.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Materials: ${model.textures.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            InspectorCard("Frame / Speed", "Scrub timing or change playback rate.") {
                SliderRow(
                    label = "Frame",
                    value = vm.frame.coerceIn(0f, frameSliderMax),
                    range = 0f..frameSliderMax,
                    readout = "%.1f / %.0f".format(vm.frame, max),
                    onChange = {
                        vm.setPlayback(false)
                        vm.seek(it)
                    }
                )
                Text(
                    "${seq.numFrames} frames @ %.1f fps  [0..%d]".format(seq.fps, max.toInt()),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (seq.numBlends > 1) {
            InspectorCard("Blends", "Blend between GoldSrc animation variants.") {
                SliderRow(
                    label = "Blend 0",
                    value = state.blend0,
                    range = 0f..1f,
                    readout = "%.2f".format(state.blend0),
                    onChange = { vm.setBlend(0, it) }
                )
                if (seq.numBlends >= 4) {
                    SliderRow(
                        label = "Blend 1",
                        value = state.blend1,
                        range = 0f..1f,
                        readout = "%.2f".format(state.blend1),
                        onChange = { vm.setBlend(1, it) }
                    )
                }
            }
        }

        InspectorCard("Sequence Info", "GoldSrc sequence metadata and bounds.") {
            InfoLine("Label", seq.label)
            InfoLine("Activity", "${seq.activity}")
            InfoLine("Blends", "${seq.numBlends}")
            InfoLine("Motion", "type ${seq.motionType} bone ${seq.motionBone}")
            InfoLine("Group", "${seq.seqGroup}")
            InfoLine("Bounds", "${fmt(seq.bbMin.x)}, ${fmt(seq.bbMin.y)}, ${fmt(seq.bbMin.z)}  ->  ${fmt(seq.bbMax.x)}, ${fmt(seq.bbMax.y)}, ${fmt(seq.bbMax.z)}")
        }

        InspectorCard("Events at this frame", "GoldSrc events near the current frame.") {
            val near = seq.events.filter { abs(it.frame - vm.frame) <= 1.01f }
            if (seq.events.isEmpty()) {
                Text("No events in this sequence.", fontSize = 12.sp)
            } else if (near.isEmpty()) {
                Text("No events here (${seq.events.size} total).", fontSize = 12.sp)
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

@Composable
private fun InspectorCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitle(title, subtitle)
            content()
        }
    }
}

@Composable
private fun inspectorSpacing() = 10.dp

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                readout,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            )
        )
    }
}

@Composable
fun BodyTab(vm: MdlViewModel) {
    val state = vm.state
    val model = state.document?.model ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard("Mesh hierarchy", "Choose active submodel per body part.") {
            if (model.bodyParts.isEmpty()) {
                Text("This model has no body parts.", style = MaterialTheme.typography.bodySmall)
            }
            model.bodyParts.forEachIndexed { i, bp ->
                val sel = state.selection.getOrElse(i) { 0 }
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        bp.name.ifBlank { "bodypart $i" },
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

        InspectorCard("Skin family", "Switch skin family without changing geometry.") {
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
            InfoLine("Body value", "${model.bodyValueForSelection(state.selection.toIntArray())}")
            InfoLine("Skin refs", "${model.skinRefs.size} (${model.header.numSkinRef} per family)")
        }

        InspectorCard("Active submodels", "Active submodel per body part.") {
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

@Composable
fun TexturesTab(vm: MdlViewModel, actions: TextureActions) {
    val state = vm.state
    val textures = vm.textures
    if (textures.isEmpty()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InspectorCard("Texture preview", "This model has no embedded texture.") {
                Text(
                    "Load companion T.mdl textures to render and inspect this GoldSrc .mdl.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = actions.openTextures, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    ButtonLabel("Load T.mdl")
                }
            }
        }
        return
    }
    val index = state.selectedTexture.coerceIn(0, textures.lastIndex)
    val tex = textures[index]
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard("Texture preview", "Active texture slot and channel preview.") {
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

        InspectorCard("Surface flags", "GoldSrc texture rendering flags.") {
            FlagRow("Masked (index 255 transparent)", tex.isMasked) {
                vm.setTextureFlag(index, Texture.FLAG_MASKED, it)
            }
            FlagRow("Fullbright", tex.isFullbright) {
                vm.setTextureFlag(index, Texture.FLAG_FULLBRIGHT, it)
            }
            FlagRow("Chrome", tex.isChrome) { vm.setTextureFlag(index, Texture.FLAG_CHROME, it) }
            FlagRow("Additive", tex.isAdditive) { vm.setTextureFlag(index, Texture.FLAG_ADDITIVE, it) }
            FlagRow("Alpha", tex.isAlpha) { vm.setTextureFlag(index, Texture.FLAG_ALPHA, it) }
            FlagRow("No mips", tex.isNoMips) { vm.setTextureFlag(index, Texture.FLAG_NOMIPS, it) }
            FlagRow("Flatshade", tex.isFlatShade) {
                vm.setTextureFlag(index, Texture.FLAG_FLATSHADE, it)
            }
        }

        InspectorCard("Image", "Replacement images are scaled and re-quantized.") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { actions.exportPng(index) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel("Export PNG")
                }
                OutlinedButton(
                    onClick = actions.replacePng,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel("Replace image")
                }
            }
            Text(
                "Output ${tex.width} x ${tex.height}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        InspectorCard("Files", "GoldSrc texture file actions.") {
            Button(onClick = actions.openTextures, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                ButtonLabel("Load T.mdl")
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
                ) { ButtonLabel("Save T.mdl") }
            }
            if (state.document?.model?.textures?.isEmpty() == true && texDoc == null) {
                Text(
                    "Main model has no internal textures. Load its companion T.mdl to render it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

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
        InspectorCard("Viewport & render", "Render mode and camera parameters.") {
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
            ToggleRow("Viewmodel / first-person", state.viewmodelCamera) {
                vm.setViewmodelCamera(it)
            }
            if (state.viewmodelCamera) {
                SliderRow(
                    label = "FOV",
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
                    ) { ButtonLabel("Reset") }
                }
                OffsetRow("Right", state.viewmodelOffsetX) { vm.setViewmodelOffset(0, it) }
                OffsetRow("Up", state.viewmodelOffsetY) { vm.setViewmodelOffset(1, it) }
                OffsetRow("Forward", state.viewmodelOffsetZ) { vm.setViewmodelOffset(2, it) }
            }
        }

        InspectorCard("Skeleton tools", "Visual overlays and rig editing.") {
            ToggleRow("Skeleton", state.showBones) { vm.toggleBones() }
            ToggleRow("Hitboxes", state.showHitboxes) { vm.toggleHitboxes() }
            ToggleRow("Attachments", state.showAttachments) { vm.toggleAttachments() }
            ToggleRow("Grid", state.showGrid) { vm.toggleGrid() }
        }

        InspectorCard("Bones (${model.bones.size})", "Editable GoldSrc bone transforms.") {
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
                                    "$i  ${bone.name.ifBlank { "<bone>" }}",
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
                                if (open) "hide" else "edit",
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
                            ) { ButtonLabel("Reset bone") }
                        }
                    }
                }
            }
        }

        InspectorCard("Hitboxes (${model.hitboxes.size})", "GoldSrc hitbox bone and group assignments.") {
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
                            "Hitbox $i",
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
                                "Bone ${hb.bone}",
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
                                "Group ${hb.group}",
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

        InspectorCard("Attachments (${model.attachments.size})", "GoldSrc attachment bone assignments.") {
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
                            "Bone ${att.bone}",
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InspectorCard("Model diagnostics", "GoldSrc .mdl metadata and bounds.") {
            InfoLine("Name", h.name)
            InfoLine("File", doc.displayName + if (state.dirty) "  (modified)" else "")
            InfoLine("Version", "${h.version}   magic 0x${Integer.toHexString(h.id)}")
            InfoLine("Flags", "0x${Integer.toHexString(h.flags)}")
            InfoLine("Length", "${h.length} bytes")
            InfoLine("Eye", v(h.eyePosition))
            InfoLine("Bounds", "${v(h.bbMin)}  ->  ${v(h.bbMax)}")
        }

        InspectorCard("Contents", "Mesh, rig, sequence, and texture counts.") {
            InfoLine("Bones", "${model.bones.size}")
            InfoLine("Bone controllers", "${model.boneControllers.size}")
            InfoLine("Hitboxes", "${model.hitboxes.size}")
            InfoLine("Attachments", "${model.attachments.size}")
            InfoLine("Sequences", "${model.sequences.size}")
            InfoLine("Sequence groups", "${model.seqGroups.size}")
            InfoLine("Skin families", "${h.numSkinFamilies}")
            InfoLine("Body parts", "${model.bodyParts.size}")
            InfoLine("Triangles", "${model.triangleCount}")
            InfoLine("Vertices", "${model.vertexCount}")
            InfoLine("Textures", "${model.textures.size}")
        }

        InspectorCard("Validation", "Structural checks for this GoldSrc model.") {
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
                            "No structural problems detected.",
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

        InspectorCard("Export", "Save GoldSrc .mdl, companion T.mdl, or decompiled sources.") {
            Button(
                onClick = onDecompileZip,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !state.decompiling
            ) {
                ButtonLabel("Decompile (.qc / .smd)")
            }
            OutlinedButton(
                onClick = onDecompileFolder,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !state.decompiling
            ) { ButtonLabel("Export to folder") }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ButtonLabel("Save / Export .mdl")
                }
                if (state.textureDocument != null) {
                    OutlinedButton(
                        onClick = onSaveTextures,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) { ButtonLabel("Save T.mdl") }
                }
            }
            Text(
                "Edits are written in place: bone values and scales, hitbox bounds, attachment origins, texture flags and same-size texture data. Topology changes are not supported.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.textureDocument != null) {
                Text(
                    "External textures: ${state.textureDocument.displayName}",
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

@Composable
private fun SectionTitle(text: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 2.dp, bottom = 2.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun OffsetRow(label: String, value: Float, onChange: (Float) -> Unit) {
    SliderRow(
        label = label,
        value = value,
        range = -64f..64f,
        readout = "%.1f".format(value),
        onChange = onChange
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun FlagRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun MiniStepper(onMinus: () -> Unit, onPlus: () -> Unit) {
    IconButton(onClick = onMinus, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.height(16.dp))
    }
    IconButton(onClick = onPlus, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(16.dp))
    }
}

private fun channelName(c: Int): String = when (c) {
    0 -> "Pos X"
    1 -> "Pos Y"
    2 -> "Pos Z"
    3 -> "Rot X"
    4 -> "Rot Y"
    else -> "Rot Z"
}

private fun fmt(v: Float): String = "%.2f".format(v)

private fun v(v: dev.hlmv.core.math.Vec3): String = "${fmt(v.x)}, ${fmt(v.y)}, ${fmt(v.z)}"
