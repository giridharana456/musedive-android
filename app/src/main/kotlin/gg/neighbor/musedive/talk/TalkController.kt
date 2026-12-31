// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import gg.neighbor.musedive.R
import gg.neighbor.musedive.core.cue.TalkPhase
import gg.neighbor.musedive.core.cue.TalkPress
import gg.neighbor.musedive.core.link.GadgetSession
import gg.neighbor.musedive.core.link.VoiceTurn
import gg.neighbor.musedive.cue.Tones
import gg.neighbor.musedive.museDive
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A spoken turn with Muse, started by any talk trigger: listen, send the note over the gadget's own session, speak
 * the replies (DESIGN.md 8.3). A press while Muse answers starts a new turn; Muse's work on the phone goes on.
 */
class TalkController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val session: () -> GadgetSession?,
    private val nodeId: () -> String?,
    private val onReply: (String) -> Unit,
    private val speechRate: () -> Float = { 1f },
    private val handsFree: () -> Boolean = { false },
) {
    private val status = context.museDive.status
    private val recorder = VoiceRecorder(context)
    private val speaker = ReplySpeaker(context, speechRate)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val listenFocus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build())
        .build()
    private val turns = AtomicInteger(0)
    private var turn: Job? = null
    private var lastReply: String? = null

    init {
        scope.launch { speaker.speaking.collect { status.speaking.value = it } }
    }

    /** Read the last reply aloud again. */
    fun replay() {
        val text = lastReply ?: return
        scope.launch { speaker.speak(text) }
    }

    /** Stop reading aloud only; Muse keeps working. */
    fun stopSpeech() {
        speaker.stop()
    }

    fun press() {
        when (TalkPress.action(status.talk.value)) {
            TalkPress.Action.SEND_NOW -> recorder.finishNow()
            TalkPress.Action.START_LISTENING, TalkPress.Action.NEW_TURN -> startTurn()
        }
    }

    fun shutdown() {
        turn?.cancel()
        speaker.shutdown()
    }

    private fun startTurn() {
        speaker.stop()
        turn?.cancel()
        val id = turns.incrementAndGet()
        turn = scope.launch {
            var answered = false
            try {
                answered = runTurn(id)
            } finally {
                audio.abandonAudioFocusRequest(listenFocus)
                if (turns.get() == id) status.talk.value = TalkPhase.IDLE
            }
            // Hands-free: after an answer, listen again without a press. A quiet room ends the conversation.
            if (answered && handsFree() && turns.get() == id) {
                delay(FOLLOW_UP_MS)
                if (turns.get() == id && handsFree()) startTurn()
            }
        }
    }

    private suspend fun runTurn(id: Int): Boolean {
        status.talk.value = TalkPhase.PREPARING
        if (!recorder.permitted()) {
            tell(R.string.talk_no_mic)
            return false
        }
        val live = withTimeoutOrNull(CONNECT_WAIT_MS) {
            while (session()?.isRegistered != true) delay(POLL_MS)
            session()
        }
        val node = nodeId()
        if (live == null || node == null) {
            tell(R.string.talk_not_connected)
            return false
        }
        val chat = context.museDive.prefs.voiceChat() ?: run {
            tell(R.string.talk_failed)
            return false
        }
        audio.requestAudioFocus(listenFocus)
        Tones.listen()
        status.talk.value = TalkPhase.LISTENING
        val note = recorder.record() ?: run {
            tell(R.string.talk_no_mic)
            return false
        }
        audio.abandonAudioFocusRequest(listenFocus)
        if (!note.heardSpeech) {
            tell(R.string.talk_nothing_heard)
            return false
        }
        status.talk.value = TalkPhase.SENDING
        status.heard.value = ""
        val outcome = VoiceTurn(
            session = live,
            onHeard = { heard ->
                status.heard.value = heard
                if (turns.get() == id && status.talk.value == TalkPhase.SENDING) status.talk.value = TalkPhase.THINKING
            },
            onReply = { text ->
                status.reply.value = text
                lastReply = text
                context.museDive.prefs.lastReply = text
                gg.neighbor.musedive.ui.MuseWidgetProvider.refresh(context)
                onReply(text)
                if (turns.get() == id) status.talk.value = TalkPhase.ANSWERING
                scope.launch { speaker.speak(text) }
            },
        ).run(chat, node, note.pcm)
        if (outcome is VoiceTurn.Outcome.Failed) {
            tell(R.string.talk_failed)
            return false
        }
        // Let the last reply be heard to the end before the turn is over.
        delay(SPEECH_START_MS)
        speaker.speaking.first { !it }
        return true
    }

    private fun tell(message: Int) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        /** A press right after Start may come before the link is up. */
        const val CONNECT_WAIT_MS = 10_000L
        const val POLL_MS = 200L
        /** Text-to-speech takes a moment to report that it started speaking. */
        const val SPEECH_START_MS = 500L
        /** A breath between Muse's answer and the next listen in hands-free mode. */
        const val FOLLOW_UP_MS = 350L
    }
}
