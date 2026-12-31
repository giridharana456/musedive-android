// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import gg.neighbor.musedive.core.voice.WakeWord
import java.util.Locale

/**
 * Listens for the wake phrase while the link holds the microphone, using the phone's own speech recognition
 * (no model download). Every result is checked by [WakeWord]; a hit calls [onWake] and the listener sleeps
 * until the link is idle again. Speech recognition ends a listen after a few seconds of silence or one result,
 * so the listener starts it again in a loop — that costs battery, which is why the owner turns it on.
 */
class WakeListener(
    private val context: Context,
    private val phrase: () -> String,
    private val onWake: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wanted = false
    private var listening = false
    private var restartScheduled = false

    /** Listen ([on] true) or sleep. Safe to call from any thread; does nothing when already in that state. */
    fun setListening(on: Boolean) = main.post {
        if (wanted == on) return@post
        wanted = on
        if (on) begin() else finish()
    }

    fun close() = main.post {
        wanted = false
        finish()
    }

    private fun begin() {
        if (listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            wanted = false
            return
        }
        val created = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (created == null) {
            wanted = false
            return
        }
        recognizer = created
        created.setRecognitionListener(listener)
        listening = true
        start()
    }

    private fun finish() {
        listening = false
        restartScheduled = false
        main.removeCallbacksAndMessages(null)
        val current = recognizer
        recognizer = null
        if (current != null) runCatching {
            current.cancel()
            current.destroy()
        }
    }

    private fun start() {
        val current = recognizer ?: return
        if (!listening || !wanted) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        if (runCatching { current.startListening(intent) }.isFailure) restart(REBUILD_MS, rebuild = true)
    }

    private fun restart(delayMs: Long, rebuild: Boolean = false) {
        if (restartScheduled || !listening || !wanted) return
        restartScheduled = true
        main.postDelayed({
            restartScheduled = false
            if (!listening || !wanted) return@postDelayed
            if (rebuild) {
                val old = recognizer
                recognizer = null
                listening = false
                if (old != null) runCatching {
                    old.cancel()
                    old.destroy()
                }
                begin()
            } else {
                start()
            }
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onResults(results: Bundle?) {
            if (!listening || !wanted) return
            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val hit = heard.any { WakeWord.heard(phrase(), it) }
            if (hit) {
                // Sleep until the turn that this starts is over: the link calls setListening(true) again.
                wanted = false
                finish()
                onWake()
            } else {
                restart(NO_MATCH_MS)
            }
        }

        override fun onError(error: Int) {
            if (!listening || !wanted) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    wanted = false
                    finish()
                }
                SpeechRecognizer.ERROR_CLIENT -> restart(REBUILD_MS, rebuild = true)
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restart(BUSY_MS, rebuild = true)
                else -> restart(RETRY_MS)
            }
        }
    }

    private companion object {
        /** After "no match" or a result without the phrase: straight back to listening. */
        const val NO_MATCH_MS = 120L
        /** Engine or network hiccup: give it a moment before asking again. */
        const val RETRY_MS = 400L
        /** The engine is still busy with the last listen; give it longer, with a fresh recognizer. */
        const val BUSY_MS = 900L
        /** A recognizer that reported a client error has to be thrown away and made again. */
        const val REBUILD_MS = 60L
    }
}
