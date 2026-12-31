// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.command

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CommandStatsTest {
    private fun entry(command: String, ok: Boolean, ms: Long) =
        CommandTrace.Entry(command, ok, if (ok) "ok" else "failed", ms, 0)

    @Test
    fun emptyTraceHasNoSummary() {
        val s = CommandStats.of(emptyList())
        assertEquals(CommandStats.Summary(0, 0, 0, 0, null, 0), s)
    }

    @Test
    fun countsOutcomesAverageTimeAndTheMostUsedCommand() {
        val s = CommandStats.of(listOf(
            entry("phone.tap", true, 100),
            entry("phone.tap", false, 300),
            entry("phone.screen", true, 200),
        ))
        assertEquals(3, s.total)
        assertEquals(2, s.ok)
        assertEquals(1, s.failed)
        assertEquals(200L, s.avgMs)
        assertEquals("phone.tap", s.top)
        assertEquals(2, s.topCount)
    }

    @Test
    fun singleEntryIsItsOwnTop() {
        val s = CommandStats.of(listOf(entry("phone.back", true, 50)))
        assertEquals("phone.back", s.top)
        assertEquals(1, s.topCount)
        assertNull(CommandStats.of(emptyList()).top)
    }
}
