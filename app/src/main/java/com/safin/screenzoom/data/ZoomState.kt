package com.safin.screenzoom.data

import com.safin.screenzoom.domain.ZoomMath

data class ScreenPoint(
    val x: Float,
    val y: Float,
)

data class SnapPosition(
    val x: Int,
    val y: Int,
    val isLeftEdge: Boolean,
)

data class ZoomTransform(
    val scale: Float,
    val centerX: Float,
    val centerY: Float,
)

data class ControlBarPosition(
    val x: Int,
    val y: Int,
)

data class ZoomState(
    val isZoomed: Boolean = false,
    val scale: Float = ZoomMath.RESET_SCALE,
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val isControlBarExpanded: Boolean = false,
    val isPanLocked: Boolean = false,
) {
    val canZoomIn: Boolean
        get() = !isZoomed || scale < ZoomMath.MAX_ZOOM_SCALE - ZoomMath.SCALE_EPSILON

    val canZoomOut: Boolean
        get() = isZoomed && scale > ZoomMath.MIN_ZOOM_SCALE + ZoomMath.SCALE_EPSILON
}
