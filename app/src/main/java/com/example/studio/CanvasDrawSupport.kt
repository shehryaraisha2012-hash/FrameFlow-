package com.example.studio

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.AnimationFrame
import com.example.data.AnimationLayer
import com.example.data.AppliedEffect
import com.example.data.AssetInstance
import com.example.data.BuiltInAssetCatalog
import com.example.data.DrawTool
import com.example.data.VectorStroke
import com.example.engine.AnimationEngine
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

fun DrawScope.drawVectorStroke(
    stroke: VectorStroke,
    canvasWidth: Float = size.width,
    canvasHeight: Float = size.height,
    tintOverride: Color? = null,
    alphaMultiplier: Float = 1f
) {
    val pts = stroke.points.filter { it.x.isFinite() && it.y.isFinite() }
    if (pts.isEmpty()) return

    val argbColor = tintOverride ?: Color(stroke.colorArgb.toInt())
    val strokeAlpha = (stroke.opacity * alphaMultiplier * if (stroke.tool == DrawTool.PENCIL) 0.74f else 1f)
        .coerceIn(0f, 1f)
    if (strokeAlpha <= 0.01f) return
    val finalColor = argbColor.copy(alpha = argbColor.alpha * strokeAlpha)
    val strokePx = max(1.5f, stroke.widthNorm * canvasWidth)
    val blendMode = if (stroke.tool == DrawTool.ERASER && tintOverride == null) BlendMode.Clear else BlendMode.SrcOver

    if (pts.size == 1) {
        drawCircle(
            color = finalColor,
            radius = strokePx / 2f,
            center = Offset(pts[0].x * canvasWidth, pts[0].y * canvasHeight),
            blendMode = blendMode
        )
        return
    }

    val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val useFill = stroke.filled && stroke.tool != DrawTool.ERASER && stroke.tool != DrawTool.LINE

    when (stroke.tool) {
        DrawTool.LINE -> {
            drawLine(
                color = finalColor,
                start = Offset(pts.first().x * canvasWidth, pts.first().y * canvasHeight),
                end = Offset(pts.last().x * canvasWidth, pts.last().y * canvasHeight),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
                blendMode = blendMode
            )
        }
        DrawTool.CIRCLE -> {
            val p0 = pts.first()
            val p1 = pts.last()
            val cx = (p0.x + p1.x) * 0.5f * canvasWidth
            val cy = (p0.y + p1.y) * 0.5f * canvasHeight
            val dx = (p1.x - p0.x) * canvasWidth
            val dy = (p1.y - p0.y) * canvasHeight
            val r = max(0.5f, sqrt(dx * dx + dy * dy) * 0.5f)
            drawCircle(
                color = finalColor,
                radius = r,
                center = Offset(cx, cy),
                style = if (useFill) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = strokePx, cap = StrokeCap.Round),
                blendMode = blendMode
            )
        }
        DrawTool.RECT -> {
            val left = min(pts.first().x, pts.last().x) * canvasWidth
            val top = min(pts.first().y, pts.last().y) * canvasHeight
            val right = max(pts.first().x, pts.last().x) * canvasWidth
            val bottom = max(pts.first().y, pts.last().y) * canvasHeight
            drawRect(
                color = finalColor,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(max(1f, right - left), max(1f, bottom - top)),
                style = if (useFill) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = strokePx, join = StrokeJoin.Round),
                blendMode = blendMode
            )
        }
        else -> {
            val path = Path().apply {
                moveTo(pts[0].x * canvasWidth, pts[0].y * canvasHeight)
                if (useFill) {
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x * canvasWidth, pts[i].y * canvasHeight)
                    }
                    close()
                } else {
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val curr = pts[i]
                        quadraticTo(
                            prev.x * canvasWidth,
                            prev.y * canvasHeight,
                            (prev.x + curr.x) * 0.5f * canvasWidth,
                            (prev.y + curr.y) * 0.5f * canvasHeight
                        )
                    }
                    lineTo(pts.last().x * canvasWidth, pts.last().y * canvasHeight)
                }
            }
            drawPath(
                path = path,
                color = finalColor,
                style = if (useFill) androidx.compose.ui.graphics.drawscope.Fill else strokeStyle,
                blendMode = blendMode
            )
        }
    }
}

fun DrawScope.drawAssetInstanceOnCompose(
    instance: AssetInstance,
    bitmapCache: Map<String, Bitmap?>,
    tintOverride: Color? = null,
    alphaMultiplier: Float = 1f,
    isSelected: Boolean = false
) {
    if (!instance.visible) return
    val cx = instance.x * size.width
    val cy = instance.y * size.height
    val baseSize = min(size.width, size.height) * instance.scale
    val sx = instance.scaleX.coerceIn(0.2f, 3f)
    val sy = instance.scaleY.coerceIn(0.2f, 3f)
    val boxW = baseSize * sx
    val boxH = baseSize * sy
    val effectiveAlpha = (instance.opacity * alphaMultiplier).coerceIn(0f, 1f)
    if (effectiveAlpha <= 0.01f) return

    withTransform({
        translate(left = cx, top = cy)
        rotate(degrees = instance.rotationDeg, pivot = Offset.Zero)
        if (instance.flipX) scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
    }) {
        val bmp = bitmapCache[instance.assetId]
        if (bmp != null) {
            val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(0.01f)
            val dw = if (aspect >= 1f) boxW else boxW * aspect
            val dh = if (aspect >= 1f) boxH / aspect else boxH
            drawImage(
                image = bmp.asImageBitmap(),
                dstOffset = IntOffset((-dw / 2f).roundToInt(), (-dh / 2f).roundToInt()),
                dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                alpha = effectiveAlpha
            )
        } else {
            val builtIn = BuiltInAssetCatalog.findById(instance.assetId)
            if (builtIn != null) {
                withTransform({
                    translate(left = -boxW / 2f, top = -boxH / 2f)
                }) {
                    builtIn.vectorStrokes.forEach { s ->
                        drawVectorStroke(
                            stroke = s,
                            canvasWidth = boxW,
                            canvasHeight = boxH,
                            tintOverride = tintOverride,
                            alphaMultiplier = effectiveAlpha
                        )
                    }
                }
            }
        }

        if (isSelected) {
            drawRect(
                color = Color(0xFF7C5CFC),
                topLeft = Offset(-boxW / 2f, -boxH / 2f),
                size = androidx.compose.ui.geometry.Size(boxW, boxH),
                style = Stroke(width = 3f)
            )
            // Corner handles
            val hs = 7f
            listOf(
                Offset(-boxW / 2f, -boxH / 2f),
                Offset(boxW / 2f, -boxH / 2f),
                Offset(-boxW / 2f, boxH / 2f),
                Offset(boxW / 2f, boxH / 2f)
            ).forEach { corner ->
                drawCircle(Color(0xFF22D3EE), radius = hs, center = corner)
            }
        }
    }
}

fun DrawScope.drawAnimationFrame(
    frame: AnimationFrame,
    bitmapCache: Map<String, Bitmap?>,
    tintOverride: Color? = null,
    alphaMultiplier: Float = 1f,
    selectedAssetInstanceId: String? = null,
    effects: List<AppliedEffect> = emptyList(),
    frameIndex: Int = 0
) {
    val sceneFx = if (effects.isNotEmpty()) {
        AnimationEngine.evaluateEffectsForFrame(effects, frameIndex, targetId = "scene")
    } else AnimationEngine.EffectEval()

    withTransform({
        translate(left = sceneFx.dx * size.width, top = sceneFx.dy * size.height)
        if (sceneFx.rotationOffsetDeg != 0f) rotate(sceneFx.rotationOffsetDeg, pivot = Offset(size.width / 2f, size.height / 2f))
        if (sceneFx.scaleMultiplier != 1f) scale(sceneFx.scaleMultiplier, sceneFx.scaleMultiplier, pivot = Offset(size.width / 2f, size.height / 2f))
    }) {
        frame.layers.forEachIndexed { li, layer ->
            if (!layer.visible || layer.opacity <= 0.01f) return@forEachIndexed
            val layerFx = if (effects.isNotEmpty()) {
                AnimationEngine.evaluateEffectsForFrame(effects, frameIndex, targetId = layer.id, layerIndex = li)
            } else AnimationEngine.EffectEval()
            drawAnimationLayer(
                layer = layer,
                bitmapCache = bitmapCache,
                tintOverride = tintOverride,
                alphaMultiplier = alphaMultiplier * layer.opacity * sceneFx.opacityMultiplier * layerFx.opacityMultiplier,
                selectedAssetInstanceId = selectedAssetInstanceId
            )
        }
    }
}

fun DrawScope.drawAnimationLayer(
    layer: AnimationLayer,
    bitmapCache: Map<String, Bitmap?>,
    tintOverride: Color? = null,
    alphaMultiplier: Float = 1f,
    selectedAssetInstanceId: String? = null
) {
    layer.assets
        .sortedBy { it.zOrder }
        .forEach { inst ->
            drawAssetInstanceOnCompose(
                instance = inst,
                bitmapCache = bitmapCache,
                tintOverride = tintOverride,
                alphaMultiplier = alphaMultiplier,
                isSelected = inst.id == selectedAssetInstanceId
            )
        }
    layer.strokes
        .sortedBy { it.zOrder }
        .forEach { stroke ->
            drawVectorStroke(
                stroke = stroke,
                tintOverride = tintOverride,
                alphaMultiplier = alphaMultiplier
            )
        }
}

/**
 * Hit-tests placed asset instances from top-most (highest zOrder / layer) down.
 */
fun findAssetInstanceAtPoint(
    frame: AnimationFrame,
    normX: Float,
    normY: Float,
    canvasAspect: Float = 4f / 3f
): AssetInstance? {
    for (li in frame.layers.indices.reversed()) {
        val layer = frame.layers[li]
        if (!layer.visible || layer.locked) continue
        val candidates = layer.assets.sortedByDescending { it.zOrder }
        for (inst in candidates) {
            if (!inst.visible || inst.locked) continue
            val halfBase = inst.scale * 0.5f
            val halfW = (if (canvasAspect >= 1f) halfBase / canvasAspect else halfBase) * inst.scaleX
            val halfH = (if (canvasAspect >= 1f) halfBase else halfBase * canvasAspect) * inst.scaleY
            val dx = normX - inst.x
            val dy = normY - inst.y
            val rad = Math.toRadians(-inst.rotationDeg.toDouble())
            val lx = dx * cos(rad).toFloat() - dy * sin(rad).toFloat()
            val ly = dx * sin(rad).toFloat() + dy * cos(rad).toFloat()
            if (abs(lx) <= halfW && abs(ly) <= halfH) return inst
        }
    }
    return null
}
