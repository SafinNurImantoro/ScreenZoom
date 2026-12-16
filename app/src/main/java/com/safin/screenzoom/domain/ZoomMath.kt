package com.safin.screenzoom.domain

import com.safin.screenzoom.data.ScreenPoint
import com.safin.screenzoom.data.SnapPosition
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt

object ZoomMath {

    const val RESET_SCALE: Float = 1.0f
    const val MIN_ZOOM_SCALE: Float = 1.5f
    const val MAX_ZOOM_SCALE: Float = 5.0f
    const val DEFAULT_ENTRY_SCALE: Float = 2.0f
    const val ZOOM_STEP: Float = 0.5f
    const val SCALE_EPSILON: Float = 0.001f

    fun clampScale(scale: Float): Float {
        if (!scale.isFinite()) {
            return DEFAULT_ENTRY_SCALE
        }
        return scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    }

    fun stepZoomIn(currentScale: Float, isZoomed: Boolean): Float {
        if (!isZoomed || !currentScale.isFinite() || currentScale < MIN_ZOOM_SCALE - SCALE_EPSILON) {
            return DEFAULT_ENTRY_SCALE
        }
        val next = (currentScale + ZOOM_STEP).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        return roundToTwoDecimals(next).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    }

    fun stepZoomOut(currentScale: Float): Float {
        if (!currentScale.isFinite()) {
            return MIN_ZOOM_SCALE
        }
        val next = (currentScale - ZOOM_STEP).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        return roundToTwoDecimals(next).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    }

    fun clampCenter(
        centerX: Float,
        centerY: Float,
        scale: Float,
        screenWidth: Int,
        screenHeight: Int,
    ): ScreenPoint {
        if (screenWidth <= 0 || screenHeight <= 0) {
            return ScreenPoint(0f, 0f)
        }
        val safeScale = if (!scale.isFinite() || scale <= RESET_SCALE) RESET_SCALE else scale
        if (safeScale <= RESET_SCALE) {
            return ScreenPoint(screenWidth / 2f, screenHeight / 2f)
        }

        val halfVisibleW = screenWidth / (2f * safeScale)
        val halfVisibleH = screenHeight / (2f * safeScale)
        val minX = halfVisibleW
        val maxX = (screenWidth - halfVisibleW).coerceAtLeast(minX)
        val minY = halfVisibleH
        val maxY = (screenHeight - halfVisibleH).coerceAtLeast(minY)

        val safeX = if (centerX.isFinite()) centerX else screenWidth / 2f
        val safeY = if (centerY.isFinite()) centerY else screenHeight / 2f

        return ScreenPoint(
            x = safeX.coerceIn(minX, maxX),
            y = safeY.coerceIn(minY, maxY),
        )
    }

    fun panCenter(
        currentCenterX: Float,
        currentCenterY: Float,
        deltaTouchX: Float,
        deltaTouchY: Float,
        scale: Float,
        screenWidth: Int,
        screenHeight: Int,
    ): ScreenPoint {
        if (screenWidth <= 0 || screenHeight <= 0) {
            return ScreenPoint(0f, 0f)
        }
        if (!scale.isFinite() || scale <= RESET_SCALE) {
            return ScreenPoint(screenWidth / 2f, screenHeight / 2f)
        }

        val safeDx = if (deltaTouchX.isFinite()) deltaTouchX else 0f
        val safeDy = if (deltaTouchY.isFinite()) deltaTouchY else 0f
        val safeCenterX = if (currentCenterX.isFinite()) currentCenterX else screenWidth / 2f
        val safeCenterY = if (currentCenterY.isFinite()) currentCenterY else screenHeight / 2f

        val targetX = safeCenterX - (safeDx / scale)
        val targetY = safeCenterY - (safeDy / scale)
        return clampCenter(targetX, targetY, scale, screenWidth, screenHeight)
    }

    fun remapCenterOnRotation(
        centerX: Float,
        centerY: Float,
        oldWidth: Int,
        oldHeight: Int,
        newWidth: Int,
        newHeight: Int,
        scale: Float,
    ): ScreenPoint {
        if (newWidth <= 0 || newHeight <= 0) {
            return ScreenPoint(0f, 0f)
        }
        if (oldWidth <= 0 || oldHeight <= 0 || !centerX.isFinite() || !centerY.isFinite()) {
            return clampCenter(newWidth / 2f, newHeight / 2f, scale, newWidth, newHeight)
        }

        val ratioX = (centerX / oldWidth.toFloat()).coerceIn(0f, 1f)
        val ratioY = (centerY / oldHeight.toFloat()).coerceIn(0f, 1f)
        return clampCenter(
            centerX = ratioX * newWidth,
            centerY = ratioY * newHeight,
            scale = scale,
            screenWidth = newWidth,
            screenHeight = newHeight,
        )
    }

    fun computeEdgeSnap(
        bubbleX: Int,
        bubbleY: Int,
        bubbleWidth: Int,
        bubbleHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        marginPx: Int,
        leftInsetPx: Int = 0,
        topInsetPx: Int = 0,
        rightInsetPx: Int = 0,
        bottomInsetPx: Int = 0,
    ): SnapPosition {
        val safeMargin = marginPx.coerceAtLeast(0)
        val safeLeft = leftInsetPx.coerceAtLeast(0)
        val safeTop = topInsetPx.coerceAtLeast(0)
        val safeRight = rightInsetPx.coerceAtLeast(0)
        val safeBottom = bottomInsetPx.coerceAtLeast(0)
        val safeBubbleW = bubbleWidth.coerceAtLeast(0)
        val safeBubbleH = bubbleHeight.coerceAtLeast(0)

        val minX = safeLeft + safeMargin
        val maxX = (screenWidth - safeRight - safeBubbleW - safeMargin).coerceAtLeast(minX)
        val minY = safeTop + safeMargin
        val maxY = (screenHeight - safeBottom - safeBubbleH - safeMargin).coerceAtLeast(minY)

        val bubbleCenterX = bubbleX + safeBubbleW / 2f
        val usableMidX = (safeLeft + (screenWidth - safeRight)) / 2f
        val isLeftEdge = bubbleCenterX < usableMidX
        val snappedX = if (isLeftEdge) minX else maxX
        val snappedY = bubbleY.coerceIn(minY, maxY)

        return SnapPosition(
            x = snappedX,
            y = snappedY,
            isLeftEdge = isLeftEdge,
        )
    }

    fun remapBubblePositionOnRotation(
        bubbleY: Int,
        isLeftEdge: Boolean,
        bubbleWidth: Int,
        bubbleHeight: Int,
        oldScreenHeight: Int,
        newScreenWidth: Int,
        newScreenHeight: Int,
        marginPx: Int,
        leftInsetPx: Int = 0,
        topInsetPx: Int = 0,
        rightInsetPx: Int = 0,
        bottomInsetPx: Int = 0,
    ): SnapPosition {
        val safeMargin = marginPx.coerceAtLeast(0)
        val safeLeft = leftInsetPx.coerceAtLeast(0)
        val safeTop = topInsetPx.coerceAtLeast(0)
        val safeRight = rightInsetPx.coerceAtLeast(0)
        val safeBottom = bottomInsetPx.coerceAtLeast(0)
        val safeBubbleW = bubbleWidth.coerceAtLeast(0)
        val safeBubbleH = bubbleHeight.coerceAtLeast(0)

        val minX = safeLeft + safeMargin
        val maxX = (newScreenWidth - safeRight - safeBubbleW - safeMargin).coerceAtLeast(minX)
        val minY = safeTop + safeMargin
        val maxY = (newScreenHeight - safeBottom - safeBubbleH - safeMargin).coerceAtLeast(minY)

        val projectedY = if (oldScreenHeight > 0) {
            val ratioY = (bubbleY.toFloat() / oldScreenHeight.toFloat()).coerceIn(0f, 1f)
            (ratioY * newScreenHeight).roundToInt()
        } else {
            bubbleY
        }

        val snappedX = if (isLeftEdge) minX else maxX
        val snappedY = projectedY.coerceIn(minY, maxY)

        return SnapPosition(
            x = snappedX,
            y = snappedY,
            isLeftEdge = isLeftEdge,
        )
    }

    fun formatScaleLabel(scale: Float): String {
        val safeScale = if (scale.isFinite()) scale else RESET_SCALE
        return String.format(Locale.US, "%.1fx", safeScale)
    }

    private fun roundToTwoDecimals(value: Float): Float {
        return round(value * 100f) / 100f
    }
}
