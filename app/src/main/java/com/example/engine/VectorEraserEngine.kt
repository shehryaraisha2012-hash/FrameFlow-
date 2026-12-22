package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.DrawTool
import com.example.data.StrokePoint
import com.example.data.VectorStroke
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Geometric vector eraser that cleanly removes or splits strokes touched by an eraser path.
 *
 * Unlike raw `BlendMode.Clear` strokes (which can punch transparent/black holes into the
 * canvas background or miss other layers), this deletes/splits actual vector geometry
 * so every undo step, layer, and export stays crisp and lossless.
 */
object VectorEraserEngine {

    /**
     * Erases geometry intersecting [eraserPath] with diameter [eraserWidthNorm] (in normalized
     * canvas width units).
     *
     * When [smartAllUnlockedLayers] is true, erases across all visible unlocked layers while
     * protecting a layer named "Background" unless that layer is explicitly [activeLayerIndex].
     */
    fun eraseFromFrame(
        frame: AnimationFrame,
        eraserPath: List<StrokePoint>,
        eraserWidthNorm: Float,
        canvasAspect: Float,
        activeLayerIndex: Int,
        smartAllUnlockedLayers: Boolean = true
    ): Pair<AnimationFrame, Boolean> {
        if (eraserPath.isEmpty()) return frame to false
        val safeAspect = canvasAspect.coerceIn(0.4f, 3f)
        val radius = (eraserWidthNorm * 0.5f).coerceIn(0.004f, 0.08f)
        val segs = buildEraserSegments(eraserPath, safeAspect)
        var changedAny = false

        val nextLayers = frame.layers.mapIndexed { li, layer ->
            val targetLayer = if (smartAllUnlockedLayers) {
                val isBg = layer.name.equals("Background", ignoreCase = true)
                layer.visible && !layer.locked && (!isBg || li == activeLayerIndex)
            } else {
                li == activeLayerIndex && layer.visible && !layer.locked
            }
            if (!targetLayer || layer.strokes.isEmpty()) return@mapIndexed layer

            val nextStrokes = ArrayList<VectorStroke>(layer.strokes.size)
            var layerChanged = false

            for (stroke in layer.strokes) {
                if (stroke.tool == DrawTool.ERASER) {
                    nextStrokes += stroke
                    continue
                }
                val result = eraseStroke(stroke, segs, radius, safeAspect)
                if (result.size != 1 || result.first() !== stroke) {
                    layerChanged = true
                }
                nextStrokes.addAll(result)
            }

            if (layerChanged) {
                changedAny = true
                layer.copy(strokes = nextStrokes)
            } else {
                layer
            }
        }

        return if (changedAny) frame.copy(layers = nextLayers) to true else frame to false
    }

    private data class Seg(val ax: Float, val ay: Float, val bx: Float, val by: Float)

    private fun buildEraserSegments(path: List<StrokePoint>, aspect: Float): List<Seg> {
        if (path.size == 1) {
            val p = path.first()
            return listOf(Seg(p.x * aspect, p.y, p.x * aspect, p.y))
        }
        return (0 until path.lastIndex).map { i ->
            val a = path[i]
            val b = path[i + 1]
            Seg(a.x * aspect, a.y, b.x * aspect, b.y)
        }
    }

    private fun eraseStroke(
        stroke: VectorStroke,
        eraserSegs: List<Seg>,
        radius: Float,
        aspect: Float
    ): List<VectorStroke> {
        val pts = stroke.points
        if (pts.isEmpty()) return emptyList()

        // Effective hit radius accounts for stroke half-thickness
        val hitRadius = radius + (stroke.widthNorm * 0.45f)

        // Single-point dot stroke
        if (pts.size == 1) {
            val p = pts.first()
            return if (isPointErased(p.x * aspect, p.y, eraserSegs, hitRadius)) emptyList() else listOf(stroke)
        }

        // Filled shapes, rects, circles: delete cleanly when touched
        if (stroke.filled || stroke.tool == DrawTool.CIRCLE || stroke.tool == DrawTool.RECT) {
            return if (doesEraserTouchShape(stroke, eraserSegs, hitRadius, aspect)) emptyList() else listOf(stroke)
        }

        // Straight line: subdivide so user can erase the middle of a limb/ground line cleanly
        val samplePoints = if (stroke.tool == DrawTool.LINE) {
            subdividePolyline(listOf(pts.first(), pts.last()), step = 0.008f, aspect = aspect)
        } else {
            subdividePolyline(pts, step = 0.008f, aspect = aspect)
        }

        val hitFlags = BooleanArray(samplePoints.size) { i ->
            val p = samplePoints[i]
            isPointErased(p.x * aspect, p.y, eraserSegs, hitRadius)
        }

        if (hitFlags.none { it }) return listOf(stroke) // untouched (preserve original reference)
        if (hitFlags.all { it }) return emptyList()      // completely erased

        // Split into surviving continuous runs
        val chunks = mutableListOf<List<StrokePoint>>()
        var current = mutableListOf<StrokePoint>()
        for (i in samplePoints.indices) {
            if (!hitFlags[i]) {
                current += samplePoints[i]
            } else if (current.isNotEmpty()) {
                chunks += current
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) chunks += current

        return chunks.mapIndexedNotNull { idx, chunk ->
            if (chunk.size < 2 && stroke.tool != DrawTool.BRUSH && stroke.tool != DrawTool.PENCIL) {
                null
            } else {
                stroke.copy(
                    id = if (idx == 0) stroke.id else "${stroke.id}_${UUID.randomUUID().toString().take(4)}",
                    points = simplifyShortRun(chunk),
                    tool = if (stroke.tool == DrawTool.LINE && chunk.size > 2) DrawTool.BRUSH else stroke.tool
                )
            }
        }
    }

    private fun subdividePolyline(
        pts: List<StrokePoint>,
        step: Float,
        aspect: Float
    ): List<StrokePoint> {
        val out = ArrayList<StrokePoint>(pts.size * 2)
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val dist = hypot((b.x - a.x) * aspect, b.y - a.y)
            val steps = max(1, (dist / step).toInt())
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                out += StrokePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
        }
        out += pts.last()
        return out
    }

    private fun simplifyShortRun(pts: List<StrokePoint>): List<StrokePoint> {
        if (pts.size <= 2) return pts
        val out = ArrayList<StrokePoint>(pts.size)
        out += pts.first()
        var last = pts.first()
        for (i in 1 until pts.lastIndex) {
            val p = pts[i]
            if (abs(p.x - last.x) > 0.0025f || abs(p.y - last.y) > 0.0025f) {
                out += p
                last = p
            }
        }
        out += pts.last()
        return out
    }

    private fun doesEraserTouchShape(
        stroke: VectorStroke,
        eraserSegs: List<Seg>,
        hitRadius: Float,
        aspect: Float
    ): Boolean {
        val pts = stroke.points
        when (stroke.tool) {
            DrawTool.RECT -> {
                val minX = min(pts.first().x, pts.last().x) * aspect - hitRadius
                val maxX = max(pts.first().x, pts.last().x) * aspect + hitRadius
                val minY = min(pts.first().y, pts.last().y) - hitRadius
                val maxY = max(pts.first().y, pts.last().y) + hitRadius
                return eraserSegs.any { s ->
                    (s.ax in minX..maxX && s.ay in minY..maxY) ||
                        (s.bx in minX..maxX && s.by in minY..maxY) ||
                        ((s.ax + s.bx) * 0.5f in minX..maxX && (s.ay + s.by) * 0.5f in minY..maxY)
                }
            }
            DrawTool.CIRCLE -> {
                val p0 = pts.first()
                val p1 = pts.last()
                val cx = (p0.x + p1.x) * 0.5f * aspect
                val cy = (p0.y + p1.y) * 0.5f
                val r = hypot((p1.x - p0.x) * aspect, p1.y - p0.y) * 0.5f
                return if (stroke.filled) {
                    isPointErased(cx, cy, eraserSegs, r + hitRadius)
                } else {
                    eraserSegs.any { s ->
                        val d1 = hypot(s.ax - cx, s.ay - cy)
                        val d2 = hypot(s.bx - cx, s.by - cy)
                        abs(d1 - r) <= hitRadius || abs(d2 - r) <= hitRadius ||
                            (min(d1, d2) <= r && max(d1, d2) >= r)
                    }
                }
            }
            else -> {
                val minX = pts.minOf { it.x } * aspect - hitRadius
                val maxX = pts.maxOf { it.x } * aspect + hitRadius
                val minY = pts.minOf { it.y } - hitRadius
                val maxY = pts.maxOf { it.y } + hitRadius
                return eraserSegs.any { s ->
                    val midX = (s.ax + s.bx) * 0.5f
                    val midY = (s.ay + s.by) * 0.5f
                    val inBox = (s.ax in minX..maxX && s.ay in minY..maxY) ||
                        (s.bx in minX..maxX && s.by in minY..maxY) ||
                        (midX in minX..maxX && midY in minY..maxY)
                    if (!inBox) return@any false
                    // Also check distance to vertices/polygon interior
                    pts.any { p -> isPointErased(p.x * aspect, p.y, listOf(s), hitRadius) } ||
                        pointInPolygon(s.ax, s.ay, pts, aspect) ||
                        pointInPolygon(s.bx, s.by, pts, aspect)
                }
            }
        }
    }

    private fun pointInPolygon(x: Float, y: Float, pts: List<StrokePoint>, aspect: Float): Boolean {
        if (pts.size < 3) return false
        var inside = false
        var j = pts.lastIndex
        for (i in pts.indices) {
            val xi = pts[i].x * aspect
            val yi = pts[i].y
            val xj = pts[j].x * aspect
            val yj = pts[j].y
            val intersects = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    private fun isPointErased(px: Float, py: Float, segs: List<Seg>, radius: Float): Boolean {
        val rSq = radius * radius
        for (s in segs) {
            val vx = s.bx - s.ax
            val vy = s.by - s.ay
            val lenSq = vx * vx + vy * vy
            val dSq = if (lenSq < 1e-8f) {
                val dx = px - s.ax
                val dy = py - s.ay
                dx * dx + dy * dy
            } else {
                val t = (((px - s.ax) * vx + (py - s.ay) * vy) / lenSq).coerceIn(0f, 1f)
                val cx = s.ax + t * vx
                val cy = s.ay + t * vy
                val dx = px - cx
                val dy = py - cy
                dx * dx + dy * dy
            }
            if (dSq <= rSq) return true
        }
        return false
    }
}
