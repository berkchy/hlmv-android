package dev.hlmv.app.render

import dev.hlmv.core.model.Texture
import dev.hlmv.core.render.MeshBuilder

class Scene(
    val textures: List<Texture>,
    val mesh: MeshBuilder.BuiltMesh,
    val boneMatrices: FloatArray,
    val boneLines: FloatArray,
    val hitboxLines: FloatArray,
    val attachmentLines: FloatArray,
    val showBones: Boolean,
    val showHitboxes: Boolean,
    val showAttachments: Boolean,
    val showGrid: Boolean,
    val mode: Int,
    val textureVersion: Int
) {
    val wireframe: Boolean get() = mode == 2 || mode == 3
    val drawMesh: Boolean get() = mode != 2
}
