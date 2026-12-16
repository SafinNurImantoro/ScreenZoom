package com.safin.screenzoom.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.safin.screenzoom.R
import kotlin.math.hypot

class PanLockOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onPan(deltaX: Float, deltaY: Float)
        fun onPinch(
            scaleFactor: Float,
            previousFocusX: Float,
            previousFocusY: Float,
            currentFocusX: Float,
            currentFocusY: Float,
        )
        fun onDoubleTapReset()
    }

    var listener: Listener? = null

    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = BORDER_WIDTH_DP * resources.displayMetrics.density
        color = ContextCompat.getColor(context, R.color.overlay_pan_lock_border)
    }

    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var isPanning: Boolean = false
    private var isPinching: Boolean = false
    private var hadPinchInGesture: Boolean = false
    private var ignoreUntilNextDown: Boolean = false
    private var isResettingGestureState: Boolean = false
    private var previousFocusX: Float = 0f
    private var previousFocusY: Float = 0f
    private val deferredDoubleTapRunnable = Runnable {
        listener?.onDoubleTapReset()
    }

    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                hadPinchInGesture = true
                isPanning = false
                previousFocusX = detector.focusX
                previousFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val scaleFactor = detector.scaleFactor
                val currentFocusX = detector.focusX
                val currentFocusY = detector.focusY
                val prevX = previousFocusX
                val prevY = previousFocusY
                previousFocusX = currentFocusX
                previousFocusY = currentFocusY

                if (
                    !scaleFactor.isFinite() ||
                    scaleFactor <= 0f ||
                    !prevX.isFinite() ||
                    !prevY.isFinite() ||
                    !currentFocusX.isFinite() ||
                    !currentFocusY.isFinite()
                ) {
                    return true
                }
                if (scaleFactor == 1.0f && currentFocusX == prevX && currentFocusY == prevY) {
                    return true
                }
                listener?.onPinch(
                    scaleFactor = scaleFactor,
                    previousFocusX = prevX,
                    previousFocusY = prevY,
                    currentFocusX = currentFocusX,
                    currentFocusY = currentFocusY,
                )
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinching = false
                previousFocusX = 0f
                previousFocusY = 0f
            }
        },
    ).apply {
        isQuickScaleEnabled = false
        isStylusScaleEnabled = false
    }

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!isPinching && !hadPinchInGesture) {
                    ignoreUntilNextDown = true
                    isPanning = false
                    removeCallbacks(deferredDoubleTapRunnable)
                    post(deferredDoubleTapRunnable)
                    return true
                }
                return false
            }
        },
    ).apply {
        setIsLongpressEnabled(false)
    }

    init {
        setWillNotDraw(false)
        isClickable = true
        isFocusable = false
        contentDescription = context.getString(R.string.cd_pan_lock_overlay)
    }

    fun resetGestureState() {
        if (isResettingGestureState) return
        isResettingGestureState = true
        try {
            removeCallbacks(deferredDoubleTapRunnable)
            val hadActiveGesture =
                activePointerId != MotionEvent.INVALID_POINTER_ID || isPinching || isPanning
            clearGestureFlags()
            ignoreUntilNextDown = hadActiveGesture
            val now = SystemClock.uptimeMillis()
            val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            try {
                scaleGestureDetector.onTouchEvent(cancelEvent)
                gestureDetector.onTouchEvent(cancelEvent)
            } finally {
                cancelEvent.recycle()
            }
        } finally {
            isResettingGestureState = false
        }
    }

    override fun onDetachedFromWindow() {
        resetGestureState()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val halfStroke = borderPaint.strokeWidth / 2f
        canvas.drawRect(halfStroke, halfStroke, w - halfStroke, h - halfStroke, borderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            ignoreUntilNextDown = false
            hadPinchInGesture = false
            isPanning = false
            activePointerId = event.getPointerId(0)
            downX = event.getX(0)
            downY = event.getY(0)
            lastX = downX
            lastY = downY
        } else if (ignoreUntilNextDown) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                clearGestureFlags()
                ignoreUntilNextDown = false
            }
            return true
        }

        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            isPanning = false
            if (!hadPinchInGesture) {
                hadPinchInGesture = true
                cancelGestureDetector()
            }
        }

        scaleGestureDetector.onTouchEvent(event)
        if (!hadPinchInGesture && !isPinching && event.pointerCount == 1) {
            gestureDetector.onTouchEvent(event)
        }
        if (ignoreUntilNextDown) {
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> Unit

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (isPinching || scaleGestureDetector.isInProgress) {
                    previousFocusX = scaleGestureDetector.focusX
                    previousFocusY = scaleGestureDetector.focusY
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isPinching || scaleGestureDetector.isInProgress || event.pointerCount != 1) {
                    isPanning = false
                    val index = event.findPointerIndex(activePointerId)
                    if (index != -1) {
                        lastX = event.getX(index)
                        lastY = event.getY(index)
                        downX = lastX
                        downY = lastY
                    }
                } else {
                    var pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex == -1 && event.pointerCount > 0) {
                        activePointerId = event.getPointerId(0)
                        pointerIndex = 0
                        lastX = event.getX(0)
                        lastY = event.getY(0)
                        downX = lastX
                        downY = lastY
                        isPanning = false
                    }
                    if (pointerIndex != -1) {
                        val x = event.getX(pointerIndex)
                        val y = event.getY(pointerIndex)
                        if (!isPanning) {
                            val totalDx = x - downX
                            val totalDy = y - downY
                            if (hypot(totalDx.toDouble(), totalDy.toDouble()) >= touchSlop) {
                                isPanning = true
                                lastX = x
                                lastY = y
                            }
                        } else {
                            val dx = x - lastX
                            val dy = y - lastY
                            lastX = x
                            lastY = y
                            if (dx != 0f || dy != 0f) {
                                listener?.onPan(dx, dy)
                            }
                        }
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val actionIndex = event.actionIndex
                val liftedPointerId = event.getPointerId(actionIndex)
                if (liftedPointerId == activePointerId) {
                    val newIndex = if (actionIndex == 0) 1 else 0
                    if (newIndex < event.pointerCount) {
                        activePointerId = event.getPointerId(newIndex)
                        lastX = event.getX(newIndex)
                        lastY = event.getY(newIndex)
                        downX = lastX
                        downY = lastY
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                } else {
                    val remainingIndex = event.findPointerIndex(activePointerId)
                    if (remainingIndex != -1) {
                        lastX = event.getX(remainingIndex)
                        lastY = event.getY(remainingIndex)
                        downX = lastX
                        downY = lastY
                    }
                }
                if (isPinching || scaleGestureDetector.isInProgress) {
                    previousFocusX = scaleGestureDetector.focusX
                    previousFocusY = scaleGestureDetector.focusY
                }
                isPanning = false
            }

            MotionEvent.ACTION_UP -> {
                if (!isPanning && !hadPinchInGesture && !isPinching) {
                    performClick()
                }
                clearGestureFlags()
            }

            MotionEvent.ACTION_CANCEL -> {
                clearGestureFlags()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun cancelGestureDetector() {
        val now = SystemClock.uptimeMillis()
        val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        try {
            gestureDetector.onTouchEvent(cancelEvent)
        } finally {
            cancelEvent.recycle()
        }
    }

    private fun clearGestureFlags() {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isPanning = false
        isPinching = false
        hadPinchInGesture = false
        previousFocusX = 0f
        previousFocusY = 0f
    }

    companion object {
        private const val BORDER_WIDTH_DP = 2.5f
    }
}
