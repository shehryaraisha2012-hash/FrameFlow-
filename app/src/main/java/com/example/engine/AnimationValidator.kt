package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.AnimationValidationReport
import com.example.data.CharacterRig
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Quality control validator for AI-generated and keyframe-baked animations.
 * Verifies identity preservation, proportions, hierarchy continuity, NaN/Inf safety,
 * and excessive frame-to-frame jumps.
 */
object AnimationValidator {

    fun validate(
        sourceFrame: AnimationFrame,
        generatedFrames: List<AnimationFrame>,
        rig: CharacterRig? = null
    ): AnimationValidationReport {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var identityPreserved = true
        var hierarchyIntact = true
        var score = 100

        if (generatedFrames.isEmpty()) {
            return AnimationValidationReport(
                isValid = false,
                qualityScore = 0,
                errors = listOf("No animation frames were generated."),
                identityPreserved = false,
                hierarchyIntact = false
            )
        }

        val sourceStrokes = sourceFrame.layers.flatMap { it.strokes }
        val sourceCount = sourceStrokes.size
        val sourceColors = sourceStrokes.map { it.colorArgb }.toSet()

        if (sourceCount == 0 && sourceFrame.layers.all { it.assets.isEmpty() }) {
            errors.add("Source frame has no drawable strokes or assets.")
            return AnimationValidationReport(false, 0, errors, warnings, false, false)
        }

        var prevCentroids: List<Pair<Float, Float>>? = null
        var anyMotion = false

        generatedFrames.forEachIndexed { fi, frame ->
            val fStrokes = frame.layers.flatMap { it.strokes }
            if (fStrokes.size != sourceCount && sourceCount > 0) {
                identityPreserved = false
                warnings.add("Frame ${fi + 1} stroke count (${fStrokes.size}) differs from original ($sourceCount).")
                score -= 15
            }

            // Check colors preserved
            if (sourceColors.isNotEmpty()) {
                val fColors = fStrokes.map { it.colorArgb }.toSet()
                if (!fColors.containsAll(sourceColors)) {
                    identityPreserved = false
                    warnings.add("Frame ${fi + 1} altered original stroke colors.")
                    score -= 10
                }
            }

            // Check NaN/Inf & extreme bounds
            var invalidCoords = 0
            val centroids = mutableListOf<Pair<Float, Float>>()
            fStrokes.forEach { s ->
                s.points.forEach { p ->
                    if (!p.x.isFinite() || !p.y.isFinite()) invalidCoords++
                }
                if (s.points.isNotEmpty()) {
                    val cx = s.points.map { it.x }.average().toFloat()
                    val cy = s.points.map { it.y }.average().toFloat()
                    centroids.add(cx to cy)
                }
            }
            if (invalidCoords > 0) {
                errors.add("Frame ${fi + 1} contains invalid (NaN/Infinite) coordinates.")
                score -= 40
            }

            // Frame-to-frame jump / detachment check
            val prev = prevCentroids
            if (prev != null && prev.size == centroids.size) {
                var maxJump = 0f
                for (i in centroids.indices) {
                    val d = hypot(centroids[i].first - prev[i].first, centroids[i].second - prev[i].second)
                    if (d > maxJump) maxJump = d
                    if (d > 0.004f) anyMotion = true
                }
                if (maxJump > 0.34f) {
                    hierarchyIntact = false
                    warnings.add("Large jump detected entering frame ${fi + 1} (${(maxJump * 100).toInt()}% of canvas). Consider more frames or smoother motion.")
                    score -= 15
                }
            }
            prevCentroids = centroids
        }

        if (!anyMotion && generatedFrames.size > 1) {
            warnings.add("Very little motion detected across frames. Try a clearer action prompt (e.g., 'walk right' or 'big jump').")
            score -= 12
        }

        if (rig != null) {
            val rigVal = CharacterRigEngine.validateRig(rig)
            if (!rigVal.isValid) {
                hierarchyIntact = false
                warnings.addAll(rigVal.errors)
                score -= 15
            }
        }

        // Check vertical bounding proportion sanity vs source
        val srcBounds = strokeBoundsHeight(sourceStrokes)
        val genFirstBounds = strokeBoundsHeight(generatedFrames.first().layers.flatMap { it.strokes })
        if (srcBounds > 0.05f && genFirstBounds > 0.01f) {
            val ratio = genFirstBounds / srcBounds
            if (abs(1f - ratio) > 0.55f) {
                warnings.add("First generated frame scaled noticeably (${(ratio * 100).toInt()}% of original height).")
                score -= 10
            }
        }

        return AnimationValidationReport(
            isValid = errors.isEmpty(),
            qualityScore = score.coerceIn(0, 100),
            errors = errors,
            warnings = warnings,
            identityPreserved = identityPreserved,
            hierarchyIntact = hierarchyIntact
        )
    }

    private fun strokeBoundsHeight(strokes: List<com.example.data.VectorStroke>): Float {
        val pts = strokes.flatMap { it.points }
        if (pts.isEmpty()) return 0f
        return pts.maxOf { it.y } - pts.minOf { it.y }
    }
}
