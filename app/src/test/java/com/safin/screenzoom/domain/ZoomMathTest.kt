package com.safin.screenzoom.domain

import com.safin.screenzoom.data.ControlBarPosition
import com.safin.screenzoom.data.ScreenPoint
import com.safin.screenzoom.data.SnapPosition
import com.safin.screenzoom.data.ZoomState
import com.safin.screenzoom.data.ZoomTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ZoomMathTest {

    private val delta = 0.0001f

    // --- clampScale ---

    @Test
    fun clampScale_belowMin_returnsMinZoomScale() {
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.clampScale(0.5f), delta)
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.clampScale(1.0f), delta)
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.clampScale(-3.0f), delta)
    }

    @Test
    fun clampScale_inRange_returnsSameValue() {
        assertEquals(1.5f, ZoomMath.clampScale(1.5f), delta)
        assertEquals(2.75f, ZoomMath.clampScale(2.75f), delta)
        assertEquals(5.0f, ZoomMath.clampScale(5.0f), delta)
    }

    @Test
    fun clampScale_aboveMax_returnsMaxZoomScale() {
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, ZoomMath.clampScale(5.1f), delta)
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, ZoomMath.clampScale(12.0f), delta)
    }

    @Test
    fun clampScale_nonFinite_returnsDefaultEntryScale() {
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.clampScale(Float.NaN), delta)
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.clampScale(Float.POSITIVE_INFINITY), delta)
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.clampScale(Float.NEGATIVE_INFINITY), delta)
    }

    // --- stepZoomIn / stepZoomOut ---

    @Test
    fun stepZoomIn_fromUnzoomed_returnsDefaultEntryScale() {
        assertEquals(2.0f, ZoomMath.stepZoomIn(1.0f, isZoomed = false), delta)
        assertEquals(2.0f, ZoomMath.stepZoomIn(3.0f, isZoomed = false), delta)
        assertEquals(2.0f, ZoomMath.stepZoomIn(1.0f, isZoomed = true), delta)
        assertEquals(2.0f, ZoomMath.stepZoomIn(Float.NaN, isZoomed = true), delta)
    }

    @Test
    fun stepZoomIn_stepsUpByHalfAndCapsAtMax() {
        var scale = ZoomMath.stepZoomIn(ZoomMath.RESET_SCALE, isZoomed = false)
        assertEquals(2.0f, scale, delta)

        val expectedSteps = listOf(2.5f, 3.0f, 3.5f, 4.0f, 4.5f, 5.0f, 5.0f)
        for (expected in expectedSteps) {
            scale = ZoomMath.stepZoomIn(scale, isZoomed = true)
            assertEquals(expected, scale, delta)
        }
    }

    @Test
    fun stepZoomOut_stepsDownByHalfAndCapsAtMin() {
        var scale = 3.0f
        val expectedSteps = listOf(2.5f, 2.0f, 1.5f, 1.5f)
        for (expected in expectedSteps) {
            scale = ZoomMath.stepZoomOut(scale)
            assertEquals(expected, scale, delta)
        }
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.stepZoomOut(Float.NaN), delta)
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.stepZoomOut(Float.POSITIVE_INFINITY), delta)
    }

    // --- clampCenter ---

    @Test
    fun clampCenter_portraitAt2xAnd5x_clampsToVisibleHalfBounds() {
        // Portrait 1080x2400 at 2.0x -> halfVisible = (270, 600), range X=[270, 810], Y=[600, 1800]
        assertEquals(
            ScreenPoint(270f, 600f),
            ZoomMath.clampCenter(-100f, 0f, 2.0f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(810f, 1800f),
            ZoomMath.clampCenter(1500f, 3000f, 2.0f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(540f, 1200f, 2.0f, 1080, 2400),
        )

        // Portrait 1080x2400 at 5.0x -> halfVisible = (108, 240), range X=[108, 972], Y=[240, 2160]
        assertEquals(
            ScreenPoint(108f, 240f),
            ZoomMath.clampCenter(0f, 0f, 5.0f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(972f, 2160f),
            ZoomMath.clampCenter(1080f, 2400f, 5.0f, 1080, 2400),
        )
    }

    @Test
    fun clampCenter_landscapeAt2xAnd5x_clampsToVisibleHalfBounds() {
        // Landscape 2400x1080 at 2.0x -> halfVisible = (600, 270), range X=[600, 1800], Y=[270, 810]
        assertEquals(
            ScreenPoint(600f, 270f),
            ZoomMath.clampCenter(10f, 10f, 2.0f, 2400, 1080),
        )
        assertEquals(
            ScreenPoint(1800f, 810f),
            ZoomMath.clampCenter(2390f, 1070f, 2.0f, 2400, 1080),
        )

        // Landscape 2400x1080 at 5.0x -> halfVisible = (240, 108), range X=[240, 2160], Y=[108, 972]
        assertEquals(
            ScreenPoint(240f, 108f),
            ZoomMath.clampCenter(-50f, -50f, 5.0f, 2400, 1080),
        )
        assertEquals(
            ScreenPoint(2160f, 972f),
            ZoomMath.clampCenter(5000f, 5000f, 5.0f, 2400, 1080),
        )
    }

    @Test
    fun clampCenter_atResetScaleOrInvalidScale_returnsScreenMidpoint() {
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(100f, 200f, 1.0f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(100f, 200f, 0.5f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(100f, 200f, Float.NaN, 1080, 2400),
        )
    }

    @Test
    fun clampCenter_nonFiniteCoordinates_defaultToMidpoint() {
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(Float.NaN, Float.POSITIVE_INFINITY, 2.0f, 1080, 2400),
        )
    }

    @Test
    fun clampCenter_zeroOrNegativeScreenDimensions_returnsOrigin() {
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.clampCenter(500f, 500f, 2.0f, 0, 2400))
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.clampCenter(500f, 500f, 2.0f, 1080, 0))
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.clampCenter(500f, 500f, 2.0f, -1080, -2400))
    }

    // --- panCenter ---

    @Test
    fun panCenter_draggingRightAndDown_movesCenterLeftAndUpByDeltaDividedByScale() {
        val result = ZoomMath.panCenter(
            currentCenterX = 540f,
            currentCenterY = 1200f,
            deltaTouchX = 200f,
            deltaTouchY = 400f,
            scale = 2.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(440f, result.x, delta)
        assertEquals(1000f, result.y, delta)
    }

    @Test
    fun panCenter_exceedingEdges_clampsToBounds() {
        val topLeft = ZoomMath.panCenter(
            currentCenterX = 540f,
            currentCenterY = 1200f,
            deltaTouchX = 2000f,
            deltaTouchY = 4000f,
            scale = 2.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(270f, topLeft.x, delta)
        assertEquals(600f, topLeft.y, delta)

        val bottomRight = ZoomMath.panCenter(
            currentCenterX = 540f,
            currentCenterY = 1200f,
            deltaTouchX = -2000f,
            deltaTouchY = -4000f,
            scale = 2.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(810f, bottomRight.x, delta)
        assertEquals(1800f, bottomRight.y, delta)
    }

    @Test
    fun panCenter_atResetScale_returnsMidpointNoOp() {
        val result = ZoomMath.panCenter(
            currentCenterX = 300f,
            currentCenterY = 400f,
            deltaTouchX = 150f,
            deltaTouchY = -200f,
            scale = 1.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(ScreenPoint(540f, 1200f), result)
    }

    @Test
    fun panCenter_nonFiniteDeltas_areTreatedAsZero() {
        val result = ZoomMath.panCenter(
            currentCenterX = 540f,
            currentCenterY = 1200f,
            deltaTouchX = Float.NaN,
            deltaTouchY = Float.POSITIVE_INFINITY,
            scale = 2.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(ScreenPoint(540f, 1200f), result)
    }

    // --- pinchZoom ---

    @Test
    fun pinchZoom_atScreenCenter_scalesWhileKeepingCenterFixed() {
        val centered = ZoomMath.pinchZoom(
            currentScale = 2.0f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.5f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(3.0f, centered.scale, delta)
        assertEquals(540f, centered.centerX, delta)
        assertEquals(1200f, centered.centerY, delta)

        val offCenterViewport = ZoomMath.pinchZoom(
            currentScale = 2.0f,
            currentCenterX = 600f,
            currentCenterY = 1000f,
            scaleFactor = 1.5f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(3.0f, offCenterViewport.scale, delta)
        assertEquals(600f, offCenterViewport.centerX, delta)
        assertEquals(1000f, offCenterViewport.centerY, delta)
    }

    @Test
    fun pinchZoom_offCenterFocalPoint_keepsWorldPointUnderFocusStationary() {
        val screenWidth = 1080
        val screenHeight = 2400
        val halfW = screenWidth / 2f
        val halfH = screenHeight / 2f
        val focusX = 340f
        val focusY = 800f
        val startScale = 2.0f
        val startCenterX = 540f
        val startCenterY = 1200f

        val worldXBefore = startCenterX + (focusX - halfW) / startScale
        val worldYBefore = startCenterY + (focusY - halfH) / startScale

        val zoomedIn = ZoomMath.pinchZoom(
            currentScale = startScale,
            currentCenterX = startCenterX,
            currentCenterY = startCenterY,
            scaleFactor = 2.0f,
            previousFocusX = focusX,
            previousFocusY = focusY,
            currentFocusX = focusX,
            currentFocusY = focusY,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
        )
        assertEquals(4.0f, zoomedIn.scale, delta)
        assertEquals(490f, zoomedIn.centerX, delta)
        assertEquals(1100f, zoomedIn.centerY, delta)

        val worldXAfterIn = zoomedIn.centerX + (focusX - halfW) / zoomedIn.scale
        val worldYAfterIn = zoomedIn.centerY + (focusY - halfH) / zoomedIn.scale
        assertEquals(worldXBefore, worldXAfterIn, delta)
        assertEquals(worldYBefore, worldYAfterIn, delta)

        val zoomedBackOut = ZoomMath.pinchZoom(
            currentScale = zoomedIn.scale,
            currentCenterX = zoomedIn.centerX,
            currentCenterY = zoomedIn.centerY,
            scaleFactor = 0.5f,
            previousFocusX = focusX,
            previousFocusY = focusY,
            currentFocusX = focusX,
            currentFocusY = focusY,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
        )
        assertEquals(2.0f, zoomedBackOut.scale, delta)
        assertEquals(startCenterX, zoomedBackOut.centerX, delta)
        assertEquals(startCenterY, zoomedBackOut.centerY, delta)
    }

    @Test
    fun pinchZoom_simultaneousPinchAndFocalPan_shiftsCenterAccurately() {
        val result = ZoomMath.pinchZoom(
            currentScale = 2.0f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.25f,
            previousFocusX = 440f,
            previousFocusY = 1000f,
            currentFocusX = 640f,
            currentFocusY = 1300f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.5f, result.scale, delta)
        assertEquals(450f, result.centerX, delta)
        assertEquals(1060f, result.centerY, delta)

        // World point under previousFocus (490, 1100) must now lie under currentFocus
        assertEquals(490f, result.centerX + (640f - 540f) / result.scale, delta)
        assertEquals(1100f, result.centerY + (1300f - 1200f) / result.scale, delta)

        // Pure two-finger pan (scaleFactor = 1.0f) matches panCenter semantics
        val purePan = ZoomMath.pinchZoom(
            currentScale = 2.0f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.0f,
            previousFocusX = 440f,
            previousFocusY = 1000f,
            currentFocusX = 640f,
            currentFocusY = 1400f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.0f, purePan.scale, delta)
        assertEquals(440f, purePan.centerX, delta)
        assertEquals(1000f, purePan.centerY, delta)
    }

    @Test
    fun pinchZoom_scaleClamping_staysWithinMinAndMaxBounds() {
        val belowMin = ZoomMath.pinchZoom(
            currentScale = 1.8f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 0.5f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, belowMin.scale, delta)

        val aboveMax = ZoomMath.pinchZoom(
            currentScale = 4.0f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 2.0f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, aboveMax.scale, delta)

        // When already saturated at MAX_ZOOM_SCALE, stationary off-center focus does not drift center
        val saturatedMax = ZoomMath.pinchZoom(
            currentScale = ZoomMath.MAX_ZOOM_SCALE,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.5f,
            previousFocusX = 200f,
            previousFocusY = 400f,
            currentFocusX = 200f,
            currentFocusY = 400f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, saturatedMax.scale, delta)
        assertEquals(540f, saturatedMax.centerX, delta)
        assertEquals(1200f, saturatedMax.centerY, delta)
    }

    @Test
    fun pinchZoom_outOfBoundsFocalZoom_clampsToViewportEdgesInPortraitAndLandscape() {
        // Portrait 1080x2400: 4.0x -> 2.0x (valid bounds X=[270..810], Y=[600..1800])
        val portraitTopLeft = ZoomMath.pinchZoom(
            currentScale = 4.0f,
            currentCenterX = 135f,
            currentCenterY = 300f,
            scaleFactor = 0.5f,
            previousFocusX = 1080f,
            previousFocusY = 2400f,
            currentFocusX = 1080f,
            currentFocusY = 2400f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.0f, portraitTopLeft.scale, delta)
        assertEquals(270f, portraitTopLeft.centerX, delta)
        assertEquals(600f, portraitTopLeft.centerY, delta)

        val portraitBottomRight = ZoomMath.pinchZoom(
            currentScale = 4.0f,
            currentCenterX = 945f,
            currentCenterY = 2100f,
            scaleFactor = 0.5f,
            previousFocusX = 0f,
            previousFocusY = 0f,
            currentFocusX = 0f,
            currentFocusY = 0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.0f, portraitBottomRight.scale, delta)
        assertEquals(810f, portraitBottomRight.centerX, delta)
        assertEquals(1800f, portraitBottomRight.centerY, delta)

        // Landscape 2400x1080: 4.0x -> 2.0x (valid bounds X=[600..1800], Y=[270..810])
        val landscapeTopLeft = ZoomMath.pinchZoom(
            currentScale = 4.0f,
            currentCenterX = 300f,
            currentCenterY = 135f,
            scaleFactor = 0.5f,
            previousFocusX = 2400f,
            previousFocusY = 1080f,
            currentFocusX = 2400f,
            currentFocusY = 1080f,
            screenWidth = 2400,
            screenHeight = 1080,
        )
        assertEquals(2.0f, landscapeTopLeft.scale, delta)
        assertEquals(600f, landscapeTopLeft.centerX, delta)
        assertEquals(270f, landscapeTopLeft.centerY, delta)

        val landscapeBottomRight = ZoomMath.pinchZoom(
            currentScale = 4.0f,
            currentCenterX = 2100f,
            currentCenterY = 945f,
            scaleFactor = 0.5f,
            previousFocusX = 0f,
            previousFocusY = 0f,
            currentFocusX = 0f,
            currentFocusY = 0f,
            screenWidth = 2400,
            screenHeight = 1080,
        )
        assertEquals(2.0f, landscapeBottomRight.scale, delta)
        assertEquals(1800f, landscapeBottomRight.centerX, delta)
        assertEquals(810f, landscapeBottomRight.centerY, delta)
    }

    @Test
    fun pinchZoom_nonFiniteOrNonPositiveInputs_returnsSafeFiniteTransform() {
        val nanScaleFactor = ZoomMath.pinchZoom(
            currentScale = 2.5f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = Float.NaN,
            previousFocusX = 400f,
            previousFocusY = 900f,
            currentFocusX = 400f,
            currentFocusY = 900f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.5f, nanScaleFactor.scale, delta)
        assertEquals(540f, nanScaleFactor.centerX, delta)
        assertEquals(1200f, nanScaleFactor.centerY, delta)

        val negativeScaleFactor = ZoomMath.pinchZoom(
            currentScale = 2.5f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = -1.5f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(2.5f, negativeScaleFactor.scale, delta)
        assertEquals(540f, negativeScaleFactor.centerX, delta)
        assertEquals(1200f, negativeScaleFactor.centerY, delta)

        val zeroScaleFactor = ZoomMath.pinchZoom(
            currentScale = Float.NaN,
            currentCenterX = Float.NaN,
            currentCenterY = Float.NEGATIVE_INFINITY,
            scaleFactor = 0f,
            previousFocusX = Float.NaN,
            previousFocusY = Float.POSITIVE_INFINITY,
            currentFocusX = Float.NEGATIVE_INFINITY,
            currentFocusY = Float.NaN,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertTrue(zeroScaleFactor.scale.isFinite())
        assertTrue(zeroScaleFactor.centerX.isFinite())
        assertTrue(zeroScaleFactor.centerY.isFinite())
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, zeroScaleFactor.scale, delta)
        assertEquals(540f, zeroScaleFactor.centerX, delta)
        assertEquals(1200f, zeroScaleFactor.centerY, delta)

        val zeroDimensions = ZoomMath.pinchZoom(
            currentScale = 2.5f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.2f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = 0,
            screenHeight = 2400,
        )
        assertEquals(ZoomTransform(scale = 2.5f, centerX = 0f, centerY = 0f), zeroDimensions)

        val negativeDimensions = ZoomMath.pinchZoom(
            currentScale = -2.0f,
            currentCenterX = 540f,
            currentCenterY = 1200f,
            scaleFactor = 1.2f,
            previousFocusX = 540f,
            previousFocusY = 1200f,
            currentFocusX = 540f,
            currentFocusY = 1200f,
            screenWidth = -1080,
            screenHeight = -2400,
        )
        assertEquals(
            ZoomTransform(scale = ZoomMath.DEFAULT_ENTRY_SCALE, centerX = 0f, centerY = 0f),
            negativeDimensions,
        )
    }

    // --- remapCenterOnRotation ---

    @Test
    fun remapCenterOnRotation_portraitToLandscape_preservesRelativeFocusAndClamps() {
        // Portrait 1080x2400 center (270, 1800) => ratios (0.25, 0.75)
        // Landscape 2400x1080 at 2.0x => projected (600, 810), which lies on the valid boundary [600..1800], [270..810]
        val remapped = ZoomMath.remapCenterOnRotation(
            centerX = 270f,
            centerY = 1800f,
            oldWidth = 1080,
            oldHeight = 2400,
            newWidth = 2400,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(600f, remapped.x, delta)
        assertEquals(810f, remapped.y, delta)

        // Extreme top-left ratio (0.1, 0.1) clamps to landscape 2.0x min bounds (600, 270)
        val clamped = ZoomMath.remapCenterOnRotation(
            centerX = 108f,
            centerY = 240f,
            oldWidth = 1080,
            oldHeight = 2400,
            newWidth = 2400,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(600f, clamped.x, delta)
        assertEquals(270f, clamped.y, delta)
    }

    @Test
    fun remapCenterOnRotation_invalidOldDimensions_fallsBackToNewMidpoint() {
        val remapped = ZoomMath.remapCenterOnRotation(
            centerX = 200f,
            centerY = 300f,
            oldWidth = 0,
            oldHeight = 2400,
            newWidth = 2400,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(ScreenPoint(1200f, 540f), remapped)
    }

    @Test
    fun remapCenterOnRotation_invalidNewDimensions_returnsOrigin() {
        val remapped = ZoomMath.remapCenterOnRotation(
            centerX = 540f,
            centerY = 1200f,
            oldWidth = 1080,
            oldHeight = 2400,
            newWidth = 0,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(ScreenPoint(0f, 0f), remapped)
    }

    // --- computeEdgeSnap ---

    @Test
    fun computeEdgeSnap_leftAndRightHalves_snapsToNearestEdge() {
        val leftSnap = ZoomMath.computeEdgeSnap(
            bubbleX = 200,
            bubbleY = 500,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(SnapPosition(x = 24, y = 500, isLeftEdge = true), leftSnap)

        val rightSnap = ZoomMath.computeEdgeSnap(
            bubbleX = 600,
            bubbleY = 500,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(SnapPosition(x = 1080 - 120 - 24, y = 500, isLeftEdge = false), rightSnap)
    }

    @Test
    fun computeEdgeSnap_respectsInsetsAndClampsY() {
        val topClampedLeft = ZoomMath.computeEdgeSnap(
            bubbleX = 100,
            bubbleY = 10,
            bubbleWidth = 100,
            bubbleHeight = 100,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 16,
            leftInsetPx = 80,
            topInsetPx = 60,
            rightInsetPx = 40,
            bottomInsetPx = 50,
        )
        assertEquals(SnapPosition(x = 96, y = 76, isLeftEdge = true), topClampedLeft)

        val bottomClampedRight = ZoomMath.computeEdgeSnap(
            bubbleX = 1500,
            bubbleY = 2000,
            bubbleWidth = 100,
            bubbleHeight = 100,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 16,
            leftInsetPx = 80,
            topInsetPx = 60,
            rightInsetPx = 40,
            bottomInsetPx = 50,
        )
        assertEquals(
            SnapPosition(
                x = 2400 - 40 - 100 - 16,
                y = 1080 - 50 - 100 - 16,
                isLeftEdge = false,
            ),
            bottomClampedRight,
        )
    }

    // --- remapBubblePositionOnRotation ---

    @Test
    fun remapBubblePositionOnRotation_preservesSideAndVerticalRatio() {
        // Portrait 1080x2400 -> Landscape 2400x1080, bubbleY = 1200 (ratio 0.5) => projected Y = 540
        val leftRemapped = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 1200,
            isLeftEdge = true,
            bubbleWidth = 100,
            bubbleHeight = 100,
            oldScreenHeight = 2400,
            newScreenWidth = 2400,
            newScreenHeight = 1080,
            marginPx = 20,
            leftInsetPx = 80,
            topInsetPx = 40,
            rightInsetPx = 0,
            bottomInsetPx = 40,
        )
        assertEquals(SnapPosition(x = 100, y = 540, isLeftEdge = true), leftRemapped)

        // Right side near bottom (bubbleY = 2300 / 2400) clamps to maxY in landscape
        val rightRemapped = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 2300,
            isLeftEdge = false,
            bubbleWidth = 100,
            bubbleHeight = 100,
            oldScreenHeight = 2400,
            newScreenWidth = 2400,
            newScreenHeight = 1080,
            marginPx = 20,
            leftInsetPx = 80,
            topInsetPx = 40,
            rightInsetPx = 30,
            bottomInsetPx = 50,
        )
        assertEquals(
            SnapPosition(
                x = 2400 - 30 - 100 - 20,
                y = 1080 - 50 - 100 - 20,
                isLeftEdge = false,
            ),
            rightRemapped,
        )
    }

    // --- computeControlBarPosition ---

    @Test
    fun computeControlBarPosition_leftEdgeBubble_placesBarToRightVerticallyCentered() {
        val pos = ZoomMath.computeControlBarPosition(
            bubbleX = 24,
            bubbleY = 1000,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(ControlBarPosition(x = 160, y = 990), pos)
    }

    @Test
    fun computeControlBarPosition_rightEdgeBubble_placesBarToLeftVerticallyCentered() {
        val pos = ZoomMath.computeControlBarPosition(
            bubbleX = 936,
            bubbleY = 1000,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = false,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(ControlBarPosition(x = 500, y = 990), pos)
    }

    @Test
    fun computeControlBarPosition_landscapeCutoutsLeftAndRight_keepsBarInsideSafeBounds() {
        // Landscape 90°: display cutout on left (leftInsetPx = 96, rightInsetPx = 0)
        // Safe horizontal range for bar: minX = 120, maxX = 2400 - 420 - 24 = 1956
        val landscape90LeftBubble = ZoomMath.computeControlBarPosition(
            bubbleX = 120,
            bubbleY = 480,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 96,
            rightInsetPx = 0,
        )
        assertEquals(ControlBarPosition(x = 256, y = 470), landscape90LeftBubble)
        assertTrue(landscape90LeftBubble.x >= 96 + 24)

        val landscape90ClampedLeft = ZoomMath.computeControlBarPosition(
            bubbleX = 300,
            bubbleY = 480,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = false,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 96,
            rightInsetPx = 0,
        )
        assertEquals(ControlBarPosition(x = 120, y = 470), landscape90ClampedLeft)

        // Reverse-Landscape 270°: display cutout on right (leftInsetPx = 0, rightInsetPx = 96)
        // Safe horizontal range for bar: minX = 24, maxX = 2400 - 96 - 420 - 24 = 1860
        val reverseLandscape270RightBubble = ZoomMath.computeControlBarPosition(
            bubbleX = 2160,
            bubbleY = 480,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = false,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 0,
            rightInsetPx = 96,
        )
        assertEquals(ControlBarPosition(x = 1724, y = 470), reverseLandscape270RightBubble)
        assertTrue(reverseLandscape270RightBubble.x + 420 <= 2400 - 96 - 24)

        val reverseLandscape270ClampedRight = ZoomMath.computeControlBarPosition(
            bubbleX = 1900,
            bubbleY = 480,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 420,
            barHeight = 140,
            barGapPx = 16,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 0,
            rightInsetPx = 96,
        )
        assertEquals(ControlBarPosition(x = 1860, y = 470), reverseLandscape270ClampedRight)
    }

    @Test
    fun computeControlBarPosition_topAndBottomEdges_clampsWithinVerticalInsetsAndMargin() {
        // minY = 88 + 24 = 112, maxY = 2400 - 72 - 160 - 24 = 2144
        val topClamped = ZoomMath.computeControlBarPosition(
            bubbleX = 24,
            bubbleY = 112,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 400,
            barHeight = 160,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
            topInsetPx = 88,
            bottomInsetPx = 72,
        )
        assertEquals(ControlBarPosition(x = 160, y = 112), topClamped)

        val bottomClamped = ZoomMath.computeControlBarPosition(
            bubbleX = 24,
            bubbleY = 2184,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 400,
            barHeight = 160,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
            topInsetPx = 88,
            bottomInsetPx = 72,
        )
        assertEquals(ControlBarPosition(x = 160, y = 2144), bottomClamped)
    }

    @Test
    fun computeControlBarPosition_narrowScreen_clampsWithinMinAndMaxX() {
        // screenWidth = 540, insets = 10/10, margin = 20, barWidth = 420 => minX = 30, maxX = 90
        val narrowLeftEdge = ZoomMath.computeControlBarPosition(
            bubbleX = 30,
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 420,
            barHeight = 120,
            barGapPx = 16,
            screenWidth = 540,
            screenHeight = 1000,
            marginPx = 20,
            leftInsetPx = 10,
            rightInsetPx = 10,
        )
        assertEquals(ControlBarPosition(x = 90, y = 400), narrowLeftEdge)

        val narrowRightEdge = ZoomMath.computeControlBarPosition(
            bubbleX = 390,
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = false,
            barWidth = 420,
            barHeight = 120,
            barGapPx = 16,
            screenWidth = 540,
            screenHeight = 1000,
            marginPx = 20,
            leftInsetPx = 10,
            rightInsetPx = 10,
        )
        assertEquals(ControlBarPosition(x = 30, y = 400), narrowRightEdge)

        // Ultra-narrow screen where bar exceeds usable width still safely clamps to minX = 30
        val ultraNarrow = ZoomMath.computeControlBarPosition(
            bubbleX = 30,
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            isLeftEdge = true,
            barWidth = 420,
            barHeight = 120,
            barGapPx = 16,
            screenWidth = 320,
            screenHeight = 1000,
            marginPx = 20,
            leftInsetPx = 10,
            rightInsetPx = 10,
        )
        assertEquals(ControlBarPosition(x = 30, y = 400), ultraNarrow)
    }

    // --- formatScaleLabel ---

    @Test
    fun formatScaleLabel_usesDotDecimalRegardlessOfDefaultLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("id-ID"))
            assertEquals("1.0x", ZoomMath.formatScaleLabel(1.0f))
            assertEquals("2.5x", ZoomMath.formatScaleLabel(2.5f))
            assertEquals("5.0x", ZoomMath.formatScaleLabel(5.0f))
            assertEquals("1.0x", ZoomMath.formatScaleLabel(Float.NaN))
            assertEquals("1.0x", ZoomMath.formatScaleLabel(Float.POSITIVE_INFINITY))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // --- ZoomState capability flags ---

    @Test
    fun zoomState_canZoomInAndCanZoomOutFlagsAcrossScaleBoundaries() {
        val resetState = ZoomState(isZoomed = false, scale = 1.0f)
        assertTrue(resetState.canZoomIn)
        assertFalse(resetState.canZoomOut)

        val minZoomState = ZoomState(isZoomed = true, scale = 1.5f)
        assertTrue(minZoomState.canZoomIn)
        assertFalse(minZoomState.canZoomOut)

        val midZoomState = ZoomState(isZoomed = true, scale = 2.0f)
        assertTrue(midZoomState.canZoomIn)
        assertTrue(midZoomState.canZoomOut)

        val maxZoomState = ZoomState(isZoomed = true, scale = 5.0f)
        assertFalse(maxZoomState.canZoomIn)
        assertTrue(maxZoomState.canZoomOut)
    }

    @Test
    fun zoomState_isPanLockedDefaultsFalseAndPreservesZoomCapabilityFlags() {
        val defaultState = ZoomState()
        assertFalse(defaultState.isPanLocked)
        assertFalse(defaultState.isControlBarExpanded)

        val lockedUnzoomed = ZoomState(isZoomed = false, scale = 1.0f, isPanLocked = true)
        assertTrue(lockedUnzoomed.isPanLocked)
        assertTrue(lockedUnzoomed.canZoomIn)
        assertFalse(lockedUnzoomed.canZoomOut)

        val lockedAtMin = ZoomState(isZoomed = true, scale = 1.5f, isPanLocked = true)
        assertTrue(lockedAtMin.isPanLocked)
        assertTrue(lockedAtMin.canZoomIn)
        assertFalse(lockedAtMin.canZoomOut)

        val lockedMid = ZoomState(isZoomed = true, scale = 2.5f, isPanLocked = true)
        assertTrue(lockedMid.isPanLocked)
        assertTrue(lockedMid.canZoomIn)
        assertTrue(lockedMid.canZoomOut)

        val lockedAtMax = ZoomState(isZoomed = true, scale = 5.0f, isPanLocked = true)
        assertTrue(lockedAtMax.isPanLocked)
        assertFalse(lockedAtMax.canZoomIn)
        assertTrue(lockedAtMax.canZoomOut)
    }
}
