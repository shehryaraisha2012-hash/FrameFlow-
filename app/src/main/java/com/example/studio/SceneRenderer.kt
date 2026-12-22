package com.example.studio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.AnimationFrame
import com.example.data.AnimationScene
import com.example.data.AssetInstance
import com.example.data.BuiltInAssetCatalog
import com.example.data.DrawTool
import com.example.data.VectorStroke
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object SceneRenderer {

    fun decodeBase64Bitmap(b64: String?): Bitmap? {
        if (b64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 420
    ): Result<Pair<String, String>> {
        return try {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val fileType = if ("png" in mime) "PNG" else "JPEG"
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return Result.failure(IllegalArgumentException("Unable to open selected image."))

            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) {
                return Result.failure(IllegalArgumentException("Unsupported or corrupted image file."))
            }

            var sampleSize = 1
            while (origW / sampleSize > maxDimension * 2 || origH / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return Result.failure(IllegalArgumentException("Could not decode image."))

            val ratio = min(1f, maxDimension.toFloat() / max(decoded.width, decoded.height).toFloat())
            val targetW = max(1, (decoded.width * ratio).toInt())
            val targetH = max(1, (decoded.height * ratio).toInt())
            val scaled = if (targetW != decoded.width || targetH != decoded.height) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it != decoded) decoded.recycle()
                }
            } else decoded

            val out = ByteArrayOutputStream()
            var quality = 78
            if (fileType == "PNG") {
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (out.size() > 300_000) {
                    out.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
                }
            } else {
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                while (out.size() > 300_000 && quality > 40) {
                    quality -= 12
                    out.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
            }
            val bytes = out.toByteArray()
            scaled.recycle()
            if (bytes.size > 330_000) {
                return Result.failure(IllegalArgumentException("Image is too large even after compression."))
            }
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(b64 to (if (fileType == "PNG" && out.size() <= 300_000) "PNG" else "JPEG"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renderFrameToBitmap(
        scene: AnimationScene,
        frameIndex: Int,
        maxSide: Int = 512,
        userAssetBitmaps: Map<String, Bitmap?> = emptyMap()
    ): Bitmap {
        val ratio = maxSide.toFloat() / max(scene.canvasWidth, scene.canvasHeight).toFloat()
        val w = max(64, (scene.canvasWidth * ratio).toInt())
        val h = max(64, (scene.canvasHeight * ratio).toInt())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(scene.backgroundColorArgb.toInt())

        val frame = scene.frames.getOrNull(frameIndex) ?: return bitmap
        drawFrameOntoAndroidCanvas(canvas, w.toFloat(), h.toFloat(), frame, userAssetBitmaps)
        return bitmap
    }

    fun renderStoryboardBitmap(
        scene: AnimationScene,
        userAssetBitmaps: Map<String, Bitmap?> = emptyMap()
    ): Bitmap {
        val count = scene.frames.size.coerceAtLeast(1)
        val cols = min(4, count)
        val rows = (count + cols - 1) / cols
        val cellW = 320
        val cellH = (cellW * (scene.canvasHeight.toFloat() / scene.canvasWidth.toFloat())).toInt().coerceIn(180, 420)
        val pad = 18
        val header = 56
        val totalW = cols * cellW + (cols + 1) * pad
        val totalH = rows * cellH + (rows + 1) * pad + header

        val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#0B0E14"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            isFakeBoldText = true
        }
        canvas.drawText("FrameFlow Storyboard  •  ${scene.frames.size} frames @ ${scene.fps} FPS", pad.toFloat(), 36f, titlePaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2E374D")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7C5CFC")
            textSize = 18f
            isFakeBoldText = true
        }

        for (i in scene.frames.indices) {
            val r = i / cols
            val c = i % cols
            val left = pad + c * (cellW + pad)
            val top = header + pad + r * (cellH + pad)
            val frameBmp = renderFrameToBitmap(scene, i, maxSide = max(cellW, cellH), userAssetBitmaps = userAssetBitmaps)
            val dest = android.graphics.Rect(left, top, left + cellW, top + cellH)
            canvas.drawBitmap(frameBmp, null, dest, null)
            frameBmp.recycle()
            canvas.drawRect(left.toFloat(), top.toFloat(), (left + cellW).toFloat(), (top + cellH).toFloat(), borderPaint)
            canvas.drawText("#${i + 1}", left + 8f, top + 24f, labelPaint)
        }
        return out
    }

    fun exportAndShareBitmap(context: Context, bitmap: Bitmap, fileName: String, title: String): Result<Uri> {
        return try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "$fileName.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share $title"))
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun drawFrameOntoAndroidCanvas(
        canvas: Canvas,
        w: Float,
        h: Float,
        frame: AnimationFrame,
        userAssetBitmaps: Map<String, Bitmap?>
    ) {
        for (layer in frame.layers) {
            if (!layer.visible || layer.opacity <= 0.01f) continue
            val layerPaint = Paint().apply { alpha = (layer.opacity * 255).toInt().coerceIn(0, 255) }
            val saveCount = canvas.saveLayer(0f, 0f, w, h, layerPaint)
            // Assets (respect stacking zOrder)
            for (asset in layer.assets.sortedBy { it.zOrder }) {
                if (!asset.visible) continue
                drawAssetInstance(canvas, w, h, asset, userAssetBitmaps)
            }
            // Strokes (respect zOrder)
            for (stroke in layer.strokes.sortedBy { it.zOrder }) {
                drawStroke(canvas, w, h, stroke)
            }
            canvas.restoreToCount(saveCount)
        }
    }

    private fun drawAssetInstance(
        canvas: Canvas,
        w: Float,
        h: Float,
        asset: AssetInstance,
        userAssetBitmaps: Map<String, Bitmap?>
    ) {
        val cx = asset.x * w
        val cy = asset.y * h
        val baseSize = min(w, h) * asset.scale
        val sizeW = baseSize * asset.scaleX.coerceIn(0.2f, 3f)
        val sizeH = baseSize * asset.scaleY.coerceIn(0.2f, 3f)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(asset.rotationDeg)
        if (asset.flipX) canvas.scale(-1f, 1f)

        val bmp = userAssetBitmaps[asset.assetId] ?: decodeBase64Bitmap(asset.imageBase64)
        if (bmp != null) {
            val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(0.01f)
            val dw = if (aspect >= 1f) sizeW else sizeW * aspect
            val dh = if (aspect >= 1f) sizeH / aspect else sizeH
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = (asset.opacity * 255).toInt().coerceIn(0, 255) }
            val dest = android.graphics.RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f)
            canvas.drawBitmap(bmp, null, dest, paint)
        } else {
            val builtIn = BuiltInAssetCatalog.findById(asset.assetId)
            if (builtIn != null) {
                canvas.translate(-sizeW / 2f, -sizeH / 2f)
                builtIn.vectorStrokes.forEach { s ->
                    drawStroke(canvas, sizeW, sizeH, s.copy(opacity = s.opacity * asset.opacity))
                }
            }
        }
        canvas.restore()
    }

    private fun drawStroke(canvas: Canvas, w: Float, h: Float, stroke: VectorStroke) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.colorArgb.toInt()
            alpha = (stroke.opacity * Color.alpha(stroke.colorArgb.toInt())).toInt().coerceIn(0, 255)
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, stroke.widthNorm * w)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (stroke.tool == DrawTool.ERASER) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else if (stroke.tool == DrawTool.PENCIL) {
                alpha = (alpha * 0.72f).toInt()
            }
            if (stroke.filled && stroke.tool != DrawTool.ERASER && stroke.tool != DrawTool.LINE) {
                style = Paint.Style.FILL
            }
        }

        val pts = stroke.points
        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pts[0].x * w, pts[0].y * h, paint.strokeWidth / 2f, paint)
            return
        }

        when (stroke.tool) {
            DrawTool.LINE -> {
                canvas.drawLine(pts.first().x * w, pts.first().y * h, pts.last().x * w, pts.last().y * h, paint)
            }
            DrawTool.CIRCLE -> {
                val p0 = pts.first()
                val p1 = pts.last()
                val cx = (p0.x + p1.x) * 0.5f * w
                val cy = (p0.y + p1.y) * 0.5f * h
                val dx = (p1.x - p0.x) * w
                val dy = (p1.y - p0.y) * h
                val r = sqrt(dx * dx + dy * dy) * 0.5f
                canvas.drawCircle(cx, cy, r, paint)
            }
            DrawTool.RECT -> {
                val left = min(pts.first().x, pts.last().x) * w
                val top = min(pts.first().y, pts.last().y) * h
                val right = max(pts.first().x, pts.last().x) * w
                val bottom = max(pts.first().y, pts.last().y) * h
                canvas.drawRect(left, top, right, bottom, paint)
            }
            else -> {
                val path = Path()
                path.moveTo(pts[0].x * w, pts[0].y * h)
                if (stroke.filled && stroke.tool != DrawTool.ERASER) {
                    for (i in 1 until pts.size) {
                        path.lineTo(pts[i].x * w, pts[i].y * h)
                    }
                    path.close()
                } else {
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val curr = pts[i]
                        val midX = (prev.x + curr.x) * 0.5f * w
                        val midY = (prev.y + curr.y) * 0.5f * h
                        path.quadTo(prev.x * w, prev.y * h, midX, midY)
                    }
                    path.lineTo(pts.last().x * w, pts.last().y * h)
                }
                canvas.drawPath(path, paint)
            }
        }
    }
}
