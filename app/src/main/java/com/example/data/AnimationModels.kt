package com.example.data

import java.util.UUID

enum class DrawTool(val label: String) {
    BRUSH("Brush"),
    PENCIL("Pencil"),
    ERASER("Eraser"),
    LINE("Line"),
    CIRCLE("Circle"),
    RECT("Rect")
}

enum class CanvasPreset(val label: String, val width: Int, val height: Int) {
    HD_16_9("16:9 HD", 1280, 720),
    SQUARE_1_1("1:1 Square", 1080, 1080),
    PORTRAIT_9_16("9:16 Reel", 720, 1280),
    CLASSIC_4_3("4:3 Classic", 1024, 768)
}

data class StrokePoint(
    val x: Float,
    val y: Float
)

data class VectorStroke(
    val id: String = UUID.randomUUID().toString().take(8),
    val points: List<StrokePoint>,
    val colorArgb: Long = 0xFF111827,
    val widthNorm: Float = 0.009f,
    val opacity: Float = 1f,
    val tool: DrawTool = DrawTool.BRUSH,
    val zOrder: Int = 0,
    val filled: Boolean = false
)

/**
 * Independent instance placed on a canvas layer. Modifying this instance
 * never modifies the source asset in BuiltInAssetCatalog.
 */
data class AssetInstance(
    val id: String = UUID.randomUUID().toString().take(8),
    val assetId: String,
    val name: String,
    val isBuiltIn: Boolean = true,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 0.45f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val flipX: Boolean = false,
    val zOrder: Int = 0,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val imageBase64: String? = null
)

data class AnimationLayer(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Layer 1",
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val strokes: List<VectorStroke> = emptyList(),
    val assets: List<AssetInstance> = emptyList()
)

data class AnimationFrame(
    val id: String = UUID.randomUUID().toString().take(8),
    val layers: List<AnimationLayer> = listOf(AnimationLayer(name = "Layer 1")),
    val durationMultiplier: Int = 1,
    val label: String = ""
)

data class ProjectVersionRecord(
    val id: String = UUID.randomUUID().toString().take(8),
    val projectId: String = "",
    val label: String = "Snapshot",
    val timestampMillis: Long = System.currentTimeMillis(),
    val frameCount: Int = 1,
    val sceneJson: String = ""
)

data class AnimationScene(
    val canvasWidth: Int = 1024,
    val canvasHeight: Int = 768,
    val fps: Int = 12,
    val backgroundColorArgb: Long = 0xFFFFFFFF,
    val frames: List<AnimationFrame> = listOf(AnimationFrame()),
    val characters: List<CharacterRig> = emptyList(),
    val tracks: List<AnimationTrack> = emptyList(),
    val effects: List<AppliedEffect> = emptyList(),
    val sequenceMeta: AnimationSequenceMeta = AnimationSequenceMeta()
) {
    val maxLayerCount: Int
        get() = frames.maxOfOrNull { it.layers.size }?.coerceAtLeast(1) ?: 1

    fun deepCopyFrameWithNewIds(frameIndex: Int): AnimationFrame {
        val src = frames[frameIndex.coerceIn(0, frames.lastIndex)]
        return src.copy(
            id = UUID.randomUUID().toString().take(8),
            layers = src.layers.map { layer ->
                layer.copy(
                    id = UUID.randomUUID().toString().take(8),
                    strokes = layer.strokes.map { s ->
                        s.copy(id = UUID.randomUUID().toString().take(8))
                    },
                    assets = layer.assets.map { a ->
                        a.copy(id = UUID.randomUUID().toString().take(8))
                    }
                )
            }
        )
    }

    companion object {
        fun starterStickFigure(): AnimationScene {
            val headPoints = (0..18).map { i ->
                val angle = (i.toFloat() / 18f) * (Math.PI * 2.0)
                StrokePoint(
                    x = (0.5f + Math.cos(angle).toFloat() * 0.048f),
                    y = (0.29f + Math.sin(angle).toFloat() * 0.064f)
                )
            }
            val strokes = listOf(
                VectorStroke(id = "head", points = headPoints, colorArgb = 0xFF1E293B, widthNorm = 0.0085f),
                VectorStroke(id = "eye_l", points = listOf(StrokePoint(0.485f, 0.28f), StrokePoint(0.486f, 0.286f)), colorArgb = 0xFF1E293B, widthNorm = 0.011f),
                VectorStroke(id = "eye_r", points = listOf(StrokePoint(0.515f, 0.28f), StrokePoint(0.516f, 0.286f)), colorArgb = 0xFF1E293B, widthNorm = 0.011f),
                VectorStroke(id = "smile", points = listOf(StrokePoint(0.485f, 0.308f), StrokePoint(0.5f, 0.318f), StrokePoint(0.515f, 0.308f)), colorArgb = 0xFF7C5CFC, widthNorm = 0.007f),
                VectorStroke(id = "torso", points = listOf(StrokePoint(0.5f, 0.355f), StrokePoint(0.5f, 0.56f)), colorArgb = 0xFF1E293B, widthNorm = 0.009f),
                VectorStroke(id = "arm_l", points = listOf(StrokePoint(0.5f, 0.40f), StrokePoint(0.43f, 0.45f), StrokePoint(0.39f, 0.51f)), colorArgb = 0xFF1E293B, widthNorm = 0.0085f),
                VectorStroke(id = "arm_r", points = listOf(StrokePoint(0.5f, 0.40f), StrokePoint(0.57f, 0.44f), StrokePoint(0.62f, 0.38f)), colorArgb = 0xFF1E293B, widthNorm = 0.0085f),
                VectorStroke(id = "leg_l", points = listOf(StrokePoint(0.5f, 0.56f), StrokePoint(0.455f, 0.67f), StrokePoint(0.43f, 0.77f)), colorArgb = 0xFF1E293B, widthNorm = 0.009f),
                VectorStroke(id = "leg_r", points = listOf(StrokePoint(0.5f, 0.56f), StrokePoint(0.55f, 0.67f), StrokePoint(0.575f, 0.77f)), colorArgb = 0xFF1E293B, widthNorm = 0.009f)
            )
            val starterRig = CharacterRig(
                id = "rig_starter",
                name = "Starter Figure",
                rootPartId = "part_torso",
                parts = listOf(
                    CharacterPart(id = "part_torso", characterId = "rig_starter", name = "torso", parentPartId = null, strokeIds = listOf("torso"), pivotX = 0.5f, pivotY = 0.56f, attachX = 0.5f, attachY = 0.56f, zOrder = 2),
                    CharacterPart(id = "part_head", characterId = "rig_starter", name = "head", parentPartId = "part_torso", strokeIds = listOf("head", "eye_l", "eye_r", "smile"), pivotX = 0.5f, pivotY = 0.355f, attachX = 0.5f, attachY = 0.355f, zOrder = 3),
                    CharacterPart(id = "part_arm_l", characterId = "rig_starter", name = "left_arm", parentPartId = "part_torso", strokeIds = listOf("arm_l"), pivotX = 0.5f, pivotY = 0.40f, attachX = 0.5f, attachY = 0.40f, zOrder = 1),
                    CharacterPart(id = "part_arm_r", characterId = "rig_starter", name = "right_arm", parentPartId = "part_torso", strokeIds = listOf("arm_r"), pivotX = 0.5f, pivotY = 0.40f, attachX = 0.5f, attachY = 0.40f, zOrder = 4),
                    CharacterPart(id = "part_leg_l", characterId = "rig_starter", name = "left_leg", parentPartId = "part_torso", strokeIds = listOf("leg_l"), pivotX = 0.5f, pivotY = 0.56f, attachX = 0.5f, attachY = 0.56f, zOrder = 0),
                    CharacterPart(id = "part_leg_r", characterId = "rig_starter", name = "right_leg", parentPartId = "part_torso", strokeIds = listOf("leg_r"), pivotX = 0.5f, pivotY = 0.56f, attachX = 0.5f, attachY = 0.56f, zOrder = 1)
                )
            )
            return AnimationScene(
                canvasWidth = 1024,
                canvasHeight = 768,
                fps = 10,
                backgroundColorArgb = 0xFFFFFFFF,
                frames = listOf(
                    AnimationFrame(
                        layers = listOf(
                            AnimationLayer(
                                name = "Background",
                                strokes = listOf(
                                    VectorStroke(
                                        id = "ground",
                                        points = listOf(StrokePoint(0.12f, 0.78f), StrokePoint(0.88f, 0.78f)),
                                        colorArgb = 0xFFCBD5E1,
                                        widthNorm = 0.006f
                                    )
                                )
                            ),
                            AnimationLayer(name = "Character", strokes = strokes)
                        )
                    )
                ),
                characters = listOf(starterRig)
            )
        }
    }
}
