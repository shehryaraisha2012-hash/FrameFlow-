package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.AnimationLayer
import com.example.data.AssetInstance
import com.example.data.DrawTool
import com.example.data.EasingType
import com.example.data.StrokePoint
import com.example.data.VectorStroke
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates smooth, eased In-Between frames between any two existing timeline frames
 * (e.g. "in frame number one to frame number two, add in-betweens").
 *
 * Matches strokes by ID first, then by geometric centroid/type similarity, and resamples
 * unmatched point counts cleanly by arc length so hand-drawn artwork morphs without glitches.
 */
object InBetweenEngine {

    data class InBetweenRequest(
        val fromFrameIndex: Int, // 0-based
        val toFrameIndex: Int,   // 0-based
        val inBetweenCount: Int
    )

    private val WORD_TO_NUM = mapOf(
        "one" to 1, "first" to 1, "1st" to 1,
        "two" to 2, "second" to 2, "2nd" to 2,
        "three" to 3, "third" to 3, "3rd" to 3,
        "four" to 4, "fourth" to 4, "4th" to 4,
        "five" to 5, "fifth" to 5, "5th" to 5,
        "six" to 6, "sixth" to 6, "6th" to 6,
        "seven" to 7, "seventh" to 7, "7th" to 7,
        "eight" to 8, "eighth" to 8, "8th" to 8,
        "nine" to 9, "ninth" to 9, "9th" to 9,
        "ten" to 10, "tenth" to 10, "10th" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20
    )

    private val IN_BETWEEN_TRIGGER_REGEX = Regex(
        "\\b(in[-\\s]?betweens?|tween(?:ing|s)?|interpolate)\\b",
        RegexOption.IGNORE_CASE
    )

    private val FRAME_REF_REGEX = Regex(
        "\\b(?:frame\\s*(?:number|no\\.?|#)?\\s*|f)(\\d+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth)\\b",
        RegexOption.IGNORE_CASE
    )

    private val SHORT_RANGE_REGEX = Regex(
        "\\b(?:frame\\s*(?:number|no\\.?|#)?\\s*)(\\d+|one|two|three|four|five|six|seven|eight|nine|ten)\\s*(?:to|and|->|→|-)\\s*(\\d+|one|two|three|four|five|six|seven|eight|nine|ten)\\b",
        RegexOption.IGNORE_CASE
    )

    private val COUNT_REGEX = Regex(
        "(?:add|create|make|generate|with|insert)\\s+(\\d+|one|two|three|four|five|six|seven|eight|nine|ten|twelve)\\s+(?:smooth\\s+)?(?:in[-\\s]?betweens?|tweens?|frames?)",
        RegexOption.IGNORE_CASE
    )

    private fun parseTokenNumber(token: String): Int? {
        val clean = token.trim().lowercase()
        return clean.toIntOrNull() ?: WORD_TO_NUM[clean]
    }

    fun isInBetweenInstruction(instruction: String): Boolean =
        IN_BETWEEN_TRIGGER_REGEX.containsMatchIn(instruction)

    /**
     * Parses requests like:
     * - "in frame number one to frame number two, add in-betweens"
     * - "add 6 in-betweens between frame 2 and frame 3"
     * - "between frame 1 to 2 add 4 inbetweens"
     */
    fun parseInBetweenRequest(
        instruction: String,
        totalFrames: Int,
        currentFrameIndex: Int,
        fallbackCount: Int = 5
    ): InBetweenRequest? {
        if (!isInBetweenInstruction(instruction)) return null
        if (totalFrames < 2) return null

        val explicitCount = COUNT_REGEX.find(instruction)?.groupValues?.getOrNull(1)
            ?.let(::parseTokenNumber)
            ?.coerceIn(1, 24)
            ?: fallbackCount.coerceIn(1, 24)

        val frameRefs = FRAME_REF_REGEX.findAll(instruction)
            .mapNotNull { m -> parseTokenNumber(m.groupValues[1]) }
            .toList()

        val pairOneBased: Pair<Int, Int> = when {
            frameRefs.size >= 2 -> frameRefs[0] to frameRefs[1]
            else -> {
                val shortMatch = SHORT_RANGE_REGEX.find(instruction)
                val a = shortMatch?.groupValues?.getOrNull(1)?.let(::parseTokenNumber)
                val b = shortMatch?.groupValues?.getOrNull(2)?.let(::parseTokenNumber)
                if (a != null && b != null) {
                    a to b
                } else {
                    // Default adjacent pair from current frame
                    val base = (currentFrameIndex + 1).coerceIn(1, totalFrames - 1)
                    base to (base + 1)
                }
            }
        }

        val fromIdx = (pairOneBased.first - 1).coerceIn(0, totalFrames - 1)
        val toIdx = (pairOneBased.second - 1).coerceIn(0, totalFrames - 1)
        if (fromIdx == toIdx) {
            val altTo = if (fromIdx < totalFrames - 1) fromIdx + 1 else fromIdx - 1
            return InBetweenRequest(min(fromIdx, altTo), max(fromIdx, altTo), explicitCount)
        }
        return InBetweenRequest(min(fromIdx, toIdx), max(fromIdx, toIdx), explicitCount)
    }

    /**
     * Generates [count] smooth intermediate frames strictly between [fromFrame] and [toFrame].
     * Does not include [fromFrame] or [toFrame] themselves so insertion never duplicates keyframes.
     */
    fun generateInBetweens(
        fromFrame: AnimationFrame,
        toFrame: AnimationFrame,
        count: Int,
        easing: EasingType = EasingType.SMOOTH_STEP
    ): List<AnimationFrame> {
        val n = count.coerceIn(1, 24)
        val layerCount = maxOf(fromFrame.layers.size, toFrame.layers.size)
        return List(n) { i ->
            val rawT = (i + 1).toFloat() / (n + 1).toFloat()
            val t = AnimationEngine.evaluateEasing(rawT, easing)
            val layers = List(layerCount) { li ->
                val la = fromFrame.layers.getOrNull(li)
                val lb = toFrame.layers.getOrNull(li)
                interpolateLayer(la, lb, t, li)
            }
            AnimationFrame(
                id = "ib_${UUID.randomUUID().toString().take(8)}",
                layers = layers,
                label = "IB ${i + 1}",
                durationMultiplier = 1
            )
        }
    }

    private fun interpolateLayer(
        la: AnimationLayer?,
        lb: AnimationLayer?,
        t: Float,
        layerIndex: Int
    ): AnimationLayer {
        val name = la?.name ?: lb?.name ?: "Layer ${layerIndex + 1}"
        val visible = (la?.visible ?: true) || (lb?.visible ?: true)
        val opacity = lerp(la?.opacity ?: 0f, lb?.opacity ?: 0f, t).coerceIn(0f, 1f)
        val strokes = interpolateStrokes(la?.strokes.orEmpty(), lb?.strokes.orEmpty(), t)
        val assets = interpolateAssets(la?.assets.orEmpty(), lb?.assets.orEmpty(), t)
        return AnimationLayer(
            id = "ibl_${UUID.randomUUID().toString().take(8)}",
            name = name,
            visible = visible,
            locked = false,
            opacity = opacity,
            strokes = strokes,
            assets = assets
        )
    }

    private fun interpolateStrokes(
        strokesA: List<VectorStroke>,
        strokesB: List<VectorStroke>,
        t: Float
    ): List<VectorStroke> {
        if (strokesA.isEmpty() && strokesB.isEmpty()) return emptyList()

        val unmatchedA = strokesA.toMutableList()
        val unmatchedB = strokesB.toMutableList()
        val pairs = mutableListOf<Pair<VectorStroke?, VectorStroke?>>()

        // 1. Exact ID match first (preserves copied/edited rigs & keyframes cleanly)
        val bById = strokesB.associateBy { it.id }
        val matchedIds = mutableSetOf<String>()
        strokesA.forEach { a ->
            val b = bById[a.id]
            if (b != null) {
                pairs += a to b
                matchedIds += a.id
            }
        }
        unmatchedA.removeAll { it.id in matchedIds }
        unmatchedB.removeAll { it.id in matchedIds }

        // 2. Smart positional centroid match for hand-drawn frames with different stroke IDs
        val usedBIndices = mutableSetOf<Int>()
        val usedAIndices = mutableSetOf<Int>()
        unmatchedA.forEachIndexed { ai, sa ->
            val ca = centroid(sa.points)
            var bestBi = -1
            var bestDist = Float.MAX_VALUE
            unmatchedB.forEachIndexed { bi, sb ->
                if (bi in usedBIndices) return@forEachIndexed
                if (sa.filled != sb.filled) return@forEachIndexed
                if ((sa.tool == DrawTool.RECT || sa.tool == DrawTool.CIRCLE) != (sb.tool == DrawTool.RECT || sb.tool == DrawTool.CIRCLE)) {
                    return@forEachIndexed
                }
                val cb = centroid(sb.points)
                val d = hypot((ca.x - cb.x).toDouble(), (ca.y - cb.y).toDouble()).toFloat()
                if (d < bestDist && d < 0.45f) {
                    bestDist = d
                    bestBi = bi
                }
            }
            if (bestBi >= 0) {
                usedAIndices += ai
                usedBIndices += bestBi
                pairs += sa to unmatchedB[bestBi]
            }
        }

        unmatchedA.forEachIndexed { ai, sa ->
            if (ai !in usedAIndices) pairs += sa to null
        }
        unmatchedB.forEachIndexed { bi, sb ->
            if (bi !in usedBIndices) pairs += null to sb
        }

        return pairs.mapNotNull { (sa, sb) ->
            when {
                sa != null && sb != null -> morphStroke(sa, sb, t)
                sa != null -> {
                    val alpha = (sa.opacity * (1f - t)).coerceIn(0f, 1f)
                    if (alpha <= 0.03f) null else sa.copy(
                        id = "ibs_${UUID.randomUUID().toString().take(8)}",
                        opacity = alpha
                    )
                }
                sb != null -> {
                    val alpha = (sb.opacity * t).coerceIn(0f, 1f)
                    if (alpha <= 0.03f) null else sb.copy(
                        id = "ibs_${UUID.randomUUID().toString().take(8)}",
                        opacity = alpha
                    )
                }
                else -> null
            }
        }
    }

    private fun morphStroke(a: VectorStroke, b: VectorStroke, t: Float): VectorStroke {
        val targetCount = maxOf(a.points.size, b.points.size).coerceAtLeast(1)
        val ptsA = if (a.tool == DrawTool.LINE || a.tool == DrawTool.RECT || a.tool == DrawTool.CIRCLE) {
            listOf(a.points.first(), a.points.last())
        } else {
            resamplePoints(a.points, targetCount)
        }
        val ptsB = if (b.tool == DrawTool.LINE || b.tool == DrawTool.RECT || b.tool == DrawTool.CIRCLE) {
            listOf(b.points.first(), b.points.last())
        } else {
            resamplePoints(b.points, ptsA.size)
        }
        val morphedPts = List(ptsA.size) { idx ->
            val p0 = ptsA[idx]
            val p1 = ptsB[idx]
            StrokePoint(
                x = lerp(p0.x, p1.x, t),
                y = lerp(p0.y, p1.y, t)
            )
        }
        return VectorStroke(
            id = "ibs_${UUID.randomUUID().toString().take(8)}",
            points = morphedPts,
            colorArgb = lerpColorArgb(a.colorArgb, b.colorArgb, t),
            widthNorm = lerp(a.widthNorm, b.widthNorm, t),
            opacity = lerp(a.opacity, b.opacity, t).coerceIn(0f, 1f),
            tool = if (t < 0.5f) a.tool else b.tool,
            filled = if (t < 0.5f) a.filled else b.filled,
            zOrder = if (t < 0.5f) a.zOrder else b.zOrder
        )
    }

    private fun interpolateAssets(
        assetsA: List<AssetInstance>,
        assetsB: List<AssetInstance>,
        t: Float
    ): List<AssetInstance> {
        if (assetsA.isEmpty() && assetsB.isEmpty()) return emptyList()
        val bById = assetsB.associateBy { it.id }
        val bByAssetId = assetsB.groupBy { it.assetId }
        val matchedBIds = mutableSetOf<String>()
        val out = mutableListOf<AssetInstance>()

        assetsA.forEach { a ->
            val b = bById[a.id]
                ?: bByAssetId[a.assetId]?.firstOrNull { it.id !in matchedBIds }
            if (b != null) {
                matchedBIds += b.id
                out += a.copy(
                    id = "iba_${UUID.randomUUID().toString().take(8)}",
                    x = lerp(a.x, b.x, t),
                    y = lerp(a.y, b.y, t),
                    scale = lerp(a.scale, b.scale, t),
                    scaleX = lerp(a.scaleX, b.scaleX, t),
                    scaleY = lerp(a.scaleY, b.scaleY, t),
                    rotationDeg = lerpAngleDeg(a.rotationDeg, b.rotationDeg, t),
                    opacity = lerp(a.opacity, b.opacity, t).coerceIn(0f, 1f)
                )
            } else {
                val op = (a.opacity * (1f - t)).coerceIn(0f, 1f)
                if (op > 0.03f) {
                    out += a.copy(id = "iba_${UUID.randomUUID().toString().take(8)}", opacity = op)
                }
            }
        }
        assetsB.forEach { b ->
            if (b.id !in matchedBIds) {
                val op = (b.opacity * t).coerceIn(0f, 1f)
                if (op > 0.03f) {
                    out += b.copy(id = "iba_${UUID.randomUUID().toString().take(8)}", opacity = op)
                }
            }
        }
        return out
    }

    /** Resamples a polyline evenly along arc length to [targetCount] points. */
    fun resamplePoints(points: List<StrokePoint>, targetCount: Int): List<StrokePoint> {
        if (points.isEmpty()) return emptyList()
        if (targetCount <= 1 || points.size == 1) return List(max(1, targetCount)) { points.first() }
        if (points.size == targetCount) return points

        val cumDist = FloatArray(points.size)
        var total = 0f
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            total += hypot(dx.toDouble(), dy.toDouble()).toFloat()
            cumDist[i] = total
        }
        if (total <= 1e-5f) {
            return List(targetCount) { points.first() }
        }

        val out = ArrayList<StrokePoint>(targetCount)
        var seg = 0
        for (i in 0 until targetCount) {
            val targetD = total * i.toFloat() / (targetCount - 1).toFloat()
            while (seg < points.lastIndex - 1 && cumDist[seg + 1] < targetD) {
                seg++
            }
            val segStart = cumDist[seg]
            val segEnd = cumDist[seg + 1]
            val span = (segEnd - segStart).coerceAtLeast(1e-6f)
            val localT = ((targetD - segStart) / span).coerceIn(0f, 1f)
            val p0 = points[seg]
            val p1 = points[seg + 1]
            out += StrokePoint(
                x = lerp(p0.x, p1.x, localT),
                y = lerp(p0.y, p1.y, localT)
            )
        }
        return out
    }

    private fun centroid(points: List<StrokePoint>): StrokePoint {
        if (points.isEmpty()) return StrokePoint(0.5f, 0.5f)
        var sx = 0f
        var sy = 0f
        points.forEach {
            sx += it.x
            sy += it.y
        }
        return StrokePoint(sx / points.size, sy / points.size)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun lerpAngleDeg(a: Float, b: Float, t: Float): Float {
        val diff = ((b - a + 540f) % 360f) - 180f
        return a + diff * t
    }

    private fun lerpColorArgb(a: Long, b: Long, t: Float): Long {
        if (a == b) return a
        val aa = ((a ushr 24) and 0xFF).toFloat()
        val ar = ((a ushr 16) and 0xFF).toFloat()
        val ag = ((a ushr 8) and 0xFF).toFloat()
        val ab = (a and 0xFF).toFloat()

        val ba = ((b ushr 24) and 0xFF).toFloat()
        val br = ((b ushr 16) and 0xFF).toFloat()
        val bg = ((b ushr 8) and 0xFF).toFloat()
        val bb = (b and 0xFF).toFloat()

        val ca = lerp(aa, ba, t).roundToInt().coerceIn(0, 255).toLong()
        val cr = lerp(ar, br, t).roundToInt().coerceIn(0, 255).toLong()
        val cg = lerp(ag, bg, t).roundToInt().coerceIn(0, 255).toLong()
        val cb = lerp(ab, bb, t).roundToInt().coerceIn(0, 255).toLong()
        return (ca shl 24) or (cr shl 16) or (cg shl 8) or cb
    }
}
