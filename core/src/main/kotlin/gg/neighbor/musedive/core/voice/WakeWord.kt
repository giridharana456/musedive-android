// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.voice

/**
 * Finds the wake phrase in what speech recognition heard, and hands back whatever was said after it
 * ("Hey Muse, open the clock" → "open the clock"). The phrase may be shouted mid-sentence, in any case, or
 * written without spaces (Japanese), and one misheard letter in a longer word is tolerated — whispered or
 * noisy speech recognition rarely spells a name exactly. Inspired by the wake-word and turn-detection layers
 * of the open-source voice agents Pipecat, LiveKit Agents and Bolna; the code is original.
 */
object WakeWord {
    /** [rest] is what followed the phrase, empty when the owner only said the phrase. */
    data class Hit(val rest: String)

    fun match(phrase: String, heard: String, tolerant: Boolean = true): Hit? {
        val wanted = clean(phrase).lowercase()
        if (wanted.isEmpty()) return null
        val speech = clean(heard)
        if (speech.isEmpty()) return null
        val lower = speech.lowercase()
        // Languages written without spaces have no word edges to check: the phrase is a plain substring.
        val spaced = wanted.contains(' ')
        val at = lower.indexOf(wanted)
        if (at >= 0 && (!spaced || opensWord(speech, at))) {
            val end = at + wanted.length
            if (!spaced || end == speech.length || speech[end] == ' ') return Hit(speech.substring(end).trim())
        }
        if (!tolerant) return null
        val phraseWords = wanted.split(' ')
        val words = speech.split(' ')
        if (phraseWords.size > words.size) return null
        for (start in 0..words.size - phraseWords.size) {
            if (phraseWords.indices.all { near(phraseWords[it], words[start + it].lowercase()) }) {
                return Hit(words.drop(start + phraseWords.size).joinToString(" "))
            }
        }
        return null
    }

    /** True when the phrase was heard at all, whatever came with it. */
    fun heard(phrase: String, speech: String): Boolean = match(phrase, speech) != null

    /** Letters, digits, spaces; punctuation and stray symbols become word breaks. */
    private fun clean(text: String): String = buildString {
        var space = true
        for (ch in text) {
            val keep = ch.isLetterOrDigit()
            if (keep) {
                append(ch)
                space = false
            } else if (ch == '\'' || ch == '’') {
                // "what's" stays one word; a leading or trailing apostrophe would only add noise.
            } else if (!space) {
                append(' ')
                space = true
            }
        }
        while (isNotEmpty() && last() == ' ') setLength(length - 1)
    }.trim()

    /** The phrase must start a word: "hey muse" must not match inside "they mused". */
    private fun opensWord(speech: String, at: Int): Boolean = at == 0 || speech[at - 1] == ' '

    /**
     * Equal, or one edit apart when the words start alike: "muse" may be heard as "mouse", "nix" as "nixx",
     * but "hey" never matches "they" and "muse" never matches "fuse".
     */
    private fun near(wanted: String, got: String): Boolean {
        if (wanted == got) return true
        // One edit is tolerated only when the words start alike: "muse" heard as "mouse" yes, as "fuse" no;
        // short names ("nix") still get their doubled or lost last letter ("nixx", "ni") forgiven.
        if (wanted.length < 3 || got.length < 3) return false
        if (wanted.first() != got.first()) return false
        if (kotlin.math.abs(wanted.length - got.length) > 1) return false
        return distance(wanted, got) <= 1
    }

    /** Levenshtein distance, only ever asked whether it is 1 or less. */
    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}
