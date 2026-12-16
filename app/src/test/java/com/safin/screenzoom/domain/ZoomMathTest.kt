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

    @Test
    fun stepZoomInAndOut_arbitraryPinchScalesAndEpsilonBoundaries() {
        // stepZoomIn from arbitrary pinch scales rounds to 2 decimals and caps at MAX_ZOOM_SCALE
        assertEquals(2.23f, ZoomMath.stepZoomIn(1.73f, isZoomed = true), delta)
        assertEquals(2.83f, ZoomMath.stepZoomIn(2.3333333f, isZoomed = true), delta)
        assertEquals(3.17f, ZoomMath.stepZoomIn(2.6666667f, isZoomed = true), delta)
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, ZoomMath.stepZoomIn(4.67f, isZoomed = true), delta)

        // Around MIN_ZOOM_SCALE - SCALE_EPSILON (1.499f): both just above and just below produce 2.0x cleanly
        assertEquals(2.0f, ZoomMath.stepZoomIn(1.4995f, isZoomed = true), delta)
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.stepZoomIn(1.498f, isZoomed = true), delta)

        // Non-finite scales fall back to safe defaults
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.stepZoomIn(Float.NEGATIVE_INFINITY, isZoomed = true), delta)
        assertEquals(ZoomMath.DEFAULT_ENTRY_SCALE, ZoomMath.stepZoomIn(Float.POSITIVE_INFINITY, isZoomed = true), delta)

        // stepZoomOut from arbitrary pinch scales and extreme/non-finite inputs
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.stepZoomOut(1.73f), delta)
        assertEquals(1.83f, ZoomMath.stepZoomOut(2.3333333f), delta)
        assertEquals(2.17f, ZoomMath.stepZoomOut(2.6666667f), delta)
        assertEquals(4.17f, ZoomMath.stepZoomOut(4.67f), delta)
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, ZoomMath.stepZoomOut(Float.NEGATIVE_INFINITY), delta)
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, ZoomMath.stepZoomOut(Float.MAX_VALUE), delta)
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

    @Test
    fun clampCenter_atMinZoom1_5x_exactBoundsInPortraitAndLandscape() {
        // Portrait 1080x2400 at 1.5x -> halfVisible = (360, 800), range X=[360..720], Y=[800..1600]
        assertEquals(ScreenPoint(360f, 800f), ZoomMath.clampCenter(-1f, -1f, 1.5f, 1080, 2400))
        assertEquals(ScreenPoint(720f, 1600f), ZoomMath.clampCenter(1080f, 2400f, 1.5f, 1080, 2400))
        assertEquals(ScreenPoint(500f, 1000f), ZoomMath.clampCenter(500f, 1000f, 1.5f, 1080, 2400))

        // Landscape 2400x1080 at 1.5x -> halfVisible = (800, 360), range X=[800..1600], Y=[360..720]
        assertEquals(ScreenPoint(800f, 360f), ZoomMath.clampCenter(0f, 0f, 1.5f, 2400, 1080))
        assertEquals(ScreenPoint(1600f, 720f), ZoomMath.clampCenter(2400f, 1080f, 1.5f, 2400, 1080))
    }

    @Test
    fun clampCenter_extremeCoordinatesScalesAndTinyScreen_returnsFiniteClampedPoint() {
        // Float.MAX_VALUE / -Float.MAX_VALUE coordinates clamp to viewport edges
        assertEquals(
            ScreenPoint(810f, 600f),
            ZoomMath.clampCenter(Float.MAX_VALUE, -Float.MAX_VALUE, 2.0f, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(270f, 1800f),
            ZoomMath.clampCenter(-Float.MAX_VALUE, Float.MAX_VALUE, 2.0f, 1080, 2400),
        )

        // Barely above 1.0x (1.0001f)
        val tinyZoomScale = 1.0001f
        val expectedHalfW = 1080f / (2f * tinyZoomScale)
        val expectedHalfH = 2400f / (2f * tinyZoomScale)
        val tinyZoomMin = ZoomMath.clampCenter(0f, 0f, tinyZoomScale, 1080, 2400)
        val tinyZoomMax = ZoomMath.clampCenter(1080f, 2400f, tinyZoomScale, 1080, 2400)
        assertEquals(expectedHalfW, tinyZoomMin.x, delta)
        assertEquals(expectedHalfH, tinyZoomMin.y, delta)
        assertEquals(1080f - expectedHalfW, tinyZoomMax.x, delta)
        assertEquals(2400f - expectedHalfH, tinyZoomMax.y, delta)
        assertTrue(tinyZoomMin.x <= tinyZoomMax.x && tinyZoomMin.y <= tinyZoomMax.y)

        // Extreme high scale (100f)
        val highScaleMin = ZoomMath.clampCenter(0f, 0f, 100f, 1080, 2400)
        val highScaleMax = ZoomMath.clampCenter(1080f, 2400f, 100f, 1080, 2400)
        assertEquals(5.4f, highScaleMin.x, delta)
        assertEquals(12.0f, highScaleMin.y, delta)
        assertEquals(1074.6f, highScaleMax.x, delta)
        assertEquals(2388.0f, highScaleMax.y, delta)

        // Infinite scales fall back to RESET_SCALE midpoint
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(100f, 200f, Float.POSITIVE_INFINITY, 1080, 2400),
        )
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.clampCenter(100f, 200f, Float.NEGATIVE_INFINITY, 1080, 2400),
        )

        // Tiny 1x1 screen
        val tinyMin = ZoomMath.clampCenter(0f, 0f, 2.0f, 1, 1)
        val tinyMax = ZoomMath.clampCenter(1f, 1f, 2.0f, 1, 1)
        assertEquals(0.25f, tinyMin.x, delta)
        assertEquals(0.25f, tinyMin.y, delta)
        assertEquals(0.75f, tinyMax.x, delta)
        assertEquals(0.75f, tinyMax.y, delta)
        assertEquals(ScreenPoint(0.5f, 0.5f), ZoomMath.clampCenter(0f, 0f, 1.0f, 1, 1))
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

    @Test
    fun panCenter_extremeInputsInvalidDimensionsAndNonFiniteCenter_clampsSafely() {
        // Zero and negative screen dimensions return origin
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.panCenter(540f, 1200f, 50f, 50f, 2.0f, 0, 2400))
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.panCenter(540f, 1200f, 50f, 50f, 2.0f, 1080, 0))
        assertEquals(ScreenPoint(0f, 0f), ZoomMath.panCenter(540f, 1200f, 50f, 50f, 2.0f, -1080, -2400))

        // Negative or non-finite scales return screen midpoint
        assertEquals(ScreenPoint(540f, 1200f), ZoomMath.panCenter(300f, 400f, 100f, 100f, -2.0f, 1080, 2400))
        assertEquals(ScreenPoint(540f, 1200f), ZoomMath.panCenter(300f, 400f, 100f, 100f, Float.NaN, 1080, 2400))
        assertEquals(ScreenPoint(540f, 1200f), ZoomMath.panCenter(300f, 400f, 100f, 100f, Float.POSITIVE_INFINITY, 1080, 2400))
        assertEquals(ScreenPoint(540f, 1200f), ZoomMath.panCenter(300f, 400f, 100f, 100f, Float.NEGATIVE_INFINITY, 1080, 2400))

        // Non-finite currentCenter falls back to midpoint before applying delta
        val nonFiniteCenter = ZoomMath.panCenter(
            currentCenterX = Float.NaN,
            currentCenterY = Float.NEGATIVE_INFINITY,
            deltaTouchX = 200f,
            deltaTouchY = -400f,
            scale = 2.0f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(440f, nonFiniteCenter.x, delta)
        assertEquals(1400f, nonFiniteCenter.y, delta)

        // Extreme finite deltas clamp to viewport bounds; overflowing subtraction falls back cleanly to midpoint
        val extremeDeltas = ZoomMath.panCenter(540f, 1200f, Float.MAX_VALUE, -Float.MAX_VALUE, 2.0f, 1080, 2400)
        assertEquals(ScreenPoint(270f, 1800f), extremeDeltas)

        val overflowingPan = ZoomMath.panCenter(Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, 2.0f, 1080, 2400)
        assertTrue(overflowingPan.x.isFinite() && overflowingPan.y.isFinite())
        assertEquals(ScreenPoint(540f, 1200f), overflowingPan)

        // Tiny 1x1 screen pan clamps to [0.25..0.75]
        val tinyPan = ZoomMath.panCenter(0.5f, 0.5f, 10f, -10f, 2.0f, 1, 1)
        assertEquals(0.25f, tinyPan.x, delta)
        assertEquals(0.75f, tinyPan.y, delta)
    }

    @Test
    fun panCenter_multiStepEdgeHitSlideAndReverse_portraitAndLandscape() {
        // Portrait 1080x2400 at 2.0x -> bounds X=[270..810], Y=[600..1800]
        var p = ZoomMath.panCenter(540f, 1200f, 800f, 1600f, 2.0f, 1080, 2400)
        assertEquals(ScreenPoint(270f, 600f), p)

        // Push further past top-left corner -> stays pinned
        p = ZoomMath.panCenter(p.x, p.y, 400f, 400f, 2.0f, 1080, 2400)
        assertEquals(ScreenPoint(270f, 600f), p)

        // Slide downward along left edge (dx keeps pushing left, dy moves center down by 300)
        p = ZoomMath.panCenter(p.x, p.y, 200f, -600f, 2.0f, 1080, 2400)
        assertEquals(270f, p.x, delta)
        assertEquals(900f, p.y, delta)

        // Reverse pan all the way to bottom-right edge
        p = ZoomMath.panCenter(p.x, p.y, -1500f, -2400f, 2.0f, 1080, 2400)
        assertEquals(ScreenPoint(810f, 1800f), p)

        // Landscape 2400x1080 at 2.0x -> bounds X=[600..1800], Y=[270..810]
        var l = ZoomMath.panCenter(1200f, 540f, 2000f, 1000f, 2.0f, 2400, 1080)
        assertEquals(ScreenPoint(600f, 270f), l)

        // Slide right along top edge (dx moves center right by 300, dy keeps pushing top)
        l = ZoomMath.panCenter(l.x, l.y, -600f, 300f, 2.0f, 2400, 1080)
        assertEquals(900f, l.x, delta)
        assertEquals(270f, l.y, delta)

        // Reverse pan across viewport to bottom-right edge
        l = ZoomMath.panCenter(l.x, l.y, -3000f, -2000f, 2.0f, 2400, 1080)
        assertEquals(ScreenPoint(1800f, 810f), l)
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

    @Test
    fun chainedGestureWorkflow_pinchPanOffCenterPinchRotatePanPinchOut_staysFiniteAndInBounds() {
        fun assertValidState(scale: Float, x: Float, y: Float, width: Int, height: Int) {
            assertTrue(scale.isFinite())
            assertTrue(x.isFinite())
            assertTrue(y.isFinite())
            assertTrue(scale >= ZoomMath.MIN_ZOOM_SCALE - delta && scale <= ZoomMath.MAX_ZOOM_SCALE + delta)
            val clamped = ZoomMath.clampCenter(x, y, scale, width, height)
            assertEquals(clamped.x, x, delta)
            assertEquals(clamped.y, y, delta)
        }

        // Step 1: Zoom in via centered pinch in portrait (1080x2400)
        val afterPinchIn = ZoomMath.pinchZoom(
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
        assertEquals(3.0f, afterPinchIn.scale, delta)
        assertValidState(afterPinchIn.scale, afterPinchIn.centerX, afterPinchIn.centerY, 1080, 2400)

        // Step 2: 1-finger pan in portrait
        val afterPortraitPan = ZoomMath.panCenter(
            currentCenterX = afterPinchIn.centerX,
            currentCenterY = afterPinchIn.centerY,
            deltaTouchX = 300f,
            deltaTouchY = -450f,
            scale = afterPinchIn.scale,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(440f, afterPortraitPan.x, delta)
        assertEquals(1350f, afterPortraitPan.y, delta)
        assertValidState(afterPinchIn.scale, afterPortraitPan.x, afterPortraitPan.y, 1080, 2400)

        // Step 3: Off-center pinch zoom with slight focal drift
        val afterOffCenterPinch = ZoomMath.pinchZoom(
            currentScale = afterPinchIn.scale,
            currentCenterX = afterPortraitPan.x,
            currentCenterY = afterPortraitPan.y,
            scaleFactor = 1.4f,
            previousFocusX = 240f,
            previousFocusY = 600f,
            currentFocusX = 280f,
            currentFocusY = 650f,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertEquals(4.2f, afterOffCenterPinch.scale, delta)
        assertValidState(afterOffCenterPinch.scale, afterOffCenterPinch.centerX, afterOffCenterPinch.centerY, 1080, 2400)

        // Step 4: Rotate portrait (1080x2400) -> landscape (2400x1080)
        val afterRotation = ZoomMath.remapCenterOnRotation(
            centerX = afterOffCenterPinch.centerX,
            centerY = afterOffCenterPinch.centerY,
            oldWidth = 1080,
            oldHeight = 2400,
            newWidth = 2400,
            newHeight = 1080,
            scale = afterOffCenterPinch.scale,
        )
        assertValidState(afterOffCenterPinch.scale, afterRotation.x, afterRotation.y, 2400, 1080)

        // Step 5: 1-finger pan in landscape
        val afterLandscapePan = ZoomMath.panCenter(
            currentCenterX = afterRotation.x,
            currentCenterY = afterRotation.y,
            deltaTouchX = -1000f,
            deltaTouchY = 800f,
            scale = afterOffCenterPinch.scale,
            screenWidth = 2400,
            screenHeight = 1080,
        )
        assertValidState(afterOffCenterPinch.scale, afterLandscapePan.x, afterLandscapePan.y, 2400, 1080)

        // Step 6: Pinch back out to MIN_ZOOM_SCALE (1.5x)
        val afterPinchOut = ZoomMath.pinchZoom(
            currentScale = afterOffCenterPinch.scale,
            currentCenterX = afterLandscapePan.x,
            currentCenterY = afterLandscapePan.y,
            scaleFactor = 0.25f,
            previousFocusX = 2000f,
            previousFocusY = 900f,
            currentFocusX = 2000f,
            currentFocusY = 900f,
            screenWidth = 2400,
            screenHeight = 1080,
        )
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, afterPinchOut.scale, delta)
        assertValidState(afterPinchOut.scale, afterPinchOut.centerX, afterPinchOut.centerY, 2400, 1080)
    }

    @Test
    fun pinchZoom_rapidMicroPinchesUpToCapAndDownToMin_preservesBoundsWithNoDriftOrNaN() {
        var transform = ZoomTransform(scale = ZoomMath.MIN_ZOOM_SCALE, centerX = 540f, centerY = 1200f)

        // 45 micro-pinch-in steps of 1.03x reach and saturate cleanly at MAX_ZOOM_SCALE (5.0x)
        repeat(45) {
            val prevScale = transform.scale
            transform = ZoomMath.pinchZoom(
                currentScale = transform.scale,
                currentCenterX = transform.centerX,
                currentCenterY = transform.centerY,
                scaleFactor = 1.03f,
                previousFocusX = 340f,
                previousFocusY = 900f,
                currentFocusX = 340f,
                currentFocusY = 900f,
                screenWidth = 1080,
                screenHeight = 2400,
            )
            assertTrue(transform.scale.isFinite() && transform.centerX.isFinite() && transform.centerY.isFinite())
            assertTrue(transform.scale >= prevScale)
            assertTrue(transform.scale <= ZoomMath.MAX_ZOOM_SCALE)
            val clamped = ZoomMath.clampCenter(transform.centerX, transform.centerY, transform.scale, 1080, 2400)
            assertEquals(clamped.x, transform.centerX, delta)
            assertEquals(clamped.y, transform.centerY, delta)
        }
        assertEquals(ZoomMath.MAX_ZOOM_SCALE, transform.scale, delta)

        // 30 micro-pinch-out steps of 0.95x descend and saturate cleanly at MIN_ZOOM_SCALE (1.5x)
        repeat(30) {
            val prevScale = transform.scale
            transform = ZoomMath.pinchZoom(
                currentScale = transform.scale,
                currentCenterX = transform.centerX,
                currentCenterY = transform.centerY,
                scaleFactor = 0.95f,
                previousFocusX = 800f,
                previousFocusY = 1800f,
                currentFocusX = 800f,
                currentFocusY = 1800f,
                screenWidth = 1080,
                screenHeight = 2400,
            )
            assertTrue(transform.scale.isFinite() && transform.centerX.isFinite() && transform.centerY.isFinite())
            assertTrue(transform.scale <= prevScale)
            assertTrue(transform.scale >= ZoomMath.MIN_ZOOM_SCALE)
            val clamped = ZoomMath.clampCenter(transform.centerX, transform.centerY, transform.scale, 1080, 2400)
            assertEquals(clamped.x, transform.centerX, delta)
            assertEquals(clamped.y, transform.centerY, delta)
        }
        assertEquals(ZoomMath.MIN_ZOOM_SCALE, transform.scale, delta)

        // 20 centered micro-pinches up and 20 back down introduce zero center drift
        var centered = ZoomTransform(scale = 2.0f, centerX = 540f, centerY = 1200f)
        repeat(20) {
            centered = ZoomMath.pinchZoom(
                centered.scale, centered.centerX, centered.centerY,
                1.03f, 540f, 1200f, 540f, 1200f, 1080, 2400,
            )
        }
        repeat(20) {
            centered = ZoomMath.pinchZoom(
                centered.scale, centered.centerX, centered.centerY,
                0.95f, 540f, 1200f, 540f, 1200f, 1080, 2400,
            )
        }
        assertEquals(540f, centered.centerX, delta)
        assertEquals(1200f, centered.centerY, delta)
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

    @Test
    fun remapCenterOnRotation_landscapeToPortraitReverseLandscapeAndEdgeCases() {
        // Landscape (2400x1080) -> Portrait (1080x2400), ratios (0.75, 0.25) -> (810, 600)
        val landscapeToPortrait = ZoomMath.remapCenterOnRotation(
            centerX = 1800f,
            centerY = 270f,
            oldWidth = 2400,
            oldHeight = 1080,
            newWidth = 1080,
            newHeight = 2400,
            scale = 2.0f,
        )
        assertEquals(810f, landscapeToPortrait.x, delta)
        assertEquals(600f, landscapeToPortrait.y, delta)

        // Reverse-Landscape 270° -> Landscape 90° (same 2400x1080 dimensions preserves interior focus)
        val reverseToLandscape = ZoomMath.remapCenterOnRotation(
            centerX = 900f,
            centerY = 400f,
            oldWidth = 2400,
            oldHeight = 1080,
            newWidth = 2400,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(900f, reverseToLandscape.x, delta)
        assertEquals(400f, reverseToLandscape.y, delta)

        // Out-of-range ratios (< 0 and > 1) are clamped to [0..1] before clamping to viewport bounds
        val outOfRangeRatio = ZoomMath.remapCenterOnRotation(
            centerX = -500f,
            centerY = 5000f,
            oldWidth = 1080,
            oldHeight = 2400,
            newWidth = 2400,
            newHeight = 1080,
            scale = 2.0f,
        )
        assertEquals(600f, outOfRangeRatio.x, delta)
        assertEquals(810f, outOfRangeRatio.y, delta)

        // Non-finite center falls back to new screen midpoint
        assertEquals(
            ScreenPoint(1200f, 540f),
            ZoomMath.remapCenterOnRotation(Float.NaN, 500f, 1080, 2400, 2400, 1080, 2.0f),
        )
        assertEquals(
            ScreenPoint(1200f, 540f),
            ZoomMath.remapCenterOnRotation(500f, Float.POSITIVE_INFINITY, 1080, 2400, 2400, 1080, 2.0f),
        )

        // Reset scale (1.0x) always centers on new screen midpoint
        assertEquals(
            ScreenPoint(540f, 1200f),
            ZoomMath.remapCenterOnRotation(100f, 200f, 2400, 1080, 1080, 2400, ZoomMath.RESET_SCALE),
        )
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

    @Test
    fun computeEdgeSnap_exactMidpointTieBreakingAcrossPortraitLandscape90AndReverseLandscape270() {
        // Portrait 1080x2400 (top cutout 96, bottom nav 72): usableMidX = 540f, minX = 24, maxX = 936
        val portraitExactMid = ZoomMath.computeEdgeSnap(
            bubbleX = 480, // center = 540f -> tie snaps right
            bubbleY = 20,  // clamped to top inset + margin = 120
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 936, y = 120, isLeftEdge = false), portraitExactMid)

        val portraitJustLeft = ZoomMath.computeEdgeSnap(
            bubbleX = 479, // center = 539f < 540f -> snaps left
            bubbleY = 2300, // clamped to 2400 - 72 - 120 - 24 = 2184
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 24, y = 2184, isLeftEdge = true), portraitJustLeft)

        // Landscape 90° (2400x1080, left cutout 120, right 0, bottom 48):
        // usableMidX = (120 + 2400) / 2 = 1260f (shifted right from geometric 1200f)
        val landscape90GeomCenter = ZoomMath.computeEdgeSnap(
            bubbleX = 1140, // center = 1200f < 1260f -> snaps left
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 144, y = 400, isLeftEdge = true), landscape90GeomCenter)

        val landscape90ExactMid = ZoomMath.computeEdgeSnap(
            bubbleX = 1200, // center = 1260f == usableMidX -> tie snaps right
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 2256, y = 400, isLeftEdge = false), landscape90ExactMid)

        // Reverse-Landscape 270° (2400x1080, left 0, right cutout 120, bottom 48):
        // usableMidX = (0 + 2280) / 2 = 1140f (shifted left from geometric 1200f)
        val reverse270GeomCenter = ZoomMath.computeEdgeSnap(
            bubbleX = 1140, // center = 1200f >= 1140f -> snaps right
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            rightInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 2136, y = 400, isLeftEdge = false), reverse270GeomCenter)

        val reverse270ExactMid = ZoomMath.computeEdgeSnap(
            bubbleX = 1080, // center = 1140f == usableMidX -> tie snaps right
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            rightInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 2136, y = 400, isLeftEdge = false), reverse270ExactMid)

        val reverse270JustLeft = ZoomMath.computeEdgeSnap(
            bubbleX = 1079, // center = 1139f < 1140f -> snaps left
            bubbleY = 400,
            bubbleWidth = 120,
            bubbleHeight = 120,
            screenWidth = 2400,
            screenHeight = 1080,
            marginPx = 24,
            rightInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 24, y = 400, isLeftEdge = true), reverse270JustLeft)
    }

    @Test
    fun computeEdgeSnap_negativeAndOversizedInputs_clampsSafelyToMinBounds() {
        // Negative insets, margin, and bubble dimensions are coerced to 0
        val negLeft = ZoomMath.computeEdgeSnap(
            bubbleX = 100,
            bubbleY = -50,
            bubbleWidth = -40,
            bubbleHeight = -60,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = -16,
            leftInsetPx = -20,
            topInsetPx = -30,
            rightInsetPx = -25,
            bottomInsetPx = -35,
        )
        assertEquals(SnapPosition(x = 0, y = 0, isLeftEdge = true), negLeft)

        val negRight = ZoomMath.computeEdgeSnap(
            bubbleX = 800,
            bubbleY = 3000,
            bubbleWidth = -40,
            bubbleHeight = -60,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = -16,
            leftInsetPx = -20,
            topInsetPx = -30,
            rightInsetPx = -25,
            bottomInsetPx = -35,
        )
        assertEquals(SnapPosition(x = 1080, y = 2400, isLeftEdge = false), negRight)

        // Oversized insets and bubble where raw maxX < minX and raw maxY < minY clamp cleanly to (minX, minY)
        val oversizedLeft = ZoomMath.computeEdgeSnap(
            bubbleX = 0,
            bubbleY = 200,
            bubbleWidth = 300,
            bubbleHeight = 250,
            screenWidth = 400,
            screenHeight = 300,
            marginPx = 24,
            leftInsetPx = 120,
            topInsetPx = 80,
            rightInsetPx = 120,
            bottomInsetPx = 80,
        )
        assertEquals(SnapPosition(x = 144, y = 104, isLeftEdge = true), oversizedLeft)

        val oversizedRight = ZoomMath.computeEdgeSnap(
            bubbleX = 200,
            bubbleY = 200,
            bubbleWidth = 300,
            bubbleHeight = 250,
            screenWidth = 400,
            screenHeight = 300,
            marginPx = 24,
            leftInsetPx = 120,
            topInsetPx = 80,
            rightInsetPx = 120,
            bottomInsetPx = 80,
        )
        assertEquals(SnapPosition(x = 144, y = 104, isLeftEdge = false), oversizedRight)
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

    @Test
    fun remapBubblePositionOnRotation_landscapeToPortraitReverseLandscapeAndEdgeCases() {
        // Landscape 90° (1080 tall) -> Portrait (1080x2400, top cutout 96, bottom nav 72)
        val toPortraitLeft = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 540,
            isLeftEdge = true,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 24, y = 1200, isLeftEdge = true), toPortraitLeft)

        // Reverse-Landscape 270° -> Landscape 90° (cutout shifts from right to left)
        val reverseToLandscape90Left = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 400,
            isLeftEdge = true,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 2400,
            newScreenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 120,
            rightInsetPx = 0,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 144, y = 400, isLeftEdge = true), reverseToLandscape90Left)

        val reverseToLandscape90Right = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 400,
            isLeftEdge = false,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 2400,
            newScreenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 120,
            rightInsetPx = 0,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 2256, y = 400, isLeftEdge = false), reverseToLandscape90Right)

        // Landscape 90° -> Reverse-Landscape 270° (cutout shifts from left to right)
        val landscape90ToReverse270Right = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 400,
            isLeftEdge = false,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 2400,
            newScreenHeight = 1080,
            marginPx = 24,
            leftInsetPx = 0,
            rightInsetPx = 120,
            bottomInsetPx = 48,
        )
        assertEquals(SnapPosition(x = 2136, y = 400, isLeftEdge = false), landscape90ToReverse270Right)

        // oldScreenHeight <= 0 falls back to clamping raw bubbleY directly
        val zeroOldHeight = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 500,
            isLeftEdge = true,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 0,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 24, y = 500, isLeftEdge = true), zeroOldHeight)

        val negativeOldHeight = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 10,
            isLeftEdge = true,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = -100,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 24, y = 120, isLeftEdge = true), negativeOldHeight)

        // Negative and oversized bubbleY clamp to minY and maxY
        val negativeBubbleY = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = -300,
            isLeftEdge = true,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 24, y = 120, isLeftEdge = true), negativeBubbleY)

        val oversizedBubbleY = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 5000,
            isLeftEdge = false,
            bubbleWidth = 120,
            bubbleHeight = 120,
            oldScreenHeight = 1080,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = 24,
            topInsetPx = 96,
            bottomInsetPx = 72,
        )
        assertEquals(SnapPosition(x = 936, y = 2184, isLeftEdge = false), oversizedBubbleY)

        // Negative insets/margins/dimensions and oversized insets where maxX < minX, maxY < minY
        val negativeInputs = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 540,
            isLeftEdge = false,
            bubbleWidth = -10,
            bubbleHeight = -10,
            oldScreenHeight = 1080,
            newScreenWidth = 1080,
            newScreenHeight = 2400,
            marginPx = -5,
            leftInsetPx = -10,
            topInsetPx = -10,
            rightInsetPx = -10,
            bottomInsetPx = -10,
        )
        assertEquals(SnapPosition(x = 1080, y = 1200, isLeftEdge = false), negativeInputs)

        val oversizedInsets = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = 150,
            isLeftEdge = false,
            bubbleWidth = 200,
            bubbleHeight = 150,
            oldScreenHeight = 300,
            newScreenWidth = 300,
            newScreenHeight = 200,
            marginPx = 24,
            leftInsetPx = 100,
            topInsetPx = 80,
            rightInsetPx = 100,
            bottomInsetPx = 80,
        )
        assertEquals(SnapPosition(x = 124, y = 104, isLeftEdge = false), oversizedInsets)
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

    @Test
    fun computeControlBarPosition_bubbleVsBarHeightHeavyCutoutsAndInvalidDimensions() {
        // Bubble taller than bar centers bar downward relative to bubbleY
        val tallerBubble = ZoomMath.computeControlBarPosition(
            bubbleX = 24,
            bubbleY = 500,
            bubbleWidth = 120,
            bubbleHeight = 180,
            isLeftEdge = true,
            barWidth = 360,
            barHeight = 100,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(ControlBarPosition(x = 160, y = 540), tallerBubble)

        // Bubble shorter than bar centers bar upward relative to bubbleY
        val shorterBubble = ZoomMath.computeControlBarPosition(
            bubbleX = 24,
            bubbleY = 500,
            bubbleWidth = 120,
            bubbleHeight = 100,
            isLeftEdge = true,
            barWidth = 360,
            barHeight = 180,
            barGapPx = 16,
            screenWidth = 1080,
            screenHeight = 2400,
            marginPx = 24,
        )
        assertEquals(ControlBarPosition(x = 160, y = 460), shorterBubble)

        // Heavy cutouts in landscape (900x400, left/right 180, top/bottom 60, margin 20):
        // Safe bar bounds X=[200..260], Y=[80..160]
        val heavyCutoutLeft = ZoomMath.computeControlBarPosition(
            bubbleX = 200,
            bubbleY = 70,
            bubbleWidth = 100,
            bubbleHeight = 100,
            isLeftEdge = true,
            barWidth = 440,
            barHeight = 160,
            barGapPx = 16,
            screenWidth = 900,
            screenHeight = 400,
            marginPx = 20,
            leftInsetPx = 180,
            topInsetPx = 60,
            rightInsetPx = 180,
            bottomInsetPx = 60,
        )
        assertEquals(ControlBarPosition(x = 260, y = 80), heavyCutoutLeft)

        val heavyCutoutRight = ZoomMath.computeControlBarPosition(
            bubbleX = 600,
            bubbleY = 300,
            bubbleWidth = 100,
            bubbleHeight = 100,
            isLeftEdge = false,
            barWidth = 440,
            barHeight = 160,
            barGapPx = 16,
            screenWidth = 900,
            screenHeight = 400,
            marginPx = 20,
            leftInsetPx = 180,
            topInsetPx = 60,
            rightInsetPx = 180,
            bottomInsetPx = 60,
        )
        assertEquals(ControlBarPosition(x = 200, y = 160), heavyCutoutRight)

        // Zero and negative dimensions, insets, margins, and gap clamp safely to (0, 0)
        val allNegative = ZoomMath.computeControlBarPosition(
            bubbleX = -20,
            bubbleY = -30,
            bubbleWidth = -50,
            bubbleHeight = -50,
            isLeftEdge = true,
            barWidth = -100,
            barHeight = -80,
            barGapPx = -10,
            screenWidth = 0,
            screenHeight = 0,
            marginPx = -12,
            leftInsetPx = -5,
            topInsetPx = -5,
            rightInsetPx = -5,
            bottomInsetPx = -5,
        )
        assertEquals(ControlBarPosition(x = 0, y = 0), allNegative)

        // Negative screen dimensions with positive insets and margin clamp to (minX, minY)
        val negativeScreen = ZoomMath.computeControlBarPosition(
            bubbleX = 50,
            bubbleY = 50,
            bubbleWidth = 100,
            bubbleHeight = 100,
            isLeftEdge = false,
            barWidth = 200,
            barHeight = 80,
            barGapPx = 12,
            screenWidth = -100,
            screenHeight = -100,
            marginPx = 20,
            leftInsetPx = 10,
            topInsetPx = 15,
        )
        assertEquals(ControlBarPosition(x = 30, y = 35), negativeScreen)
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

    @Test
    fun formatScaleLabel_roundingBoundariesZeroNegativeAndNonFinite() {
        assertEquals("1.9x", ZoomMath.formatScaleLabel(1.94f))
        assertEquals("2.0x", ZoomMath.formatScaleLabel(1.95f))
        assertEquals("2.0x", ZoomMath.formatScaleLabel(2.04f))
        assertEquals("2.1x", ZoomMath.formatScaleLabel(2.05f))
        assertEquals("0.0x", ZoomMath.formatScaleLabel(0.0f))
        assertEquals("0.0x", ZoomMath.formatScaleLabel(-0.0f))
        assertEquals("0.0x", ZoomMath.formatScaleLabel(-0.04f))
        assertEquals("-1.5x", ZoomMath.formatScaleLabel(-1.5f))
        assertEquals("-2.3x", ZoomMath.formatScaleLabel(-2.34f))
        assertEquals("1.0x", ZoomMath.formatScaleLabel(Float.NEGATIVE_INFINITY))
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

    @Test
    fun zoomState_epsilonBoundariesForCanZoomInAndCanZoomOut() {
        val maxBoundary = ZoomMath.MAX_ZOOM_SCALE - ZoomMath.SCALE_EPSILON
        val minBoundary = ZoomMath.MIN_ZOOM_SCALE + ZoomMath.SCALE_EPSILON

        // Exact max boundary: scale < maxBoundary is false -> cannot zoom in
        val atMaxBoundary = ZoomState(isZoomed = true, scale = maxBoundary)
        assertFalse(atMaxBoundary.canZoomIn)
        assertTrue(atMaxBoundary.canZoomOut)

        // Slightly inside max boundary -> can zoom in
        val justBelowMaxBoundary = ZoomState(isZoomed = true, scale = maxBoundary - 0.0005f)
        assertTrue(justBelowMaxBoundary.canZoomIn)
        assertTrue(justBelowMaxBoundary.canZoomOut)

        // Slightly outside max boundary -> cannot zoom in
        val justAboveMaxBoundary = ZoomState(isZoomed = true, scale = maxBoundary + 0.0005f)
        assertFalse(justAboveMaxBoundary.canZoomIn)
        assertTrue(justAboveMaxBoundary.canZoomOut)

        // Exact min boundary: scale > minBoundary is false -> cannot zoom out
        val atMinBoundary = ZoomState(isZoomed = true, scale = minBoundary)
        assertTrue(atMinBoundary.canZoomIn)
        assertFalse(atMinBoundary.canZoomOut)

        // Slightly above min boundary -> can zoom out
        val justAboveMinBoundary = ZoomState(isZoomed = true, scale = minBoundary + 0.0005f)
        assertTrue(justAboveMinBoundary.canZoomIn)
        assertTrue(justAboveMinBoundary.canZoomOut)

        // Slightly below min boundary -> cannot zoom out
        val justBelowMinBoundary = ZoomState(isZoomed = true, scale = minBoundary - 0.0005f)
        assertTrue(justBelowMinBoundary.canZoomIn)
        assertFalse(justBelowMinBoundary.canZoomOut)

        // Unzoomed state always allows zoom-in and disallows zoom-out even if scale is stale
        val unzoomedHighScale = ZoomState(isZoomed = false, scale = ZoomMath.MAX_ZOOM_SCALE)
        assertTrue(unzoomedHighScale.canZoomIn)
        assertFalse(unzoomedHighScale.canZoomOut)

        // NaN scale while zoomed yields false for both directional checks
        val nanZoomed = ZoomState(isZoomed = true, scale = Float.NaN)
        assertFalse(nanZoomed.canZoomIn)
        assertFalse(nanZoomed.canZoomOut)
    }
}
