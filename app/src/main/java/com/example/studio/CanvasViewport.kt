package com.example.studio

import kotlin.math.abs

/**
 * Pure math helpers for two-finger pinch-to-zoom and focal-point pan clamping
 * on the FrameFlow Studio canvas.
 */
object CanvasViewport {
    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 5.0f

    fun applyZoomDelta(currentZoom: Float, zoomFactor: Float): Float {
        if (zoomFactor <= 0f || zoomFactor.isNaN() || zoomFactor.isInfinite()) {
            return currentZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        }
        return (currentZoom * zoomFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /**
     * Computes updated pan translation so that zooming around [centroidX], [centroidY]
     * keeps the artwork directly beneath the user's fingers stationary.
     */
    fun updateFocalPan(
        currentPanX: Float,
        currentPanY: Float,
        previousZoom: Float,
        nextZoom: Float,
        centroidX: Float,
        centroidY: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        stageWidthPx: Float,
        stageHeightPx: Float
    ): Pair<Float, Float> {
        if (nextZoom <= 1.01f || stageWidthPx <= 0f || stageHeightPx <= 0f || previousZoom <= 0f) {
            return 0f to 0f
        }
        val effectiveFactor = nextZoom / previousZoom
        val relX = centroidX - stageWidthPx * 0.5f
        val relY = centroidY - stageHeightPx * 0.5f
        val rawX = (currentPanX - relX) * effectiveFactor + relX + panDeltaX
        val rawY = (currentPanY - relY) * effectiveFactor + relY + panDeltaY
        return clampPan(rawX, rawY, nextZoom, stageWidthPx, stageHeightPx)
    }

    fun clampPan(
        panX: Float,
        panY: Float,
        zoom: Float,
        stageWidthPx: Float,
        stageHeightPx: Float
    ): Pair<Float, Float> {
        if (zoom <= 1.01f || stageWidthPx <= 0f || stageHeightPx <= 0f) {
            return 0f to 0f
        }
        val maxPanX = (stageWidthPx * (zoom - 1f) * 0.5f) + stageWidthPx * 0.14f
        val maxPanY = (stageHeightPx * (zoom - 1f) * 0.5f) + stageHeightPx * 0.14f
        val clampedX = if (abs(panX) < 0.5f) 0f else panX.coerceIn(-maxPanX, maxPanX)
        val clampedY = if (abs(panY) < 0.5f) 0f else panY.coerceIn(-maxPanY, maxPanY)
        return clampedX to clampedY
    }
}
