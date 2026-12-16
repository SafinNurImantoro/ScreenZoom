package com.safin.screenzoom.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.safin.screenzoom.R
import com.safin.screenzoom.data.SnapPosition
import com.safin.screenzoom.data.ZoomState
import com.safin.screenzoom.domain.ZoomMath
import kotlin.math.max
import kotlin.math.roundToInt

data class ScreenBounds(
    val width: Int,
    val height: Int,
    val leftInset: Int = 0,
    val topInset: Int = 0,
    val rightInset: Int = 0,
    val bottomInset: Int = 0,
    val rotation: Int = Surface.ROTATION_0,
)

class OverlayController(
    serviceContext: Context,
    private val callback: Callback,
) {

    interface Callback {
        fun onBubbleTapped()
        fun onZoomInRequested()
        fun onZoomOutRequested()
        fun onPanLockToggleRequested()
        fun onResetZoomRequested()
        fun onPanLockPan(deltaX: Float, deltaY: Float)
        fun onPanLockPinch(
            scaleFactor: Float,
            previousFocusX: Float,
            previousFocusY: Float,
            currentFocusX: Float,
            currentFocusY: Float,
        )
        fun onPanLockDoubleTapReset()
    }

    private val themedContext: Context =
        ContextThemeWrapper(serviceContext, R.style.Theme_ScreenZoom)
    private val windowManager: WindowManager =
        serviceContext.getSystemService(WindowManager::class.java)

    private var bubbleSizePx: Int = dpToPx(BUBBLE_SIZE_DP)
    private var edgeMarginPx: Int = dpToPx(EDGE_MARGIN_DP)
    private var barGapPx: Int = dpToPx(BAR_GAP_DP)

    private var screenBounds: ScreenBounds? = null
    private var latestZoomState: ZoomState = ZoomState()

    private var panLockView: PanLockOverlayView? = null
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var controlBarView: ZoomControlBarView? = null
    private var controlBarParams: WindowManager.LayoutParams? = null
    private var cachedControlBarWidth: Int = 0
    private var cachedControlBarHeight: Int = 0
    private var lastFastScaleTenths: Int = -1

    private var lastSnapPosition: SnapPosition? = null
    private var snapAnimator: ValueAnimator? = null
    private var isDragging: Boolean = false
    private var dragPosX: Float = 0f
    private var dragPosY: Float = 0f
    private var isDestroyed: Boolean = false

    val isBubbleShown: Boolean
        get() = bubbleView != null

    val isPanLockShown: Boolean
        get() = panLockView != null

    private val bubbleListener = object : FloatingBubbleView.Listener {
        override fun onBubbleTap() {
            callback.onBubbleTapped()
        }

        override fun onDragStart() {
            cancelSnapAnimator()
            isDragging = true
            removeControlBar()
            bubbleView?.cancelAutoFade()
            dragPosX = bubbleParams?.x?.toFloat() ?: 0f
            dragPosY = bubbleParams?.y?.toFloat() ?: 0f
        }

        override fun onDragMove(deltaRawX: Float, deltaRawY: Float) {
            val view = bubbleView ?: return
            val params = bubbleParams ?: return
            dragPosX += deltaRawX
            dragPosY += deltaRawY

            val bounds = screenBounds
            if (bounds != null && bounds.width > 0 && bounds.height > 0) {
                val minX = bounds.leftInset.toFloat()
                val maxX = max(bounds.leftInset, bounds.width - bounds.rightInset - bubbleSizePx).toFloat()
                val minY = bounds.topInset.toFloat()
                val maxY = max(bounds.topInset, bounds.height - bounds.bottomInset - bubbleSizePx).toFloat()
                dragPosX = dragPosX.coerceIn(minX, maxX)
                dragPosY = dragPosY.coerceIn(minY, maxY)
            }

            val nextX = dragPosX.roundToInt()
            val nextY = dragPosY.roundToInt()
            if (params.x != nextX || params.y != nextY) {
                params.x = nextX
                params.y = nextY
                safeUpdateViewLayout(view, params)
            }
        }

        override fun onDragEnd() {
            isDragging = false
            val view = bubbleView ?: return
            val params = bubbleParams ?: return
            val bounds = screenBounds
            if (bounds == null || bounds.width <= 0 || bounds.height <= 0) {
                syncControlBarAndFade(latestZoomState)
                return
            }

            val targetSnap = ZoomMath.computeEdgeSnap(
                bubbleX = params.x,
                bubbleY = params.y,
                bubbleWidth = bubbleSizePx,
                bubbleHeight = bubbleSizePx,
                screenWidth = bounds.width,
                screenHeight = bounds.height,
                marginPx = edgeMarginPx,
                leftInsetPx = bounds.leftInset,
                topInsetPx = bounds.topInset,
                rightInsetPx = bounds.rightInset,
                bottomInsetPx = bounds.bottomInset,
            )
            lastSnapPosition = targetSnap
            animateBubbleSnap(view, params, targetSnap)
        }
    }

    private val controlBarListener = object : ZoomControlBarView.Listener {
        override fun onZoomOutClick() {
            callback.onZoomOutRequested()
        }

        override fun onZoomInClick() {
            callback.onZoomInRequested()
        }

        override fun onPanLockToggleClick() {
            callback.onPanLockToggleRequested()
        }

        override fun onResetClick() {
            callback.onResetZoomRequested()
        }
    }

    private val panLockListener = object : PanLockOverlayView.Listener {
        override fun onPan(deltaX: Float, deltaY: Float) {
            callback.onPanLockPan(deltaX, deltaY)
        }

        override fun onPinch(
            scaleFactor: Float,
            previousFocusX: Float,
            previousFocusY: Float,
            currentFocusX: Float,
            currentFocusY: Float,
        ) {
            callback.onPanLockPinch(
                scaleFactor = scaleFactor,
                previousFocusX = previousFocusX,
                previousFocusY = previousFocusY,
                currentFocusX = currentFocusX,
                currentFocusY = currentFocusY,
            )
        }

        override fun onDoubleTapReset() {
            callback.onPanLockDoubleTapReset()
        }
    }

    fun showBubble(bounds: ScreenBounds, currentState: ZoomState): Boolean {
        if (isDestroyed) return false
        screenBounds = bounds
        latestZoomState = currentState

        if (bubbleView != null) {
            updateZoomState(currentState)
            return true
        }

        val initialSnap = computeInitialSnapPosition(bounds)
        lastSnapPosition = initialSnap

        var addedPanLock: PanLockOverlayView? = null
        if (currentState.isZoomed && currentState.isPanLocked) {
            val newPanLock = PanLockOverlayView(themedContext).apply {
                listener = panLockListener
            }
            if (safeAddView(newPanLock, createPanLockLayoutParams())) {
                addedPanLock = newPanLock
            } else {
                latestZoomState = currentState.copy(isPanLocked = false)
            }
        }

        val view = FloatingBubbleView(themedContext).apply {
            listener = bubbleListener
            renderZoomState(
                isZoomed = latestZoomState.isZoomed,
                scaleLabel = ZoomMath.formatScaleLabel(latestZoomState.scale),
            )
        }
        val params = createOverlayLayoutParams(initialSnap.x, initialSnap.y)

        if (!safeAddView(view, params)) {
            if (addedPanLock != null) {
                addedPanLock.listener = null
                safeRemoveView(addedPanLock)
            }
            return false
        }

        panLockView = addedPanLock
        bubbleView = view
        bubbleParams = params
        lastFastScaleTenths = scaleToTenths(latestZoomState.scale)
        syncControlBarAndFade(latestZoomState, forceReposition = true)
        return true
    }

    fun hideBubble() {
        cancelSnapAnimator()
        isDragging = false
        lastFastScaleTenths = -1
        removeControlBar()
        removePanLockOverlay()
        bubbleView?.let { view ->
            view.listener = null
            view.cancelAutoFade()
            safeRemoveView(view)
        }
        bubbleView = null
        bubbleParams = null
    }

    fun updateZoomState(state: ZoomState) {
        latestZoomState = state
        if (bubbleView == null) return

        val shouldShowPanLock = state.isZoomed && state.isPanLocked
        var zOrderChanged = false
        if (shouldShowPanLock != (panLockView != null)) {
            if (shouldShowPanLock) {
                if (attachPanLockBelowBubble()) {
                    zOrderChanged = true
                } else {
                    latestZoomState = state.copy(isPanLocked = false)
                }
            } else {
                removePanLockOverlay()
            }
        }

        val effectiveBubble = bubbleView ?: return
        val effectiveState = latestZoomState
        lastFastScaleTenths = scaleToTenths(effectiveState.scale)
        effectiveBubble.renderZoomState(
            isZoomed = effectiveState.isZoomed,
            scaleLabel = ZoomMath.formatScaleLabel(effectiveState.scale),
        )
        if (isDragging || snapAnimator?.isRunning == true) {
            effectiveBubble.cancelAutoFade()
            return
        }
        syncControlBarAndFade(effectiveState, forceReposition = zOrderChanged)
    }

    fun updateScaleFast(state: ZoomState) {
        latestZoomState = state
        val bubble = bubbleView ?: return
        val tenths = scaleToTenths(state.scale)
        if (tenths == lastFastScaleTenths) {
            return
        }
        lastFastScaleTenths = tenths
        val label = ZoomMath.formatScaleLabel(state.scale)
        bubble.renderZoomState(
            isZoomed = state.isZoomed,
            scaleLabel = label,
        )
        controlBarView?.renderState(
            scaleLabel = label,
            canZoomOut = state.canZoomOut,
            canZoomIn = state.canZoomIn,
            isPanLocked = state.isPanLocked,
        )
    }

    fun onScreenBoundsChanged(
        newBounds: ScreenBounds,
        currentState: ZoomState,
        metricsChanged: Boolean = false,
    ) {
        val oldBounds = screenBounds
        screenBounds = newBounds
        latestZoomState = currentState
        cancelSnapAnimator()
        panLockView?.resetGestureState()
        panLockView?.invalidate()

        if (metricsChanged) {
            refreshMetrics()
        }

        val oldHeight = oldBounds?.height?.takeIf { it > 0 } ?: newBounds.height
        val currentY = bubbleParams?.y
            ?: lastSnapPosition?.y
            ?: ((newBounds.height * DEFAULT_VERTICAL_RATIO).roundToInt() - bubbleSizePx / 2)
        val isLeftEdge = lastSnapPosition?.isLeftEdge ?: false

        val remapped = ZoomMath.remapBubblePositionOnRotation(
            bubbleY = currentY,
            isLeftEdge = isLeftEdge,
            bubbleWidth = bubbleSizePx,
            bubbleHeight = bubbleSizePx,
            oldScreenHeight = oldHeight,
            newScreenWidth = newBounds.width,
            newScreenHeight = newBounds.height,
            marginPx = edgeMarginPx,
            leftInsetPx = newBounds.leftInset,
            topInsetPx = newBounds.topInset,
            rightInsetPx = newBounds.rightInset,
            bottomInsetPx = newBounds.bottomInset,
        )
        lastSnapPosition = remapped

        isDragging = false
        bubbleView?.cancelDrag()
        dragPosX = remapped.x.toFloat()
        dragPosY = remapped.y.toFloat()

        val bubble = bubbleView ?: return
        val params = bubbleParams ?: return
        params.x = remapped.x
        params.y = remapped.y
        safeUpdateViewLayout(bubble, params)

        lastFastScaleTenths = scaleToTenths(currentState.scale)
        bubble.renderZoomState(
            isZoomed = currentState.isZoomed,
            scaleLabel = ZoomMath.formatScaleLabel(currentState.scale),
        )
        syncControlBarAndFade(currentState, forceReposition = true)
    }

    fun destroy() {
        isDestroyed = true
        hideBubble()
        lastSnapPosition = null
        screenBounds = null
        cachedControlBarWidth = 0
        cachedControlBarHeight = 0
        lastFastScaleTenths = -1
    }

    private fun computeInitialSnapPosition(bounds: ScreenBounds): SnapPosition {
        val previous = lastSnapPosition
        val rawX = if (previous != null) {
            if (previous.isLeftEdge) bounds.leftInset else bounds.width
        } else {
            bounds.width
        }
        val rawY = previous?.y
            ?: ((bounds.height * DEFAULT_VERTICAL_RATIO).roundToInt() - bubbleSizePx / 2)

        return ZoomMath.computeEdgeSnap(
            bubbleX = rawX,
            bubbleY = rawY,
            bubbleWidth = bubbleSizePx,
            bubbleHeight = bubbleSizePx,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            marginPx = edgeMarginPx,
            leftInsetPx = bounds.leftInset,
            topInsetPx = bounds.topInset,
            rightInsetPx = bounds.rightInset,
            bottomInsetPx = bounds.bottomInset,
        )
    }

    private fun animateBubbleSnap(
        view: FloatingBubbleView,
        params: WindowManager.LayoutParams,
        target: SnapPosition,
    ) {
        cancelSnapAnimator()
        val startX = params.x
        val startY = params.y
        if (startX == target.x && startY == target.y) {
            syncControlBarAndFade(latestZoomState)
            return
        }

        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SNAP_ANIMATION_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (bubbleView !== view) return@addUpdateListener
                val fraction = anim.animatedValue as Float
                val nextX = (startX + (target.x - startX) * fraction).roundToInt()
                val nextY = (startY + (target.y - startY) * fraction).roundToInt()
                if (params.x != nextX || params.y != nextY) {
                    params.x = nextX
                    params.y = nextY
                    safeUpdateViewLayout(view, params)
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                private var wasCancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    wasCancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (snapAnimator === animation) {
                        snapAnimator = null
                    }
                    if (wasCancelled || bubbleView !== view || isDragging) return
                    if (params.x != target.x || params.y != target.y) {
                        params.x = target.x
                        params.y = target.y
                        safeUpdateViewLayout(view, params)
                    }
                    syncControlBarAndFade(latestZoomState)
                }
            })
        }
        snapAnimator = animator
        animator.start()
    }

    private fun cancelSnapAnimator() {
        snapAnimator?.cancel()
        snapAnimator = null
    }

    private fun syncControlBarAndFade(state: ZoomState, forceReposition: Boolean = false) {
        val bubble = bubbleView ?: return
        if (state.isControlBarExpanded) {
            showOrUpdateControlBar(state, forceReposition = forceReposition)
            bubble.wakeUpAndScheduleFade(allowFade = false)
        } else {
            removeControlBar()
            bubble.wakeUpAndScheduleFade(allowFade = !state.isPanLocked)
        }
    }

    private fun showOrUpdateControlBar(state: ZoomState, forceReposition: Boolean) {
        val bParams = bubbleParams ?: return
        val bounds = screenBounds ?: return

        val existingBar = controlBarView
        val bar = existingBar ?: ZoomControlBarView(themedContext).apply {
            listener = controlBarListener
        }

        bar.renderState(
            scaleLabel = ZoomMath.formatScaleLabel(state.scale),
            canZoomOut = state.canZoomOut,
            canZoomIn = state.canZoomIn,
            isPanLocked = state.isPanLocked,
        )

        if (existingBar != null && !forceReposition) {
            return
        }

        if (cachedControlBarWidth <= 0 || cachedControlBarHeight <= 0) {
            val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            bar.measure(unspecified, unspecified)
            cachedControlBarWidth = bar.measuredWidth
            cachedControlBarHeight = bar.measuredHeight
        }

        val isLeftEdge = lastSnapPosition?.isLeftEdge
            ?: (bParams.x + bubbleSizePx / 2 < bounds.width / 2)

        val position = ZoomMath.computeControlBarPosition(
            bubbleX = bParams.x,
            bubbleY = bParams.y,
            bubbleWidth = bubbleSizePx,
            bubbleHeight = bubbleSizePx,
            isLeftEdge = isLeftEdge,
            barWidth = cachedControlBarWidth,
            barHeight = cachedControlBarHeight,
            barGapPx = barGapPx,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            marginPx = edgeMarginPx,
            leftInsetPx = bounds.leftInset,
            topInsetPx = bounds.topInset,
            rightInsetPx = bounds.rightInset,
            bottomInsetPx = bounds.bottomInset,
        )

        if (existingBar == null) {
            val params = createOverlayLayoutParams(position.x, position.y)
            if (safeAddView(bar, params)) {
                controlBarView = bar
                controlBarParams = params
            }
        } else {
            val cParams = controlBarParams ?: return
            if (cParams.x != position.x || cParams.y != position.y) {
                cParams.x = position.x
                cParams.y = position.y
                safeUpdateViewLayout(bar, cParams)
            }
        }
    }

    private fun attachPanLockBelowBubble(): Boolean {
        if (isDestroyed) return false
        val bubble = bubbleView ?: return false
        val bParams = bubbleParams ?: return false

        val newPanLock = PanLockOverlayView(themedContext).apply {
            listener = panLockListener
        }
        if (!safeAddView(newPanLock, createPanLockLayoutParams())) {
            newPanLock.listener = null
            return false
        }

        // Keep strict z-order: PanLock (bottom) < Bubble (middle) < ControlBar (top).
        removeControlBar()
        bubble.cancelAutoFade()
        safeRemoveView(bubble)
        if (!safeAddView(bubble, bParams)) {
            newPanLock.listener = null
            safeRemoveView(newPanLock)
            bubbleView = null
            bubbleParams = null
            return false
        }

        panLockView = newPanLock
        return true
    }

    private fun removePanLockOverlay() {
        panLockView?.let { view ->
            view.resetGestureState()
            view.listener = null
            safeRemoveView(view)
        }
        panLockView = null
    }

    private fun removeControlBar() {
        controlBarView?.let { bar ->
            bar.listener = null
            safeRemoveView(bar)
        }
        controlBarView = null
        controlBarParams = null
    }

    private fun refreshMetrics() {
        bubbleSizePx = dpToPx(BUBBLE_SIZE_DP)
        edgeMarginPx = dpToPx(EDGE_MARGIN_DP)
        barGapPx = dpToPx(BAR_GAP_DP)
        cachedControlBarWidth = 0
        cachedControlBarHeight = 0
    }

    private fun scaleToTenths(scale: Float): Int {
        val safeScale = if (scale.isFinite()) scale else ZoomMath.RESET_SCALE
        return (safeScale * 10f).roundToInt()
    }

    @SuppressLint("RtlHardcoded")
    private fun createPanLockLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun createOverlayLayoutParams(x: Int, y: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    private fun safeAddView(view: View, params: WindowManager.LayoutParams): Boolean {
        return try {
            windowManager.addView(view, params)
            true
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Failed to add overlay view (BadTokenException)", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to add overlay view (IllegalArgumentException)", e)
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Failed to add overlay view (IllegalStateException)", e)
            false
        }
    }

    private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Failed to update overlay view layout (BadTokenException)", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to update overlay view layout (IllegalArgumentException)", e)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Failed to update overlay view layout (IllegalStateException)", e)
        }
    }

    private fun safeRemoveView(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Failed to remove overlay view (BadTokenException)", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to remove overlay view (IllegalArgumentException)", e)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Failed to remove overlay view (IllegalStateException)", e)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * themedContext.resources.displayMetrics.density).roundToInt()
    }

    companion object {
        private const val TAG = "OverlayController"
        private const val BUBBLE_SIZE_DP = 48
        private const val EDGE_MARGIN_DP = 8
        private const val BAR_GAP_DP = 8
        private const val DEFAULT_VERTICAL_RATIO = 0.35f
        private const val SNAP_ANIMATION_DURATION_MS = 180L
    }
}
