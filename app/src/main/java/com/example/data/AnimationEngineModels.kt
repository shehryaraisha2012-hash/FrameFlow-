package com.example.data

import java.util.UUID

enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In-Out"),
    SMOOTH_STEP("Smooth")
}

enum class TrackTargetType {
    CHARACTER_PART,
    ASSET_INSTANCE,
    LAYER,
    CAMERA
}

data class AnimationKeyframe(
    val id: String = UUID.randomUUID().toString().take(8),
    val frameIndex: Int,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rotationDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val bendX: Float = 0f,
    val easing: EasingType = EasingType.SMOOTH_STEP
)

data class AnimationTrack(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val targetType: TrackTargetType = TrackTargetType.CHARACTER_PART,
    val targetId: String,
    val keyframes: List<AnimationKeyframe> = emptyList(),
    val muted: Boolean = false
)

data class AnimationSequenceMeta(
    val startFrame: Int = 0,
    val endFrame: Int = 0,
    val playbackSpeed: Float = 1f,
    val looping: Boolean = true,
    val reversePlayback: Boolean = false
)

data class MotionKeyframeSpec(
    val t: Float, // Normalized progress 0.0 .. 1.0
    val easing: EasingType = EasingType.SMOOTH_STEP,
    val partTransforms: Map<String, PartPoseTransform> = emptyMap()
)

data class AnimationValidationReport(
    val isValid: Boolean,
    val qualityScore: Int, // 0..100
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val identityPreserved: Boolean = true,
    val hierarchyIntact: Boolean = true
)
