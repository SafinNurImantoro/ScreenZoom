package com.safin.screenzoom.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.MagnificationConfig
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Region
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.safin.screenzoom.data.ZoomState
import com.safin.screenzoom.domain.ZoomMath
import com.safin.screenzoom.overlay.OverlayController
import com.safin.screenzoom.overlay.ScreenBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class ZoomAccessibilityService : AccessibilityService() {

    private var serviceScope: CoroutineScope? = null
    private var overlayController: OverlayController? = null
    private var magnificationListener: MagnificationController.OnMagnificationChangedListener? = null
    private var screenOffReceiver: BroadcastReceiver? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingBoundsRecheck = Runnable {
        if (isConnected) {
            handleDisplayOrConfigChange()
        }
    }
    private var zoomState: ZoomState = ZoomState()
    private var lastScreenBounds: ScreenBounds? = null
    private var lastDensityDpi: Int = 0
    private var lastFontScale: Float = 0f
    private var isConnected: Boolean = false
    private var expectedTargetScale: Float = ZoomMath.RESET_SCALE
    private var expectedTargetZoomed: Boolean = false
    private var expectedAnimated: Boolean = false
    private var ignoreExternalUntilMs: Long = 0L

    private val overlayCallback = object : OverlayController.Callback {
        override fun onBubbleTapped() {
            if (!isConnected) return
            if (!zoomState.isZoomed) {
                val bounds = readCurrentScreenBounds()
                lastScreenBounds = bounds
                val targetScale = ZoomMath.DEFAULT_ENTRY_SCALE
                val clampedCenter = ZoomMath.clampCenter(
                    centerX = bounds.width / 2f,
                    centerY = bounds.height / 2f,
                    scale = targetScale,
                    screenWidth = bounds.width,
                    screenHeight = bounds.height,
                )
                if (applyMagnification(targetScale, clampedCenter.x, clampedCenter.y, animate = true)) {
                    zoomState = zoomState.copy(
                        isZoomed = true,
                        scale = targetScale,
                        centerX = clampedCenter.x,
                        centerY = clampedCenter.y,
                        screenWidth = bounds.width,
                        screenHeight = bounds.height,
                        isControlBarExpanded = true,
                    )
                    overlayController?.updateZoomState(zoomState)
                }
            } else if (!zoomState.isControlBarExpanded) {
                zoomState = zoomState.copy(isControlBarExpanded = true)
                overlayController?.updateZoomState(zoomState)
            } else {
                zoomState = zoomState.copy(isControlBarExpanded = false)
                overlayController?.updateZoomState(zoomState)
            }
        }

        override fun onZoomInRequested() {
            if (!isConnected) return
            val bounds = readCurrentScreenBounds()
            lastScreenBounds = bounds
            val targetScale = ZoomMath.stepZoomIn(zoomState.scale, zoomState.isZoomed)
            val baseCenterX = if (zoomState.isZoomed && zoomState.screenWidth > 0) {
                zoomState.centerX
            } else {
                bounds.width / 2f
            }
            val baseCenterY = if (zoomState.isZoomed && zoomState.screenHeight > 0) {
                zoomState.centerY
            } else {
                bounds.height / 2f
            }
            val clampedCenter = ZoomMath.clampCenter(
                centerX = baseCenterX,
                centerY = baseCenterY,
                scale = targetScale,
                screenWidth = bounds.width,
                screenHeight = bounds.height,
            )
            if (applyMagnification(targetScale, clampedCenter.x, clampedCenter.y, animate = true)) {
                zoomState = zoomState.copy(
                    isZoomed = true,
                    scale = targetScale,
                    centerX = clampedCenter.x,
                    centerY = clampedCenter.y,
                    screenWidth = bounds.width,
                    screenHeight = bounds.height,
                    isControlBarExpanded = true,
                )
                overlayController?.updateZoomState(zoomState)
            }
        }

        override fun onZoomOutRequested() {
            if (!isConnected || !zoomState.isZoomed) return
            val bounds = readCurrentScreenBounds()
            lastScreenBounds = bounds
            val targetScale = ZoomMath.stepZoomOut(zoomState.scale)
            val clampedCenter = ZoomMath.clampCenter(
                centerX = zoomState.centerX,
                centerY = zoomState.centerY,
                scale = targetScale,
                screenWidth = bounds.width,
                screenHeight = bounds.height,
            )
            if (applyMagnification(targetScale, clampedCenter.x, clampedCenter.y, animate = true)) {
                zoomState = zoomState.copy(
                    isZoomed = true,
                    scale = targetScale,
                    centerX = clampedCenter.x,
                    centerY = clampedCenter.y,
                    screenWidth = bounds.width,
                    screenHeight = bounds.height,
                    isControlBarExpanded = true,
                )
                overlayController?.updateZoomState(zoomState)
            }
        }

        override fun onPanLockToggleRequested() {
            if (!isConnected || !zoomState.isZoomed) return
            val nextLocked = !zoomState.isPanLocked
            zoomState = zoomState.copy(isPanLocked = nextLocked)
            val controller = overlayController ?: return
            controller.updateZoomState(zoomState)
            if (nextLocked && !controller.isPanLockShown) {
                zoomState = zoomState.copy(isPanLocked = false)
                controller.updateZoomState(zoomState)
            }
            if (!controller.isBubbleShown) {
                zoomState = zoomState.copy(isPanLocked = false, isControlBarExpanded = false)
                ServiceBus.setBubbleDesired(false)
                ServiceBus.setBubbleVisible(false)
            }
        }

        override fun onResetZoomRequested() {
            if (!isConnected) return
            resetZoomState(animate = true, notifyOverlay = true)
        }

        override fun onPanLockPan(deltaX: Float, deltaY: Float) {
            panBy(deltaX, deltaY)
        }

        override fun onPanLockPinch(
            scaleFactor: Float,
            previousFocusX: Float,
            previousFocusY: Float,
            currentFocusX: Float,
            currentFocusY: Float,
        ) {
            pinchBy(
                scaleFactor = scaleFactor,
                previousFocusX = previousFocusX,
                previousFocusY = previousFocusY,
                currentFocusX = currentFocusX,
                currentFocusY = currentFocusY,
            )
        }

        override fun onPanLockDoubleTapReset() {
            if (!isConnected) return
            resetZoomState(animate = true, notifyOverlay = true)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        unregisterScreenOffReceiver()
        unregisterDisplayListener()
        unregisterMagnificationListener()
        overlayController?.destroy()
        overlayController = null
        serviceScope?.cancel()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope = scope

        val initialBounds = readCurrentScreenBounds()
        lastScreenBounds = initialBounds
        lastDensityDpi = resources.configuration.densityDpi
        lastFontScale = resources.configuration.fontScale
        zoomState = ZoomState(
            centerX = initialBounds.width / 2f,
            centerY = initialBounds.height / 2f,
            screenWidth = initialBounds.width,
            screenHeight = initialBounds.height,
        )
        overlayController = OverlayController(this, overlayCallback)
        registerMagnificationListener()
        registerScreenOffReceiver()
        registerDisplayListener()
        isConnected = true

        ServiceBus.setAccessibilityConnected(true)
        Log.d(TAG, "ZoomAccessibilityService connected")

        scope.launch {
            ServiceBus.commands.collect { command ->
                handleCommand(command)
            }
        }

        if (ServiceBus.isOverlayRunning.value && ServiceBus.isBubbleDesired.value) {
            showBubbleOverlay()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: ScreenZoom does not read or inspect screen content.
    }

    override fun onInterrupt() {
        Log.d(TAG, "ZoomAccessibilityService interrupted")
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isConnected) return
        val metricsChanged =
            newConfig.densityDpi != lastDensityDpi || newConfig.fontScale != lastFontScale
        if (metricsChanged) {
            lastDensityDpi = newConfig.densityDpi
            lastFontScale = newConfig.fontScale
        }
        handleDisplayOrConfigChange(forceMetricsRefresh = metricsChanged)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    internal fun panBy(deltaTouchX: Float, deltaTouchY: Float) {
        if (!isConnected || !zoomState.isZoomed) return
        val bounds = resolveActiveBounds()
        val nextCenter = ZoomMath.panCenter(
            currentCenterX = zoomState.centerX,
            currentCenterY = zoomState.centerY,
            deltaTouchX = deltaTouchX,
            deltaTouchY = deltaTouchY,
            scale = zoomState.scale,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        setZoomDirectInternal(
            scale = zoomState.scale,
            centerX = nextCenter.x,
            centerY = nextCenter.y,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            animate = false,
            alreadyClamped = true,
        )
    }

    internal fun pinchBy(
        scaleFactor: Float,
        previousFocusX: Float,
        previousFocusY: Float,
        currentFocusX: Float,
        currentFocusY: Float,
    ) {
        if (!isConnected || !zoomState.isZoomed) return
        val bounds = resolveActiveBounds()
        val transform = ZoomMath.pinchZoom(
            currentScale = zoomState.scale,
            currentCenterX = zoomState.centerX,
            currentCenterY = zoomState.centerY,
            scaleFactor = scaleFactor,
            previousFocusX = previousFocusX,
            previousFocusY = previousFocusY,
            currentFocusX = currentFocusX,
            currentFocusY = currentFocusY,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        setZoomDirectInternal(
            scale = transform.scale,
            centerX = transform.centerX,
            centerY = transform.centerY,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            animate = false,
            alreadyClamped = true,
        )
    }

    internal fun setZoomDirect(scale: Float, centerX: Float, centerY: Float, animate: Boolean) {
        if (!isConnected) return
        val bounds = resolveActiveBounds()
        setZoomDirectInternal(
            scale = scale,
            centerX = centerX,
            centerY = centerY,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            animate = animate,
            alreadyClamped = false,
        )
    }

    private fun setZoomDirectInternal(
        scale: Float,
        centerX: Float,
        centerY: Float,
        screenWidth: Int,
        screenHeight: Int,
        animate: Boolean,
        alreadyClamped: Boolean,
    ) {
        if (!scale.isFinite() || scale <= ZoomMath.RESET_SCALE + ZoomMath.SCALE_EPSILON) {
            resetZoomState(animate = animate, notifyOverlay = true)
            return
        }

        val clampedScale = if (alreadyClamped) scale else ZoomMath.clampScale(scale)
        val finalCenterX: Float
        val finalCenterY: Float
        if (alreadyClamped) {
            finalCenterX = centerX
            finalCenterY = centerY
        } else {
            val clampedCenter = ZoomMath.clampCenter(
                centerX = centerX,
                centerY = centerY,
                scale = clampedScale,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
            )
            finalCenterX = clampedCenter.x
            finalCenterY = clampedCenter.y
        }

        val previous = zoomState
        val scaleUnchanged = previous.isZoomed &&
            abs(previous.scale - clampedScale) <= ZoomMath.SCALE_EPSILON
        if (!applyMagnification(
                scale = clampedScale,
                centerX = finalCenterX,
                centerY = finalCenterY,
                animate = animate,
                skipLegacyScaleUpdate = scaleUnchanged,
            )
        ) {
            return
        }

        zoomState = zoomState.copy(
            isZoomed = true,
            scale = clampedScale,
            centerX = finalCenterX,
            centerY = finalCenterY,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
        )

        if (!previous.isZoomed) {
            overlayController?.updateZoomState(zoomState)
        } else if (!scaleUnchanged) {
            overlayController?.updateScaleFast(zoomState)
        }
    }

    private fun handleCommand(command: ServiceCommand) {
        when (command) {
            ServiceCommand.SHOW_BUBBLE -> showBubbleOverlay()
            ServiceCommand.HIDE_BUBBLE -> hideBubbleOverlay()
            ServiceCommand.TOGGLE_BUBBLE -> {
                val isShown = overlayController?.isBubbleShown ?: ServiceBus.isBubbleVisible.value
                if (isShown) {
                    hideBubbleOverlay()
                } else {
                    ServiceBus.setBubbleDesired(true)
                    showBubbleOverlay()
                }
            }
            ServiceCommand.STOP_OVERLAY -> {
                resetZoomState(animate = true, notifyOverlay = false)
                overlayController?.hideBubble()
                ServiceBus.setBubbleDesired(false)
                ServiceBus.setBubbleVisible(false)
                ServiceBus.setOverlayRunning(false)
            }
        }
    }

    private fun showBubbleOverlay() {
        val bounds = readCurrentScreenBounds()
        lastScreenBounds = bounds
        zoomState = if (zoomState.isZoomed) {
            zoomState.copy(
                screenWidth = bounds.width,
                screenHeight = bounds.height,
            )
        } else {
            zoomState.copy(
                centerX = bounds.width / 2f,
                centerY = bounds.height / 2f,
                screenWidth = bounds.width,
                screenHeight = bounds.height,
            )
        }
        val shown = overlayController?.showBubble(bounds, zoomState) == true
        if (!shown) {
            zoomState = zoomState.copy(isPanLocked = false, isControlBarExpanded = false)
            ServiceBus.setBubbleDesired(false)
        }
        ServiceBus.setBubbleVisible(shown)
    }

    private fun hideBubbleOverlay() {
        zoomState = zoomState.copy(isControlBarExpanded = false, isPanLocked = false)
        overlayController?.hideBubble()
        ServiceBus.setBubbleDesired(false)
        ServiceBus.setBubbleVisible(false)
    }

    private fun resetZoomState(animate: Boolean, notifyOverlay: Boolean) {
        val bounds = readCurrentScreenBounds()
        lastScreenBounds = bounds
        zoomState = ZoomState(
            isZoomed = false,
            scale = ZoomMath.RESET_SCALE,
            centerX = bounds.width / 2f,
            centerY = bounds.height / 2f,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            isControlBarExpanded = false,
            isPanLocked = false,
        )
        resetMagnification(animate)
        if (notifyOverlay) {
            overlayController?.updateZoomState(zoomState)
        }
    }

    private fun armProgrammaticGuard(
        targetZoomed: Boolean,
        targetScale: Float,
        animate: Boolean,
    ) {
        expectedTargetZoomed = targetZoomed
        expectedTargetScale = targetScale
        expectedAnimated = animate
        ignoreExternalUntilMs = SystemClock.uptimeMillis() +
            if (animate) ANIMATED_SYNC_GUARD_MS else INSTANT_SYNC_GUARD_MS
    }

    private fun applyMagnification(
        scale: Float,
        centerX: Float,
        centerY: Float,
        animate: Boolean,
        skipLegacyScaleUpdate: Boolean = false,
    ): Boolean {
        val clampedScale = ZoomMath.clampScale(scale)
        armProgrammaticGuard(
            targetZoomed = true,
            targetScale = clampedScale,
            animate = animate,
        )
        val applied = try {
            val controller = magnificationController
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Api33MagnificationHelper.applyMagnification(
                    controller = controller,
                    scale = clampedScale,
                    centerX = centerX,
                    centerY = centerY,
                    animate = animate,
                )
            } else {
                applyLegacyMagnification(
                    controller = controller,
                    scale = clampedScale,
                    centerX = centerX,
                    centerY = centerY,
                    animate = animate,
                    skipScaleUpdate = skipLegacyScaleUpdate,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply magnification (scale=$clampedScale)", e)
            false
        }
        if (!applied) {
            ignoreExternalUntilMs = 0L
        }
        return applied
    }

    @Suppress("DEPRECATION")
    private fun applyLegacyMagnification(
        controller: MagnificationController,
        scale: Float,
        centerX: Float,
        centerY: Float,
        animate: Boolean,
        skipScaleUpdate: Boolean,
    ): Boolean {
        if (skipScaleUpdate) {
            return controller.setCenter(centerX, centerY, animate)
        }
        val scaleApplied = controller.setScale(scale, animate)
        if (scaleApplied) {
            controller.setCenter(centerX, centerY, animate)
        }
        return scaleApplied
    }

    private fun resetMagnification(animate: Boolean) {
        armProgrammaticGuard(
            targetZoomed = false,
            targetScale = ZoomMath.RESET_SCALE,
            animate = animate,
        )
        try {
            val controller = magnificationController
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Api33MagnificationHelper.resetMagnification(controller, animate)
            } else {
                controller.reset(animate)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to reset magnification", e)
            ignoreExternalUntilMs = 0L
        }
    }

    private fun registerMagnificationListener() {
        unregisterMagnificationListener()
        val listener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33MagnificationHelper.createListener(::onExternalMagnificationChanged)
        } else {
            createLegacyMagnificationListener()
        }
        try {
            magnificationController.addListener(listener)
            magnificationListener = listener
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register magnification listener", e)
        }
    }

    private fun unregisterMagnificationListener() {
        val listener = magnificationListener ?: return
        magnificationListener = null
        try {
            magnificationController.removeListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister magnification listener", e)
        }
    }

    private fun createLegacyMagnificationListener(): MagnificationController.OnMagnificationChangedListener {
        @Suppress("DEPRECATION")
        return MagnificationController.OnMagnificationChangedListener { _, _, scale, centerX, centerY ->
            onExternalMagnificationChanged(
                scale = scale,
                centerX = centerX,
                centerY = centerY,
                isActivated = null,
            )
        }
    }

    private fun onExternalMagnificationChanged(
        scale: Float,
        centerX: Float,
        centerY: Float,
        isActivated: Boolean?,
    ) {
        if (!isConnected) return

        val isExternallyReset = isActivated == false ||
            !scale.isFinite() ||
            scale <= ZoomMath.RESET_SCALE + ZoomMath.SCALE_EPSILON

        val now = SystemClock.uptimeMillis()
        if (now < ignoreExternalUntilMs) {
            if (!expectedAnimated) {
                // Continuous pan/pinch/rotation frames: never disarm early or rewind centerX/Y.
                return
            }
            val reachedExpected = if (!expectedTargetZoomed) {
                isExternallyReset
            } else {
                !isExternallyReset && abs(scale - expectedTargetScale) <= SCALE_SYNC_TOLERANCE
            }
            if (reachedExpected) {
                ignoreExternalUntilMs = 0L
            }
            return
        }

        if (isExternallyReset) {
            if (zoomState.isZoomed || zoomState.isControlBarExpanded || zoomState.isPanLocked) {
                val bounds = readCurrentScreenBounds()
                lastScreenBounds = bounds
                zoomState = ZoomState(
                    isZoomed = false,
                    scale = ZoomMath.RESET_SCALE,
                    centerX = bounds.width / 2f,
                    centerY = bounds.height / 2f,
                    screenWidth = bounds.width,
                    screenHeight = bounds.height,
                    isControlBarExpanded = false,
                    isPanLocked = false,
                )
                overlayController?.updateZoomState(zoomState)
            }
            return
        }

        val bounds = readCurrentScreenBounds()
        lastScreenBounds = bounds
        val clampedScale = ZoomMath.clampScale(scale)
        val clampedCenter = ZoomMath.clampCenter(
            centerX = centerX,
            centerY = centerY,
            scale = clampedScale,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        val wasZoomed = zoomState.isZoomed
        val prevScale = zoomState.scale
        zoomState = zoomState.copy(
            isZoomed = true,
            scale = clampedScale,
            centerX = clampedCenter.x,
            centerY = clampedCenter.y,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        if (wasZoomed != zoomState.isZoomed || abs(prevScale - clampedScale) > SCALE_SYNC_TOLERANCE) {
            overlayController?.updateZoomState(zoomState)
        }
    }

    private fun handleDisplayOrConfigChange(forceMetricsRefresh: Boolean = false) {
        val newBounds = readCurrentScreenBounds()
        if (newBounds.width <= 0 || newBounds.height <= 0) return
        val previousBounds = lastScreenBounds
        if (!forceMetricsRefresh && newBounds == previousBounds) return
        lastScreenBounds = newBounds

        if (zoomState.isZoomed) {
            val dimensionsChanged =
                zoomState.screenWidth != newBounds.width || zoomState.screenHeight != newBounds.height
            val rotationChanged =
                previousBounds != null && previousBounds.rotation != newBounds.rotation
            if (dimensionsChanged || rotationChanged) {
                val remapped = ZoomMath.remapCenterOnRotation(
                    centerX = zoomState.centerX,
                    centerY = zoomState.centerY,
                    oldWidth = zoomState.screenWidth,
                    oldHeight = zoomState.screenHeight,
                    newWidth = newBounds.width,
                    newHeight = newBounds.height,
                    scale = zoomState.scale,
                )
                applyMagnification(zoomState.scale, remapped.x, remapped.y, animate = false)
                zoomState = zoomState.copy(
                    centerX = remapped.x,
                    centerY = remapped.y,
                    screenWidth = newBounds.width,
                    screenHeight = newBounds.height,
                )
            }
        } else {
            zoomState = zoomState.copy(
                centerX = newBounds.width / 2f,
                centerY = newBounds.height / 2f,
                screenWidth = newBounds.width,
                screenHeight = newBounds.height,
            )
        }

        overlayController?.onScreenBoundsChanged(
            newBounds = newBounds,
            currentState = zoomState,
            metricsChanged = forceMetricsRefresh,
        )
    }

    private fun registerScreenOffReceiver() {
        unregisterScreenOffReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (
                    intent?.action == Intent.ACTION_SCREEN_OFF &&
                    isConnected &&
                    (zoomState.isZoomed || zoomState.isPanLocked || zoomState.isControlBarExpanded)
                ) {
                    resetZoomState(animate = false, notifyOverlay = true)
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                this,
                receiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOffReceiver = receiver
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register ACTION_SCREEN_OFF receiver", e)
        }
    }

    private fun unregisterScreenOffReceiver() {
        val receiver = screenOffReceiver ?: return
        screenOffReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "ACTION_SCREEN_OFF receiver already unregistered", e)
        }
    }

    private fun registerDisplayListener() {
        unregisterDisplayListener()
        val displayManager = getSystemService(DisplayManager::class.java) ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(displayId: Int) {
                if (!isConnected || displayId != resolveActiveDisplayId()) return
                handleDisplayOrConfigChange()
                mainHandler.removeCallbacks(pendingBoundsRecheck)
                mainHandler.postDelayed(pendingBoundsRecheck, DISPLAY_CHANGE_RECHECK_DELAY_MS)
            }
        }
        try {
            displayManager.registerDisplayListener(listener, mainHandler)
            displayListener = listener
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register DisplayListener", e)
        }
    }

    private fun unregisterDisplayListener() {
        mainHandler.removeCallbacks(pendingBoundsRecheck)
        val listener = displayListener ?: return
        displayListener = null
        val displayManager = getSystemService(DisplayManager::class.java) ?: return
        try {
            displayManager.unregisterDisplayListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister DisplayListener", e)
        }
    }

    private fun resolveActiveDisplayId(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                display?.displayId?.let { return it }
            } catch (_: UnsupportedOperationException) {
                // AccessibilityService context may not be associated with a visual display on some OEMs.
            }
        }
        return Display.DEFAULT_DISPLAY
    }

    private fun readCurrentDisplayRotation(): Int {
        val displayManager = getSystemService(DisplayManager::class.java)
        val activeDisplay = displayManager?.getDisplay(resolveActiveDisplayId())
            ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        return activeDisplay?.rotation ?: Surface.ROTATION_0
    }

    private fun readCurrentScreenBounds(): ScreenBounds {
        val rotation = readCurrentDisplayRotation()
        val windowManager = getSystemService(WindowManager::class.java)
        if (windowManager == null) {
            val fallback = resources.displayMetrics
            return ScreenBounds(
                width = fallback.widthPixels,
                height = fallback.heightPixels,
                rotation = rotation,
            )
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30WindowBoundsHelper.readScreenBounds(windowManager, rotation)
        } else {
            readLegacyScreenBounds(windowManager, rotation)
        }
    }

    @Suppress("DEPRECATION")
    private fun readLegacyScreenBounds(windowManager: WindowManager, rotation: Int): ScreenBounds {
        val metrics = DisplayMetrics()
        val display = windowManager.defaultDisplay
        display?.getRealMetrics(metrics)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && display != null) {
            return Api29CutoutHelper.readBoundsWithCutout(display, metrics, rotation)
        }
        return ScreenBounds(
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            rotation = rotation,
        )
    }

    private fun resolveActiveBounds(): ScreenBounds {
        val cached = lastScreenBounds
        if (cached != null && cached.width > 0 && cached.height > 0) {
            return cached
        }
        val bounds = readCurrentScreenBounds()
        lastScreenBounds = bounds
        return bounds
    }

    private fun cleanup() {
        if (
            !isConnected &&
            serviceScope == null &&
            overlayController == null &&
            magnificationListener == null &&
            screenOffReceiver == null &&
            displayListener == null
        ) {
            return
        }
        isConnected = false

        unregisterScreenOffReceiver()
        unregisterDisplayListener()
        resetMagnification(animate = false)
        unregisterMagnificationListener()

        ignoreExternalUntilMs = 0L
        expectedTargetZoomed = false
        expectedTargetScale = ZoomMath.RESET_SCALE
        expectedAnimated = false
        lastScreenBounds = null

        overlayController?.destroy()
        overlayController = null

        serviceScope?.cancel()
        serviceScope = null

        zoomState = ZoomState()

        val wasRunning = ServiceBus.isOverlayRunning.value
        ServiceBus.setAccessibilityConnected(false)
        ServiceBus.setBubbleDesired(false)
        ServiceBus.setOverlayRunning(false)
        ServiceBus.setBubbleVisible(false)
        if (wasRunning) {
            stopService(Intent(this, KeepAliveService::class.java))
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33MagnificationHelper {

        fun applyMagnification(
            controller: MagnificationController,
            scale: Float,
            centerX: Float,
            centerY: Float,
            animate: Boolean,
        ): Boolean {
            val builder = MagnificationConfig.Builder()
                .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
                .setScale(scale)
                .setCenterX(centerX)
                .setCenterY(centerY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                builder.setActivated(true)
            }
            return controller.setMagnificationConfig(builder.build(), animate)
        }

        fun resetMagnification(
            controller: MagnificationController,
            animate: Boolean,
        ): Boolean {
            return controller.resetCurrentMagnification(animate) || controller.reset(animate)
        }

        fun createListener(
            onChanged: (scale: Float, centerX: Float, centerY: Float, isActivated: Boolean?) -> Unit,
        ): MagnificationController.OnMagnificationChangedListener {
            return object : MagnificationController.OnMagnificationChangedListener {
                @Deprecated("Deprecated in API 33")
                override fun onMagnificationChanged(
                    controller: MagnificationController,
                    region: Region,
                    scale: Float,
                    centerX: Float,
                    centerY: Float,
                ) {
                    // Handled by the API 33+ MagnificationConfig overload below.
                }

                override fun onMagnificationChanged(
                    controller: MagnificationController,
                    region: Region,
                    config: MagnificationConfig,
                ) {
                    if (config.mode != MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN &&
                        config.mode != MagnificationConfig.MAGNIFICATION_MODE_DEFAULT
                    ) {
                        return
                    }
                    val isActivated: Boolean? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        config.isActivated
                    } else {
                        null
                    }
                    onChanged(config.scale, config.centerX, config.centerY, isActivated)
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private object Api29CutoutHelper {

        fun readBoundsWithCutout(
            display: Display,
            metrics: DisplayMetrics,
            rotation: Int,
        ): ScreenBounds {
            val cutout = display.cutout
            return ScreenBounds(
                width = metrics.widthPixels,
                height = metrics.heightPixels,
                leftInset = cutout?.safeInsetLeft ?: 0,
                topInset = cutout?.safeInsetTop ?: 0,
                rightInset = cutout?.safeInsetRight ?: 0,
                bottomInset = cutout?.safeInsetBottom ?: 0,
                rotation = rotation,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private object Api30WindowBoundsHelper {

        fun readScreenBounds(windowManager: WindowManager, rotation: Int): ScreenBounds {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            return ScreenBounds(
                width = bounds.width(),
                height = bounds.height(),
                leftInset = insets.left,
                topInset = insets.top,
                rightInset = insets.right,
                bottomInset = insets.bottom,
                rotation = rotation,
            )
        }
    }

    companion object {
        private const val TAG = "ZoomAccessibilitySvc"
        private const val SCALE_SYNC_TOLERANCE = 0.02f
        private const val ANIMATED_SYNC_GUARD_MS = 600L
        private const val INSTANT_SYNC_GUARD_MS = 180L
        private const val DISPLAY_CHANGE_RECHECK_DELAY_MS = 100L
    }
}
