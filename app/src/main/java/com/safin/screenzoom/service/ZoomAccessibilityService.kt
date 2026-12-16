package com.safin.screenzoom.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ZoomAccessibilityService : AccessibilityService() {

    private var serviceScope: CoroutineScope? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope = scope

        ServiceBus.setAccessibilityConnected(true)
        Log.d(TAG, "ZoomAccessibilityService connected")

        scope.launch {
            ServiceBus.commands.collect { command ->
                handleCommand(command)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: ScreenZoom does not read or inspect screen content.
    }

    override fun onInterrupt() {
        Log.d(TAG, "ZoomAccessibilityService interrupted")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun handleCommand(command: ServiceCommand) {
        when (command) {
            ServiceCommand.SHOW_BUBBLE -> {
                ServiceBus.setBubbleVisible(true)
                Log.d(TAG, "Command received: SHOW_BUBBLE (M1 stub)")
            }
            ServiceCommand.HIDE_BUBBLE -> {
                ServiceBus.setBubbleVisible(false)
                Log.d(TAG, "Command received: HIDE_BUBBLE (M1 stub)")
            }
            ServiceCommand.TOGGLE_BUBBLE -> {
                val nextVisible = !ServiceBus.isBubbleVisible.value
                ServiceBus.setBubbleVisible(nextVisible)
                Log.d(TAG, "Command received: TOGGLE_BUBBLE -> visible=$nextVisible (M1 stub)")
            }
            ServiceCommand.STOP_OVERLAY -> {
                ServiceBus.setBubbleVisible(false)
                ServiceBus.setOverlayRunning(false)
                Log.d(TAG, "Command received: STOP_OVERLAY (M1 stub)")
            }
        }
    }

    private fun cleanup() {
        val wasRunning = ServiceBus.isOverlayRunning.value
        serviceScope?.cancel()
        serviceScope = null
        ServiceBus.setAccessibilityConnected(false)
        ServiceBus.setOverlayRunning(false)
        ServiceBus.setBubbleVisible(false)
        if (wasRunning) {
            KeepAliveService.stop(this)
        }
    }

    companion object {
        private const val TAG = "ZoomAccessibilitySvc"
    }
}
