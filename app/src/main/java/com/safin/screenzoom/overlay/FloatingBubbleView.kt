package com.safin.screenzoom.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.safin.screenzoom.R
import kotlin.math.hypot

class FloatingBubbleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onBubbleTap()
        fun onDragStart()
        fun onDragMove(deltaRawX: Float, deltaRawY: Float)
        fun onDragEnd()
    }

    var listener: Listener? = null

    private val bubbleContainer: FrameLayout
    private val bubbleIcon: ImageView
    private val bubbleScaleText: TextView

    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private val fadeHandler = Handler(Looper.getMainLooper())
    private val fadeRunnable = Runnable {
        animate()
            .alpha(IDLE_ALPHA)
            .setDuration(FADE_DURATION_MS)
            .start()
    }

    private var downRawX: Float = 0f
    private var downRawY: Float = 0f
    private var lastRawX: Float = 0f
    private var lastRawY: Float = 0f
    private var isDragging: Boolean = false
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var ignoreUntilNextDown: Boolean = false
    private var allowAutoFade: Boolean = true
    private var lastIsZoomed: Boolean? = null
    private var lastScaleLabel: String? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.overlay_floating_bubble, this, true)
        bubbleContainer = findViewById(R.id.bubble_container)
        bubbleIcon = findViewById(R.id.iv_bubble_icon)
        bubbleScaleText = findViewById(R.id.tv_bubble_scale)

        isClickable = true
        isFocusable = false
        contentDescription = context.getString(R.string.cd_floating_bubble)
    }

    fun wakeUpAndScheduleFade(allowFade: Boolean) {
        allowAutoFade = allowFade
        fadeHandler.removeCallbacks(fadeRunnable)
        animate().cancel()
        if (isAttachedToWindow && alpha < ACTIVE_ALPHA) {
            animate()
                .alpha(ACTIVE_ALPHA)
                .setDuration(WAKE_DURATION_MS)
                .start()
        } else {
            alpha = ACTIVE_ALPHA
        }
        if (allowFade) {
            fadeHandler.postDelayed(fadeRunnable, AUTO_FADE_DELAY_MS)
        }
    }

    fun cancelAutoFade() {
        fadeHandler.removeCallbacks(fadeRunnable)
        animate().cancel()
        alpha = ACTIVE_ALPHA
    }

    fun cancelDrag() {
        val hadActivePointer = activePointerId != MotionEvent.INVALID_POINTER_ID
        isDragging = false
        activePointerId = MotionEvent.INVALID_POINTER_ID
        ignoreUntilNextDown = hadActivePointer
        isPressed = false
        setPressedVisual(pressed = false)
    }

    fun renderZoomState(isZoomed: Boolean, scaleLabel: String) {
        val zoomedChanged = lastIsZoomed != isZoomed
        val labelChanged = lastScaleLabel != scaleLabel
        if (!zoomedChanged && (!isZoomed || !labelChanged)) {
            return
        }
        lastIsZoomed = isZoomed
        lastScaleLabel = scaleLabel

        if (isZoomed) {
            if (zoomedChanged) {
                bubbleContainer.setBackgroundResource(R.drawable.bg_floating_bubble_active)
                bubbleIcon.visibility = View.GONE
                bubbleScaleText.visibility = View.VISIBLE
            }
            if (zoomedChanged || labelChanged) {
                bubbleScaleText.text = scaleLabel
                contentDescription = context.getString(R.string.cd_floating_bubble_zoomed, scaleLabel)
            }
        } else {
            bubbleContainer.setBackgroundResource(R.drawable.bg_floating_bubble_idle)
            bubbleIcon.visibility = View.VISIBLE
            bubbleScaleText.visibility = View.GONE
            contentDescription = context.getString(R.string.cd_floating_bubble)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                ignoreUntilNextDown = false
                activePointerId = event.getPointerId(0)
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                isDragging = false
                cancelAutoFade()
                setPressedVisual(pressed = true)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (ignoreUntilNextDown) return true
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex != 0) return true

                val rawX = event.rawX
                val rawY = event.rawY
                if (!isDragging) {
                    val totalDx = rawX - downRawX
                    val totalDy = rawY - downRawY
                    if (hypot(totalDx.toDouble(), totalDy.toDouble()) >= touchSlop) {
                        isDragging = true
                        setPressedVisual(pressed = false)
                        lastRawX = rawX
                        lastRawY = rawY
                        listener?.onDragStart()
                    }
                } else {
                    val deltaX = rawX - lastRawX
                    val deltaY = rawY - lastRawY
                    lastRawX = rawX
                    lastRawY = rawY
                    if (deltaX != 0f || deltaY != 0f) {
                        listener?.onDragMove(deltaX, deltaY)
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (ignoreUntilNextDown) return true
                val liftedPointerId = event.getPointerId(event.actionIndex)
                if (liftedPointerId == activePointerId) {
                    setPressedVisual(pressed = false)
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    ignoreUntilNextDown = true
                    if (isDragging) {
                        isDragging = false
                        listener?.onDragEnd()
                    } else {
                        wakeUpAndScheduleFade(allowAutoFade)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (ignoreUntilNextDown) return true
                setPressedVisual(pressed = false)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (isDragging) {
                    isDragging = false
                    listener?.onDragEnd()
                } else {
                    performClick()
                    wakeUpAndScheduleFade(allowAutoFade)
                    listener?.onBubbleTap()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (ignoreUntilNextDown) return true
                setPressedVisual(pressed = false)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (isDragging) {
                    isDragging = false
                    listener?.onDragEnd()
                } else {
                    wakeUpAndScheduleFade(allowAutoFade)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        fadeHandler.removeCallbacks(fadeRunnable)
        animate().cancel()
        bubbleContainer.animate().cancel()
        super.onDetachedFromWindow()
    }

    private fun setPressedVisual(pressed: Boolean) {
        val targetScale = if (pressed) PRESS_SCALE else 1.0f
        bubbleContainer.animate().cancel()
        bubbleContainer.scaleX = targetScale
        bubbleContainer.scaleY = targetScale
    }

    companion object {
        const val AUTO_FADE_DELAY_MS = 3_000L
        const val IDLE_ALPHA = 0.35f
        const val ACTIVE_ALPHA = 1.0f
        const val FADE_DURATION_MS = 220L
        private const val WAKE_DURATION_MS = 120L
        private const val PRESS_SCALE = 0.94f
    }
}
