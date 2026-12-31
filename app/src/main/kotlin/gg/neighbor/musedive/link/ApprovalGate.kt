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

    suspend fun ask(reason: String): Boolean {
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
