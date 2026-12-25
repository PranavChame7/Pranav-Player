package com.pranavplayer.app.feature.player

import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.LaunchOrientationMode
import kotlin.math.max

enum class PlayerLaunchOrientation { LANDSCAPE, PORTRAIT }
data class VideoBoxSize(val widthPx: Float, val heightPx: Float)
data class PanOffset2D(val x: Float = 0f, val y: Float = 0f)
data class ZoomPanResult(val zoom: Float, val pan: PanOffset2D)

object VideoZoomEngine {
    const val MIN_ZOOM_SCALE = 0.25f
    const val MAX_ZOOM_SCALE = 4.0f

    fun computeVideoBaseSize(
        viewportW: Float, viewportH: Float, videoW: Int, videoH: Int,
        pixelWidthHeightRatio: Float, mode: AspectRatioMode,
    ): VideoBoxSize {
        if (viewportW <= 0f || viewportH <= 0f) return VideoBoxSize(0f, 0f)
        val safeW = videoW.coerceAtLeast(1).toFloat()
        val safeH = videoH.coerceAtLeast(1).toFloat()
        val sar = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) pixelWidthHeightRatio else 1f
        val videoAspect = (safeW * sar) / safeH
        val viewAspect = viewportW / viewportH

        return when (mode) {
            AspectRatioMode.FIT -> fitAspectInside(viewportW, viewportH, videoAspect)
            AspectRatioMode.FILL_CROP -> if (videoAspect > viewAspect) {
                VideoBoxSize(viewportH * videoAspect, viewportH)
            } else {
                VideoBoxSize(viewportW, viewportW / videoAspect)
            }
            AspectRatioMode.RATIO_16_9 -> fitAspectInside(viewportW, viewportH, 16f / 9f)
            AspectRatioMode.RATIO_4_3 -> fitAspectInside(viewportW, viewportH, 4f / 3f)
            AspectRatioMode.STRETCH -> VideoBoxSize(viewportW, viewportH)
            AspectRatioMode.ORIGINAL -> VideoBoxSize((safeW * sar).coerceAtLeast(1f), safeH)
        }
    }

    private fun fitAspectInside(viewW: Float, viewH: Float, targetAspect: Float): VideoBoxSize {
        val safeAspect = if (targetAspect.isFinite() && targetAspect > 0f) targetAspect else (16f / 9f)
        val viewAspect = viewW / viewH
        return if (safeAspect > viewAspect) VideoBoxSize(viewW, viewW / safeAspect) else VideoBoxSize(viewH * safeAspect, viewH)
    }

    fun computeFillDetentScale(viewportW: Float, viewportH: Float, baseW: Float, baseH: Float): Float {
        if (viewportW <= 0f || viewportH <= 0f || baseW <= 0f || baseH <= 0f) return 1f
        return max(viewportW / baseW, viewportH / baseH).coerceIn(1f, MAX_ZOOM_SCALE)
    }

    fun clampPanOffset(
        panX: Float, panY: Float, baseW: Float, baseH: Float,
        zoomScale: Float, viewportW: Float, viewportH: Float,
    ): PanOffset2D {
        if (zoomScale <= 1.0f || baseW <= 0f || baseH <= 0f || viewportW <= 0f || viewportH <= 0f) {
            return PanOffset2D(0f, 0f)
        }
        val maxPanX = ((baseW * zoomScale - viewportW) / 2f).coerceAtLeast(0f)
        val maxPanY = ((baseH * zoomScale - viewportH) / 2f).coerceAtLeast(0f)
        return PanOffset2D(
            x = if (panX.isFinite()) panX.coerceIn(-maxPanX, maxPanX) else 0f,
            y = if (panY.isFinite()) panY.coerceIn(-maxPanY, maxPanY) else 0f,
        )
    }

    fun applyPinchZoomAroundCentroid(
        oldZoom: Float, oldPan: PanOffset2D, zoomChange: Float,
        panChangeX: Float, panChangeY: Float, centroidX: Float, centroidY: Float,
        baseW: Float, baseH: Float, viewportW: Float, viewportH: Float,
    ): ZoomPanResult {
        val safeChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val newZoom = (oldZoom * safeChange).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        val ratio = if (oldZoom > 0f) newZoom / oldZoom else 1f
        val cxFromCenter = centroidX - viewportW / 2f
        val cyFromCenter = centroidY - viewportH / 2f
        val rawPanX = oldPan.x * ratio + cxFromCenter * (1f - ratio) + panChangeX
        val rawPanY = oldPan.y * ratio + cyFromCenter * (1f - ratio) + panChangeY
        return ZoomPanResult(newZoom, clampPanOffset(rawPanX, rawPanY, baseW, baseH, newZoom, viewportW, viewportH))
    }

    fun resolveInitialOrientation(
        mode: LaunchOrientationMode, movieThresholdMinutes: Int,
        videoWidth: Int, videoHeight: Int, durationMs: Long,
        isSeriesEpisode: Boolean, hasMovieYearTag: Boolean, openedFromCinemaTab: Boolean,
    ): PlayerLaunchOrientation {
        if (videoWidth > 0 && videoHeight > 0 && videoHeight > videoWidth) return PlayerLaunchOrientation.PORTRAIT
        return when (mode) {
            LaunchOrientationMode.ALWAYS_PORTRAIT -> PlayerLaunchOrientation.PORTRAIT
            LaunchOrientationMode.ALWAYS_LANDSCAPE -> PlayerLaunchOrientation.LANDSCAPE
            LaunchOrientationMode.SMART_AUTO -> {
                val thresholdMs = movieThresholdMinutes.coerceIn(10, 60) * 60_000L
                val isMovie = durationMs >= thresholdMs || (openedFromCinemaTab && (hasMovieYearTag || durationMs == 0L))
                if (isSeriesEpisode || isMovie) PlayerLaunchOrientation.LANDSCAPE else PlayerLaunchOrientation.PORTRAIT
            }
        }
    }
}
