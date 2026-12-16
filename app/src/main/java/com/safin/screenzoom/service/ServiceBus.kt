package com.safin.screenzoom.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ServiceCommand {
    SHOW_BUBBLE,
    HIDE_BUBBLE,
    TOGGLE_BUBBLE,
    STOP_OVERLAY,
}

object ServiceBus {

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _isOverlayRunning = MutableStateFlow(false)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    private val _isBubbleDesired = MutableStateFlow(false)
    val isBubbleDesired: StateFlow<Boolean> = _isBubbleDesired.asStateFlow()

    private val _isBubbleVisible = MutableStateFlow(false)
    val isBubbleVisible: StateFlow<Boolean> = _isBubbleVisible.asStateFlow()

    private val _commands = MutableSharedFlow<ServiceCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<ServiceCommand> = _commands.asSharedFlow()

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setOverlayRunning(running: Boolean) {
        _isOverlayRunning.value = running
    }

    fun setBubbleDesired(desired: Boolean) {
        _isBubbleDesired.value = desired
    }

    fun setBubbleVisible(visible: Boolean) {
        _isBubbleVisible.value = visible
    }

    fun sendCommand(command: ServiceCommand) {
        _commands.tryEmit(command)
    }
}
