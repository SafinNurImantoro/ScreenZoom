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
        ServiceBus.setBubbleDesired(false)
        ServiceBus.setBubbleVisible(false)
    }

    @Test
    fun `updates accessibility, overlay, and bubble state flags cleanly`() {
        assertFalse(ServiceBus.isAccessibilityConnected.value)
        assertFalse(ServiceBus.isOverlayRunning.value)
        assertFalse(ServiceBus.isBubbleDesired.value)
        assertFalse(ServiceBus.isBubbleVisible.value)

        ServiceBus.setAccessibilityConnected(true)
        ServiceBus.setOverlayRunning(true)
        ServiceBus.setBubbleDesired(true)
        ServiceBus.setBubbleVisible(true)

        assertTrue(ServiceBus.isAccessibilityConnected.value)
        assertTrue(ServiceBus.isOverlayRunning.value)
        assertTrue(ServiceBus.isBubbleDesired.value)
        assertTrue(ServiceBus.isBubbleVisible.value)

        ServiceBus.setBubbleVisible(false)
        assertFalse(ServiceBus.isBubbleVisible.value)
        assertTrue(ServiceBus.isBubbleDesired.value)
        assertTrue(ServiceBus.isOverlayRunning.value)
    }

    @Test
    fun `bubble desired state transitions independently from actual visibility`() {
        // Overlay starts before accessibility connects or while showBubble fails:
        // desired is true, but actual visibility remains false.
        ServiceBus.setOverlayRunning(true)
        ServiceBus.setBubbleDesired(true)
        assertTrue(ServiceBus.isBubbleDesired.value)
        assertFalse(ServiceBus.isBubbleVisible.value)

        // Accessibility connects and successfully shows the bubble.
        ServiceBus.setAccessibilityConnected(true)
        ServiceBus.setBubbleVisible(true)
        assertTrue(ServiceBus.isBubbleDesired.value)
        assertTrue(ServiceBus.isBubbleVisible.value)

        // User requests hide: desired flips to false before actual hide reports false.
        ServiceBus.setBubbleDesired(false)
        assertFalse(ServiceBus.isBubbleDesired.value)
        assertTrue(ServiceBus.isBubbleVisible.value)

        // Overlay confirms hide.
        ServiceBus.setBubbleVisible(false)
        assertFalse(ServiceBus.isBubbleDesired.value)
        assertFalse(ServiceBus.isBubbleVisible.value)

        // User requests show again, but showBubble fails: desired stays true while visible stays false.
        ServiceBus.setBubbleDesired(true)
        ServiceBus.setBubbleVisible(false)
        assertTrue(ServiceBus.isBubbleDesired.value)
        assertFalse(ServiceBus.isBubbleVisible.value)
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
