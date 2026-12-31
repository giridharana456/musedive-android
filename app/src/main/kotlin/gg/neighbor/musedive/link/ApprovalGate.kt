// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.link

import gg.neighbor.musedive.AppStatus
import gg.neighbor.musedive.Approval
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Asks the owner on the app screen before a guarded command runs (ActionGuard). One question at a time; a newer
 * question cancels the older one, a pause or a disconnect cancels it too, and no answer within [TIMEOUT_MS]
 * counts as no. The reason stays in memory only for the dialog.
 */
class ApprovalGate(private val status: AppStatus) {
    private class Pending(val id: Int, val summary: String) {
        val answer = CompletableDeferred<Boolean>()
    }

    private val ids = AtomicInteger(0)
    private val lock = Any()
    private var waiting: Pending? = null
    private var trusted = false

    suspend fun ask(reason: String): Boolean {
        synchronized(lock) { if (trusted) return true }
        val pending = Pending(ids.incrementAndGet(), reason)
        synchronized(lock) {
            waiting?.answer?.complete(false)
            waiting = pending
            status.approval.value = Approval(pending.id, pending.summary)
        }
        val result = withTimeoutOrNull(TIMEOUT_MS) { pending.answer.await() } ?: false
        synchronized(lock) { if (waiting === pending) clear() }
        return result
    }

    /** The owner tapped Allow or Deny. */
    fun answer(allow: Boolean) {
        val pending = synchronized(lock) {
            val p = waiting ?: return
            clear()
            p
        }
        pending.answer.complete(allow)
    }

    /**
     * The owner chose "Allow all this task": guarded actions run without asking until the task is stopped,
     * paused, locked or the link is gone (Mika's allow-until-task-end).
     */
    fun answerAll() {
        val pending = synchronized(lock) {
            trusted = true
            val p = waiting
            clear()
            p
        }
        pending?.answer?.complete(true)
    }

    /** A new task (or a stop, pause or lock) forgets the task-wide allow. */
    fun resetTask() {
        synchronized(lock) { trusted = false }
    }

    /** Paused, stopped, disconnected or quit: no guarded action waits any longer. */
    fun cancel() {
        val pending = synchronized(lock) {
            val p = waiting
            clear()
            p
        }
        pending?.answer?.complete(false)
    }

    private fun clear() {
        waiting = null
        status.approval.value = null
    }

    companion object {
        const val TIMEOUT_MS = 45_000L
    }
}
