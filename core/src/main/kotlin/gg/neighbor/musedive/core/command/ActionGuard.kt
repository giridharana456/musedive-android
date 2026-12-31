// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.command

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A word-based safety gate for taps and text, shaped like the gate in mobile-agent (allow / confirm) and
 * Open-AutoGLM's sensitive-action confirmation: a tap whose label or a text that would be typed mentions money,
 * deletion or an order is not carried out until the owner says yes. Only the label or the text itself is checked;
 * nothing else on the screen is read, and nothing about it is stored.
 */
class ActionGuard(val enabled: Boolean, val words: List<String> = DEFAULT_WORDS) {
    sealed interface Verdict {
        data object Allow : Verdict
        /** The action waits for the owner; [reason] says what matched, for the dialog on screen. */
        data class Confirm(val reason: String) : Verdict
    }

    fun check(command: String, params: JsonObject): Verdict {
        if (!enabled) return Verdict.Allow
        val subject: String
        val field: String?
        when (command) {
            "phone.tap" -> { subject = "Tap"; field = params.text("label") }
            "phone.type" -> { subject = "Type"; field = params.text("text") }
            else -> return Verdict.Allow
        }
        if (field == null) return Verdict.Allow
        val lower = field.lowercase()
        val hit = words.firstOrNull { it.isNotBlank() && lower.contains(it.trim().lowercase()) } ?: return Verdict.Allow
        return Verdict.Confirm("$subject \"$field\" (matches \"$hit\")")
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    companion object {
        /** Words that usually come with money leaving, an order placed or data deleted. Editable in Details. */
        val DEFAULT_WORDS: List<String> = listOf(
            "pay", "buy", "order", "checkout", "transfer", "delete", "erase", "uninstall", "send money",
            "confirm payment", "支払", "購入", "送金", "削除", "決済", "भुगतान", "खरीद", "हटाएँ",
        )

        /** Off: every command runs as before. */
        val OFF = ActionGuard(false, emptyList())

        /** Parses the comma (or 、 / ; / newline) separated list typed in Details. */
        fun parseWords(raw: String): List<String> =
            raw.split(',', '、', '，', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
}
