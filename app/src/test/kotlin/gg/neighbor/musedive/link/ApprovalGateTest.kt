package gg.neighbor.musedive.link

import gg.neighbor.musedive.AppStatus
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalGateTest {
    @Test fun allowAllTrustsUntilReset() = runBlocking {
        val status = AppStatus()
        val gate = ApprovalGate(status)
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.ask("Tap Pay") }
        assertNotNull(status.approval.value)
        gate.answerAll()
        assertTrue(first.await())
        assertNull(status.approval.value)
        // Further guarded actions run without asking.
        assertTrue(gate.ask("Tap Delete"))
        assertNull(status.approval.value)
        // A stop or pause forgets the task-wide allow.
        gate.resetTask()
        val again = async(start = CoroutineStart.UNDISPATCHED) { gate.ask("Tap Buy") }
        assertNotNull(status.approval.value)
        gate.answer(false)
        assertFalse(again.await())
    }

    @Test fun denyDoesNotTrust() = runBlocking {
        val status = AppStatus()
        val gate = ApprovalGate(status)
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.ask("Tap Pay") }
        gate.answer(false)
        assertFalse(first.await())
        val second = async(start = CoroutineStart.UNDISPATCHED) { gate.ask("Tap Pay") }
        assertNotNull(status.approval.value)
        gate.answer(true)
        assertTrue(second.await())
    }
}
