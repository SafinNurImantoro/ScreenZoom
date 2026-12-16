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
)

class OverlayController(
    serviceContext: Context,
    private val callback: Callback,
) {

    interface Callback {
        fun onBubbleTapped()
        fun onZoomInRequested()
        fun onZoomOutRequested()
        fun onResetZoomRequested()
    }

    private val themedContext: Context =
        ContextThemeWrapper(serviceContext, R.style.Theme_ScreenZoom)
    private val windowManager: WindowManager =
        serviceContext.getSystemService(WindowManager::class.java)

    private val bubbleSizePx: Int = dpToPx(BUBBLE_SIZE_DP)
    private val edgeMarginPx: Int = dpToPx(EDGE_MARGIN_DP)
    private val barGapPx: Int = dpToPx(BAR_GAP_DP)

    private var screenBounds: ScreenBounds? = null
    private var latestZoomState: ZoomState = ZoomState()

    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var controlBarView: ZoomControlBarView? = null
    private var controlBarParams: WindowManager.LayoutParams? = null

    private var lastSnapPosition: SnapPosition? = null
    private var snapAnimator: ValueAnimator? = null
    private var isDragging: Boolean = false
    private var dragPosX: Float = 0f
    private var dragPosY: Float = 0f
    private var isDestroyed: Boolean = false

    val isBubbleShown: Boolean
        get() = bubbleView != null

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

        override fun onResetClick() {
            callback.onResetZoomRequested()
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

        val view = FloatingBubbleView(themedContext).apply {
            listener = bubbleListener
            renderZoomState(
                isZoomed = currentState.isZoomed,
                scaleLabel = ZoomMath.formatScaleLabel(currentState.scale),
            )
        }
        val params = createOverlayLayoutParams(initialSnap.x, initialSnap.y)

        if (!safeAddView(view, params)) {
            return false
        }

        bubbleView = view
        bubbleParams = params
        syncControlBarAndFade(currentState)
        return true
    }

    fun hideBubble() {
        cancelSnapAnimator()
        isDragging = false
        removeControlBar()
        bubbleView?.let { view ->
            view.cancelAutoFade()
            safeRemoveView(view)
        }
        bubbleView = null
        bubbleParams = null
    }

    fun updateZoomState(state: ZoomState) {
        latestZoomState = state
        val bubble = bubbleView ?: return
        bubble.renderZoomState(
            isZoomed = state.isZoomed,
            scaleLabel = ZoomMath.formatScaleLabel(state.scale),
        )
        if (isDragging || snapAnimator?.isRunning == true) {
            bubble.cancelAutoFade()
            return
        }
        syncControlBarAndFade(state)
    }

    fun onScreenBoundsChanged(newBounds: ScreenBounds, currentState: ZoomState) {
        val oldBounds = screenBounds
        screenBounds = newBounds
        latestZoomState = currentState
        cancelSnapAnimator()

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

        if (isDragging) {
            isDragging = false
            bubbleView?.cancelDrag()
            dragPosX = remapped.x.toFloat()
            dragPosY = remapped.y.toFloat()
        }

        val bubble = bubbleView ?: return
        val params = bubbleParams ?: return
        params.x = remapped.x
        params.y = remapped.y
        safeUpdateViewLayout(bubble, params)

        bubble.renderZoomState(
            isZoomed = currentState.isZoomed,
            scaleLabel = ZoomMath.formatScaleLabel(currentState.scale),
        )
        syncControlBarAndFade(currentState)
    }

    fun destroy() {
        isDestroyed = true
        hideBubble()
        lastSnapPosition = null
        screenBounds = null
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

    private fun syncControlBarAndFade(state: ZoomState) {
        val bubble = bubbleView ?: return
        if (state.isControlBarExpanded) {
            showOrUpdateControlBar(state)
            bubble.wakeUpAndScheduleFade(allowFade = false)
        } else {
            removeControlBar()
            bubble.wakeUpAndScheduleFade(allowFade = true)
        }
    }

    private fun showOrUpdateControlBar(state: ZoomState) {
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
        )

        val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        bar.measure(unspecified, unspecified)
        val barWidth = bar.measuredWidth
        val barHeight = bar.measuredHeight

        val isLeftEdge = lastSnapPosition?.isLeftEdge
            ?: (bParams.x + bubbleSizePx / 2 < bounds.width / 2)

        val rawX = if (isLeftEdge) {
            bParams.x + bubbleSizePx + barGapPx
        } else {
            bParams.x - barGapPx - barWidth
        }
        val rawY = bParams.y + (bubbleSizePx - barHeight) / 2

        val minX = bounds.leftInset + edgeMarginPx
        val maxX = max(minX, bounds.width - bounds.rightInset - barWidth - edgeMarginPx)
        val clampedX = rawX.coerceIn(minX, maxX)

        val minY = bounds.topInset + edgeMarginPx
        val maxY = max(minY, bounds.height - bounds.bottomInset - barHeight - edgeMarginPx)
        val clampedY = rawY.coerceIn(minY, maxY)

        if (existingBar == null) {
            val params = createOverlayLayoutParams(clampedX, clampedY)
            if (safeAddView(bar, params)) {
                controlBarView = bar
                controlBarParams = params
            }
        } else {
            val cParams = controlBarParams ?: return
            if (cParams.x != clampedX || cParams.y != clampedY) {
                cParams.x = clampedX
                cParams.y = clampedY
                safeUpdateViewLayout(bar, cParams)
            }
        }
    }

    private fun removeControlBar() {
        controlBarView?.let { safeRemoveView(it) }
        controlBarView = null
        controlBarParams = null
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
