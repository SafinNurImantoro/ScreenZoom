package com.safin.screenzoom.domain

import com.safin.screenzoom.data.ScreenPoint
import com.safin.screenzoom.data.SnapPosition
import com.safin.screenzoom.data.ZoomState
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
}
