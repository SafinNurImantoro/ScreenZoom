package com.safin.screenzoom.service

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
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

    @Test
    fun `emits and collects all ServiceCommand values in FIFO order`(): Unit = runBlocking {
        val expected = listOf(
            ServiceCommand.SHOW_BUBBLE,
            ServiceCommand.HIDE_BUBBLE,
            ServiceCommand.TOGGLE_BUBBLE,
            ServiceCommand.STOP_OVERLAY,
        )
        val received = mutableListOf<ServiceCommand>()

        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            ServiceBus.commands.take(expected.size).collect { received.add(it) }
        }

        expected.forEach { ServiceBus.sendCommand(it) }
        withTimeout(2_000) { collector.join() }

        assertEquals(expected, received)
    }

    @Test
    fun `extra buffer capacity handles 16 burst commands without dropping`(): Unit = runBlocking {
        val commands = ServiceCommand.entries
        val burst = List(16) { index -> commands[index % commands.size] }
        val received = mutableListOf<ServiceCommand>()

        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            ServiceBus.commands.take(burst.size).collect { received.add(it) }
        }

        burst.forEach { ServiceBus.sendCommand(it) }
        withTimeout(2_000) { collector.join() }

        assertEquals(burst, received)
    }

    @Test
    fun `commands flow does not replay commands emitted before collector subscribes`(): Unit = runBlocking {
        ServiceBus.sendCommand(ServiceCommand.SHOW_BUBBLE)
        ServiceBus.sendCommand(ServiceCommand.HIDE_BUBBLE)

        val received = mutableListOf<ServiceCommand>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            ServiceBus.commands.take(1).collect { received.add(it) }
        }

        ServiceBus.sendCommand(ServiceCommand.STOP_OVERLAY)
        withTimeout(2_000) { collector.join() }

        assertEquals(listOf(ServiceCommand.STOP_OVERLAY), received)
    }

    @Test
    fun `rapid toggle sequences across all state flags remain independent and observable`(): Unit = runBlocking {
        val observedOverlay = mutableListOf<Boolean>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            ServiceBus.isOverlayRunning.take(5).collect { observedOverlay.add(it) }
        }

        for (step in 1..4) {
            ServiceBus.setOverlayRunning(step % 2 == 1)
            yield()
        }
        withTimeout(2_000) { collector.join() }
        assertEquals(listOf(false, true, false, true, false), observedOverlay)

        for (i in 0 until 25) {
            val acc = i % 2 == 0
            val overlay = i % 3 == 0
            val desired = i % 5 == 0
            val visible = i % 7 == 0

            ServiceBus.setAccessibilityConnected(acc)
            ServiceBus.setOverlayRunning(overlay)
            ServiceBus.setBubbleDesired(desired)
            ServiceBus.setBubbleVisible(visible)

            assertEquals(acc, ServiceBus.isAccessibilityConnected.value)
            assertEquals(overlay, ServiceBus.isOverlayRunning.value)
            assertEquals(desired, ServiceBus.isBubbleDesired.value)
            assertEquals(visible, ServiceBus.isBubbleVisible.value)
        }
    }
}
