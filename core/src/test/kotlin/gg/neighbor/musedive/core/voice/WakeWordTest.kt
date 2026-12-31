// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WakeWordTest {
    private val phrase = "hey muse"

    @Test fun exactPhrase() {
        assertEquals("", WakeWord.match(phrase, "Hey Muse")?.rest)
        assertEquals("", WakeWord.match(phrase, "hey muse.")?.rest)
    }

    @Test fun keepsTheCommandAfterThePhrase() {
        assertEquals("open the clock", WakeWord.match(phrase, "Hey Muse, open the clock")?.rest)
        assertEquals("whats the weather", WakeWord.match(phrase, "hey muse what's the weather")?.rest)
    }

    @Test fun phraseInTheMiddleOfASentence() {
        assertEquals("what time is it", WakeWord.match(phrase, "Ok hey Muse what time is it")?.rest)
    }

    @Test fun oneMisheardLetterInTheName() {
        assertEquals("call mom", WakeWord.match(phrase, "Hey Mouse call mom")?.rest)
        assertEquals("", WakeWord.match(phrase, "hey mouse")?.rest)
        // Two edits away is another word, not the name.
        assertNull(WakeWord.match(phrase, "hey moose"))
        // "hey" itself must be exact.
        assertNull(WakeWord.match(phrase, "they muse"))
    }

    @Test fun phraseMustNotBePartOfAnotherWord() {
        assertNull(WakeWord.match(phrase, "they mused"))
        assertNull(WakeWord.match(phrase, "hey musette"))
    }

    @Test fun silenceAndOtherSpeech() {
        assertNull(WakeWord.match(phrase, ""))
        assertNull(WakeWord.match(phrase, "   "))
        assertNull(WakeWord.match(phrase, "open the clock"))
        assertNull(WakeWord.match("", "hey muse"))
    }

    @Test fun phraseWrittenWithoutSpaces() {
        // Japanese has no spaces between words: the phrase is found as a substring and the rest follows it.
        assertTrue(WakeWord.heard("ヘイミューズ", "ヘイミューズ時計を開いて"))
        assertFalse(WakeWord.heard("ヘイミューズ", "時計を開いて"))
        assertEquals("時計を開いて", WakeWord.match("ヘイミューズ", "ヘイミューズ、時計を開いて")?.rest)
    }

    @Test fun strictMatchRejectsNearMisses() {
        assertNull(WakeWord.match(phrase, "Hey Mouse", tolerant = false))
        assertEquals("", WakeWord.match(phrase, "hey muse", tolerant = false)?.rest)
    }

    @Test fun phraseOfOneWord() {
        assertEquals("", WakeWord.match("muse", "Muse!")?.rest)
        assertEquals("open the clock", WakeWord.match("muse", "muse open the clock")?.rest)
    }
}
