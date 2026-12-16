package com.safin.screenzoom.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ServiceBusTest {

    @Before
    fun resetState() {
        ServiceBus.setAccessibilityConnected(false)
        ServiceBus.setOverlayRunning(false)
        ServiceBus.setBubbleVisible(false)
    }

    @Test
    fun `updates accessibility, overlay, and bubble state flags cleanly`() {
        assertFalse(ServiceBus.isAccessibilityConnected.value)
        assertFalse(ServiceBus.isOverlayRunning.value)
        assertFalse(ServiceBus.isBubbleVisible.value)

        ServiceBus.setAccessibilityConnected(true)
        ServiceBus.setOverlayRunning(true)
        ServiceBus.setBubbleVisible(true)

        assertTrue(ServiceBus.isAccessibilityConnected.value)
        assertTrue(ServiceBus.isOverlayRunning.value)
        assertTrue(ServiceBus.isBubbleVisible.value)

        ServiceBus.setBubbleVisible(false)
        assertFalse(ServiceBus.isBubbleVisible.value)
        assertTrue(ServiceBus.isOverlayRunning.value)
    }

    @Test
    fun `sendCommand does not throw even without active collectors`() {
        ServiceBus.sendCommand(ServiceCommand.SHOW_BUBBLE)
        ServiceBus.sendCommand(ServiceCommand.HIDE_BUBBLE)
        ServiceBus.sendCommand(ServiceCommand.TOGGLE_BUBBLE)
        ServiceBus.sendCommand(ServiceCommand.STOP_OVERLAY)
        assertEquals(4, ServiceCommand.entries.size)
    }
}
