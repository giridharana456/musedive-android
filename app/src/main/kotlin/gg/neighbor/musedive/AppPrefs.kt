// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive

import android.content.Context
import java.util.UUID
import gg.neighbor.musedive.core.command.ActionGuard
import gg.neighbor.musedive.core.command.OwnerPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The owner's choices. Nothing secret lives here (pairing tokens are in [gg.neighbor.musedive.link.PairingStore]). */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var setupStep: String?
        get() = prefs.getString("setup_step", null)
        set(value) = prefs.edit().putString("setup_step", value).apply()

    // Persist before sending the first note so a process restart cannot split the conversation.
    @Synchronized
    fun voiceChat(): UUID? {
        val key = "voice_side_chat"
        val saved = prefs.getString(key, null)
        if (saved != null) return runCatching { UUID.fromString(saved) }.getOrNull()
            ?.takeIf { it.version() == 4 && it.variant() == 2 && it.toString() == saved }
        val id = UUID.randomUUID()
        return id.takeIf { prefs.edit().putString(key, id.toString()).commit() }
    }

    private val resident = MutableStateFlow(prefs.getBoolean("resident", true))
    val showAvatar = resident.asStateFlow()

    fun setAvatar(value: Boolean) {
        prefs.edit().putBoolean("resident", value).apply()
        resident.value = value
    }

    private val captionsOn = MutableStateFlow(prefs.getBoolean(CAPTIONS, true))
    /** Show what Muse said as captions under the display. */
    val captions: StateFlow<Boolean> = captionsOn.asStateFlow()

    fun setCaptions(value: Boolean) {
        prefs.edit().putBoolean(CAPTIONS, value).apply()
        captionsOn.value = value
    }

    private val violetOn = MutableStateFlow(prefs.getString(THEME, THEME_PAPER) == THEME_VIOLET)
    /** Violet (Nix) palette instead of the paper palette. */
    val violet: StateFlow<Boolean> = violetOn.asStateFlow()

    fun setViolet(value: Boolean) {
        prefs.edit().putString(THEME, if (value) THEME_VIOLET else THEME_PAPER).apply()
        violetOn.value = value
    }

    var lastReply: String?
        get() = prefs.getString(LAST_REPLY, null)
        set(value) {
            prefs.edit().putString(LAST_REPLY, value).apply()
        }

    private val avatarOn = MutableStateFlow(prefs.getString(AVATAR, AVATAR_ORB) ?: AVATAR_ORB)
    /** Which character the home display shows: "orb" (default), "nix" or "pixel" (native). */
    val avatar: StateFlow<String> = avatarOn.asStateFlow()

    fun setAvatarStyle(value: String) {
        val mode = if (value in setOf(AVATAR_ORB, AVATAR_ROBOT, AVATAR_NIX, AVATAR_PIXEL)) value else AVATAR_ORB
        prefs.edit().putString(AVATAR, mode).apply()
        avatarOn.value = mode
    }

    private val _policy = MutableStateFlow(
        OwnerPolicy(prefs.getBoolean(PAUSED, false), prefs.getStringSet(BLOCKED, emptySet()).orEmpty().toSet()),
    )
    val policy: StateFlow<OwnerPolicy> = _policy.asStateFlow()

    private val _agreed = MutableStateFlow(prefs.getBoolean(AGREED, false))
    /** The prominent disclosure was accepted; no accessibility step comes before it. */
    val agreed: StateFlow<Boolean> = _agreed.asStateFlow()

    /** The owner pressed Start and has not quit: the link comes back after a reboot. */
    var shouldRun: Boolean
        get() = prefs.getBoolean(SHOULD_RUN, false)
        set(value) = prefs.edit().putBoolean(SHOULD_RUN, value).apply()

    fun setPaused(paused: Boolean) {
        prefs.edit().putBoolean(PAUSED, paused).apply()
        _policy.value = _policy.value.copy(paused = paused)
    }

    fun setBlocked(packages: Set<String>) {
        prefs.edit().putStringSet(BLOCKED, packages).apply()
        _policy.value = _policy.value.copy(blockedPackages = packages)
    }

    fun setAgreed(agreed: Boolean) {
        prefs.edit().putBoolean(AGREED, agreed).apply()
        _agreed.value = agreed
    }

    private val wakeOn = MutableStateFlow(prefs.getBoolean(WAKE, false))
    /** Listen for the wake phrase while the link holds the microphone. */
    val wakeEnabled: StateFlow<Boolean> = wakeOn.asStateFlow()

    fun setWakeEnabled(value: Boolean) {
        prefs.edit().putBoolean(WAKE, value).apply()
        wakeOn.value = value
    }

    /** The phrase that starts a turn without a tap. */
    var wakePhrase: String
        get() = prefs.getString(WAKE_PHRASE, null)?.trim()?.ifEmpty { null } ?: DEFAULT_WAKE_PHRASE
        set(value) {
            prefs.edit().putString(WAKE_PHRASE, value.trim().ifEmpty { DEFAULT_WAKE_PHRASE }).apply()
        }

    private val handsFreeOn = MutableStateFlow(prefs.getBoolean(HANDS_FREE, false))
    /** After Muse answers, listen again without a press until the owner goes quiet. */
    val handsFree: StateFlow<Boolean> = handsFreeOn.asStateFlow()

    fun setHandsFree(value: Boolean) {
        prefs.edit().putBoolean(HANDS_FREE, value).apply()
        handsFreeOn.value = value
    }

    private val speechRateOn = MutableStateFlow(prefs.getFloat(SPEECH_RATE, 1f).coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE))
    /** How fast Muse's replies are read aloud (1 = the phone's normal speed). */
    val speechRate: StateFlow<Float> = speechRateOn.asStateFlow()

    fun setSpeechRate(value: Float) {
        val rate = value.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        prefs.edit().putFloat(SPEECH_RATE, rate).apply()
        speechRateOn.value = rate
    }

    private val guardOn = MutableStateFlow(prefs.getBoolean(GUARD, false))
    /** Ask the owner before a tap or typed text that names money, an order or a deletion (ActionGuard). */
    val guardEnabled: StateFlow<Boolean> = guardOn.asStateFlow()

    fun setGuardEnabled(value: Boolean) {
        prefs.edit().putBoolean(GUARD, value).apply()
        guardOn.value = value
    }

    /** Words that trigger the guard, comma separated (ActionGuard.parseWords reads them). */
    var guardWords: String
        get() = prefs.getString(GUARD_WORDS, null)?.ifBlank { null } ?: ActionGuard.DEFAULT_WORDS.joinToString(", ")
        set(value) = prefs.edit().putString(GUARD_WORDS, value).apply()

    private val chatBubbleOn = MutableStateFlow(prefs.getBoolean(BUBBLE, true))
    /** Show Muse's last exchange in a chat bubble floating over other apps (accessibility overlay). */
    val chatBubble: StateFlow<Boolean> = chatBubbleOn.asStateFlow()

    fun setChatBubble(value: Boolean) {
        prefs.edit().putBoolean(BUBBLE, value).apply()
        chatBubbleOn.value = value
    }

    private val stopOnLockOn = MutableStateFlow(prefs.getBoolean(STOP_LOCK, true))
    /** Locking the phone stops whatever Muse is doing on it (as phone agents like BigBirdUI do). */
    val stopOnLock: StateFlow<Boolean> = stopOnLockOn.asStateFlow()

    fun setStopOnLock(value: Boolean) {
        prefs.edit().putBoolean(STOP_LOCK, value).apply()
        stopOnLockOn.value = value
    }

    private companion object {
        const val STOP_LOCK = "stop_on_lock"
        const val BUBBLE = "chat_bubble"
        const val CAPTIONS = "captions"
        const val AVATAR = "avatar_style"
        const val AVATAR_ORB = "orb"
        const val AVATAR_ROBOT = "robot"
        const val AVATAR_NIX = "nix"
        const val AVATAR_PIXEL = "pixel"
        const val THEME = "theme"
        const val THEME_PAPER = "paper"
        const val THEME_VIOLET = "violet"
        const val LAST_REPLY = "last_reply"
        const val PAUSED = "paused"
        const val BLOCKED = "blocked_packages"
        const val AGREED = "disclosure_agreed"
        const val SHOULD_RUN = "should_run"
        const val WAKE = "wake_enabled"
        const val WAKE_PHRASE = "wake_phrase"
        const val DEFAULT_WAKE_PHRASE = "hey muse"
        const val HANDS_FREE = "hands_free"
        const val SPEECH_RATE = "speech_rate"
        const val GUARD = "guard_enabled"
        const val GUARD_WORDS = "guard_words"
        const val MIN_SPEECH_RATE = 0.5f
        const val MAX_SPEECH_RATE = 2f
    }
}
