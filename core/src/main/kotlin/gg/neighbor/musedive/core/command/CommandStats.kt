// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.command

/**
 * A small usage ledger for the last commands shown in Details — the idea of RikkaHub Agent Pure's usage
 * statistics, kept to what the trace already holds: names, outcomes and times. No screen text, typed text or app
 * names are counted or stored.
 */
object CommandStats {
    data class Summary(val total: Int, val ok: Int, val failed: Int, val avgMs: Long, val top: String?, val topCount: Int)

    fun of(entries: List<CommandTrace.Entry>): Summary {
        if (entries.isEmpty()) return Summary(0, 0, 0, 0, null, 0)
        val ok = entries.count { it.ok }
        val avg = entries.sumOf { it.durationMs } / entries.size
        val top = entries.groupingBy { it.command }.eachCount().maxByOrNull { it.value }
        return Summary(entries.size, ok, entries.size - ok, avg, top?.key, top?.value ?: 0)
    }
}
