// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.command

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive

class ActionGuardTest {
    private fun params(vararg pairs: Pair<String, String>) =
        JsonObject(pairs.associate { (k, v) -> k to JsonPrimitive(v) })

    @Test
    fun offAllowsEveryTap() {
        val guard = ActionGuard(false, listOf("pay"))
        assertTrue(guard.check("phone.tap", params("label" to "Pay now")) is ActionGuard.Verdict.Allow)
    }

    @Test
    fun guardedWordInTapLabelAsksTheOwner() {
        val guard = ActionGuard(true, listOf("pay", "delete"))
        val verdict = guard.check("phone.tap", params("label" to "Pay now"))
        assertTrue(verdict is ActionGuard.Verdict.Confirm)
        assertTrue((verdict as ActionGuard.Verdict.Confirm).reason.contains("Pay now"))
        assertTrue(guard.check("phone.tap", params("label" to "Settings")) is ActionGuard.Verdict.Allow)
    }

    @Test
    fun guardedWordInTypedTextAsksTheOwner() {
        val guard = ActionGuard(true, listOf("delete"))
        assertTrue(guard.check("phone.type", params("text" to "Delete everything")) is ActionGuard.Verdict.Confirm)
        assertTrue(guard.check("phone.type", params("text" to "hello")) is ActionGuard.Verdict.Allow)
    }

    @Test
    fun otherCommandsAndMissingFieldsAreAllowed() {
        val guard = ActionGuard(true, listOf("pay"))
        assertTrue(guard.check("phone.back", params()) is ActionGuard.Verdict.Allow)
        assertTrue(guard.check("phone.tap", params("x" to "100")) is ActionGuard.Verdict.Allow)
        assertTrue(guard.check("phone.swipe", params("direction" to "pay")) is ActionGuard.Verdict.Allow)
    }

    @Test
    fun wordsParseAndCaseIsIgnored() {
        assertEquals(listOf("pay", "buy", "删除"), ActionGuard.parseWords(" pay , buy；删除, , buy".replace("；", "、")))
        assertEquals(listOf("PAY"), ActionGuard.parseWords("PAY"))
    }

    @Test
    fun dispatcherRefusesWithoutApprovalAndRunsWithIt() = runTest {
        val clock = FakeClock()
        val phone = FakePhone(clock)
        var asked = ""
        var allow = false
        val dispatcher = PhoneDispatcher(phone, clock, owner = { OwnerPolicy() },
            guard = { ActionGuard(true, listOf("pay", "delete")) }, approve = { reason -> asked = reason; allow })
        phone.show("Pay now" to (200.0 to 500.0))
        val denied = dispatcher.handle("phone.tap", params("label" to "Pay now"))
        assertEquals(false, denied["ok"]!!.jsonPrimitive.boolean)
        assertEquals("not approved by the owner", denied["error"]!!.jsonPrimitive.content)
        assertTrue(asked.contains("Pay now"))
        allow = true
        val allowed = dispatcher.handle("phone.tap", params("label" to "Pay now"))
        assertEquals(true, allowed["ok"]!!.jsonPrimitive.boolean, allowed.toString())
    }
}
