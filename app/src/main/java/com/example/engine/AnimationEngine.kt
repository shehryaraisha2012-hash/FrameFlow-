package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.AnimationKeyframe
import com.example.data.AnimationScene
import com.example.data.AppliedEffect
import com.example.data.CharacterRig
import com.example.data.EasingType
import com.example.data.EffectType
import com.example.data.MotionKeyframeSpec
import com.example.data.PartPoseTransform
import kotlin.math.PI
import kotlin.math.sin

/**
 * Deterministic 2D animation engine supporting easing curves, keyframe interpolation,
 * non-destructive hierarchical rig baking, timeline reordering, and effects evaluation.
 */
object AnimationEngine {

    fun evaluateEasing(rawT: Float, easing: EasingType): Float {
        val t = rawT.coerceIn(0f, 1f)
        return when (easing) {
            EasingType.LINEAR -> t
            EasingType.EASE_IN -> t * t
            EasingType.EASE_OUT -> 1f - (1f - t) * (1f - t)
            EasingType.EASE_IN_OUT -> if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) / 2f
            EasingType.SMOOTH_STEP -> t * t * (3f - 2f * t)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpAngleDeg(a: Float, b: Float, t: Float): Float {
        val diff = ((b - a + 540f) % 360f) - 180f
        return a + diff * t
    }

    fun interpolateTransform(
        from: PartPoseTransform,
        to: PartPoseTransform,
        rawT: Float,
        easing: EasingType = EasingType.SMOOTH_STEP
    ): PartPoseTransform {
        val e = evaluateEasing(rawT, easing)
        return PartPoseTransform(
            dx = lerp(from.dx, to.dx, e),
            dy = lerp(from.dy, to.dy, e),
            rotationDeg = lerpAngleDeg(from.rotationDeg, to.rotationDeg, e),
            scaleX = lerp(from.scaleX, to.scaleX, e),
            scaleY = lerp(from.scaleY, to.scaleY, e),
            bendX = lerp(from.bendX, to.bendX, e),
            flipX = if (e < 0.5f) from.flipX else to.flipX
        )
    }

    fun sampleKeyframeTrack(keyframes: List<AnimationKeyframe>, frameIndex: Int): AnimationKeyframe? {
        if (keyframes.isEmpty()) return null
        val sorted = keyframes.sortedBy { it.frameIndex }
        if (frameIndex <= sorted.first().frameIndex) return sorted.first()
        if (frameIndex >= sorted.last().frameIndex) return sorted.last()

        var prev = sorted.first()
        var next = sorted.last()
        for (i in 0 until sorted.lastIndex) {
            if (frameIndex in sorted[i].frameIndex..sorted[i + 1].frameIndex) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }
        val span = (next.frameIndex - prev.frameIndex).coerceAtLeast(1).toFloat()
        val rawT = (frameIndex - prev.frameIndex) / span
        val e = evaluateEasing(rawT, prev.easing)

        return AnimationKeyframe(
            frameIndex = frameIndex,
            dx = lerp(prev.dx, next.dx, e),
            dy = lerp(prev.dy, next.dy, e),
            rotationDeg = lerp(prev.rotationDeg, next.rotationDeg, e),
            scaleX = lerp(prev.scaleX, next.scaleX, e),
            scaleY = lerp(prev.scaleY, next.scaleY, e),
            opacity = lerp(prev.opacity, next.opacity, e),
            visible = if (e < 0.5f) prev.visible else next.visible,
            bendX = lerp(prev.bendX, next.bendX, e),
            easing = prev.easing
        )
    }

    /**
     * Bakes compact pose keyframes (typically 3-6 poses from Gemini) across [frameCount] frames
     * with smooth easing and hierarchical parent->child rig propagation.
     */
    fun bakeMotionKeyframes(
        sourceFrame: AnimationFrame,
        rig: CharacterRig,
        keyframeSpecs: List<MotionKeyframeSpec>,
        frameCount: Int
    ): List<AnimationFrame> {
        val count = frameCount.coerceIn(2, 36)
        if (keyframeSpecs.isEmpty()) return listOf(CharacterRigEngine.applyPoseToFrame(sourceFrame, rig, emptyMap()))

        val sorted = keyframeSpecs.sortedBy { it.t.coerceIn(0f, 1f) }
        val partNames = (rig.parts.map { it.name } + sorted.flatMap { it.partTransforms.keys }).distinct()

        return List(count) { frameIdx ->
            val globalT = if (count == 1) 0f else frameIdx.toFloat() / (count - 1).toFloat()
            val (prev, next) = when {
                globalT <= sorted.first().t -> sorted.first() to sorted.first()
                globalT >= sorted.last().t -> sorted.last() to sorted.last()
                else -> {
                    var pair = sorted.first() to sorted.last()
                    for (i in 0 until sorted.lastIndex) {
                        if (globalT in sorted[i].t..sorted[i + 1].t) {
                            pair = sorted[i] to sorted[i + 1]
                            break
                        }
                    }
                    pair
                }
            }
            val span = (next.t - prev.t)
            val localT = if (span <= 0.0001f) 0f else ((globalT - prev.t) / span).coerceIn(0f, 1f)

            val interpolatedPoses = mutableMapOf<String, PartPoseTransform>()
            partNames.forEach { name ->
                val a = prev.partTransforms[name] ?: prev.partTransforms[name.lowercase()] ?: PartPoseTransform()
                val b = next.partTransforms[name] ?: next.partTransforms[name.lowercase()] ?: PartPoseTransform()
                interpolatedPoses[name] = interpolateTransform(a, b, localT, prev.easing)
            }

            CharacterRigEngine.applyPoseToFrame(
                sourceFrame = sourceFrame,
                rig = rig,
                poseOverrides = interpolatedPoses,
                newIds = true
            )
        }
    }

    /**
     * Evaluates an active AppliedEffect for a specific frame index and returns
     * opacity multiplier + optional transform deltas (dx, dy, scale, rotation).
     */
    data class EffectEval(
        val opacityMultiplier: Float = 1f,
        val dx: Float = 0f,
        val dy: Float = 0f,
        val scaleMultiplier: Float = 1f,
        val rotationOffsetDeg: Float = 0f,
        val blurAlphaHint: Float = 0f,
        val motionTrailCount: Int = 0
    )

    fun evaluateEffectsForFrame(
        effects: List<AppliedEffect>,
        frameIndex: Int,
        targetId: String = "scene",
        layerIndex: Int = -1
    ): EffectEval {
        var opacity = 1f
        var dx = 0f
        var dy = 0f
        var scale = 1f
        var rot = 0f
        var blur = 0f
        var trail = 0

        effects.forEach { fx ->
            if (!fx.enabled) return@forEach
            if (frameIndex !in fx.startFrame..fx.endFrame) return@forEach
            val matchesTarget = fx.targetId == "scene" ||
                fx.targetId == targetId ||
                (fx.targetLayerIndex >= 0 && fx.targetLayerIndex == layerIndex)
            if (!matchesTarget) return@forEach

            val span = (fx.endFrame - fx.startFrame).coerceAtLeast(1).toFloat()
            val progress = ((frameIndex - fx.startFrame) / span).coerceIn(0f, 1f)
            val intensity = fx.intensity.coerceIn(0f, 1f)

            when (fx.type) {
                EffectType.FADE_IN -> opacity *= (progress * fx.opacity + (1f - intensity) * (1f - progress)).coerceIn(0f, 1f)
                EffectType.FADE_OUT -> opacity *= ((1f - progress) * fx.opacity).coerceIn(0f, 1f)
                EffectType.OPACITY -> opacity *= fx.opacity.coerceIn(0f, 1f)
                EffectType.SCALE_PULSE -> scale *= (1f + sin(progress * PI * 2.0).toFloat() * 0.14f * intensity)
                EffectType.ROTATE_SPIN -> rot += progress * 360f * intensity
                EffectType.SHAKE -> {
                    val mag = 0.022f * intensity * (1f - progress * 0.5f)
                    dx += sin(frameIndex * 11.3f) * mag
                    dy += sin(frameIndex * 17.7f) * mag * 0.6f
                }
                EffectType.MOTION_TRAIL -> trail = maxOf(trail, (1 + (intensity * 3f).toInt()).coerceIn(1, 4))
                EffectType.BLUR -> blur = maxOf(blur, intensity)
            }
        }
        return EffectEval(opacity.coerceIn(0f, 1f), dx, dy, scale.coerceIn(0.25f, 3f), rot, blur, trail)
    }

    // --- Timeline Operations ---

    fun reorderFrame(scene: AnimationScene, fromIndex: Int, toIndex: Int): AnimationScene {
        if (fromIndex !in scene.frames.indices || toIndex !in scene.frames.indices || fromIndex == toIndex) return scene
        val list = scene.frames.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        return scene.copy(frames = list)
    }

    fun reverseFrames(scene: AnimationScene): AnimationScene =
        scene.copy(frames = scene.frames.reversed())

    fun setFrameDuration(scene: AnimationScene, frameIndex: Int, multiplier: Int): AnimationScene {
        if (frameIndex !in scene.frames.indices) return scene
        return scene.copy(
            frames = scene.frames.mapIndexed { i, f ->
                if (i == frameIndex) f.copy(durationMultiplier = multiplier.coerceIn(1, 10)) else f
            }
        )
    }
}
