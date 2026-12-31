// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import gg.neighbor.musedive.AppStatus
import gg.neighbor.musedive.BuildConfig
import gg.neighbor.musedive.R
import gg.neighbor.musedive.a11y.AppLauncher
import gg.neighbor.musedive.core.command.CommandStats
import gg.neighbor.musedive.cue.Notifications
import gg.neighbor.musedive.link.MuseLinkService
import gg.neighbor.musedive.museDive
import gg.neighbor.musedive.ui.theme.ActionRow
import gg.neighbor.musedive.ui.theme.BorderedCard
import gg.neighbor.musedive.ui.theme.Key
import gg.neighbor.musedive.ui.theme.LocalPalette
import gg.neighbor.musedive.ui.theme.Module
import gg.neighbor.musedive.ui.theme.MuseType
import gg.neighbor.musedive.ui.theme.PageTop
import gg.neighbor.musedive.ui.theme.SectionHeading
import gg.neighbor.musedive.ui.theme.Signal
import gg.neighbor.musedive.ui.theme.Space
import gg.neighbor.musedive.ui.theme.InputField
import gg.neighbor.musedive.ui.theme.Segmented
import gg.neighbor.musedive.ui.theme.StatusRow
import gg.neighbor.musedive.ui.theme.SwitchRow

@Composable
fun DetailsScreen(setup: SetupState, onBack: () -> Unit, onPair: () -> Unit, onSetup: () -> Unit) {
    val context = LocalContext.current
    val app = context.museDive
    val link by app.status.link.collectAsState()
    val trace by app.status.trace.entries.collectAsState()
    val heard by app.status.heard.collectAsState()
    val reply by app.status.reply.collectAsState()
    val hasTurn = heard.isNotBlank() || reply.isNotBlank()
    val policy by app.prefs.policy.collectAsState()
    val running by MuseLinkService.running.collectAsState()
    val apps = remember {
        AppLauncher(context).apps().filter { it.packageName != context.packageName }.sortedBy { it.label.lowercase() }
    }
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            text = { Text(stringResource(R.string.details_confirm_forget)) },
            confirmButton = {
                Key(stringResource(R.string.details_forget), {
                    confirm = false
                    app.pairing.clear()
                    MuseLinkService.instance?.restartLink()
                }, fill = Signal.stop)
            },
            dismissButton = { Key(stringResource(R.string.details_keep), { confirm = false }) },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = Space.side)) {
            item {
                PageTop(stringResource(R.string.details_title), onBack)
                LanguagePicker()
                SectionHeading("02", stringResource(R.string.details_link))
                Module {
                    Text(stringResource(if (policy.paused) R.string.link_paused else Notifications.linkText(link)),
                        style = MuseType.headline)
                    (link as? AppStatus.Link.Retrying)?.let {
                        Text(stringResource(R.string.link_retrying_reason, it.reason), style = MuseType.note)
                    }
                    Toggle(stringResource(R.string.home_running), running) { on ->
                        when {
                            !on -> MuseLinkService.quit(context)
                            !setup.essentials -> onSetup()
                            else -> MuseLinkService.start(context, withMicrophone = setup.microphone)
                        }
                    }
                    Toggle(stringResource(R.string.home_pause), policy.paused, app.prefs::setPaused)
                    val captions by app.prefs.captions.collectAsState()
                    Toggle(stringResource(R.string.details_captions), captions, app.prefs::setCaptions)
                    val violet by app.prefs.violet.collectAsState()
                    Toggle(stringResource(R.string.details_violet), violet, app.prefs::setViolet)
                    val avatarStyle by app.prefs.avatar.collectAsState()
                    val avatarIds = listOf("orb", "robot", "nix", "pixel")
                    val avatarNames = listOf(R.string.details_avatar_orb, R.string.details_avatar_robot, R.string.details_avatar_nix, R.string.details_avatar_pixel)
                    Text(stringResource(R.string.details_avatar_choice), style = MuseType.note)
                    Segmented(avatarNames.map { stringResource(it) }, avatarIds.indexOf(avatarStyle).coerceAtLeast(0)) {
                        app.prefs.setAvatarStyle(avatarIds[it])
                    }
                    val bubbleOn by app.prefs.chatBubble.collectAsState()
                    SwitchRow(
                        stringResource(R.string.details_bubble_enable), bubbleOn, app.prefs::setChatBubble,
                        description = stringResource(R.string.details_bubble_body),
                    )
                }
                SectionHeading("03", stringResource(R.string.details_voice))
                Module {
                    val wakeOn by app.prefs.wakeEnabled.collectAsState()
                    val handsFreeOn by app.prefs.handsFree.collectAsState()
                    val rate by app.prefs.speechRate.collectAsState()
                    var phrase by remember { mutableStateOf(app.prefs.wakePhrase) }
                    SwitchRow(
                        stringResource(R.string.details_wake_word), wakeOn, app.prefs::setWakeEnabled,
                        description = stringResource(R.string.details_wake_word_body),
                    )
                    InputField(
                        phrase,
                        { phrase = it; app.prefs.wakePhrase = it },
                        label = stringResource(R.string.details_wake_phrase),
                        placeholder = "hey muse",
                    )
                    SwitchRow(
                        stringResource(R.string.details_hands_free), handsFreeOn, app.prefs::setHandsFree,
                        description = stringResource(R.string.details_hands_free_body),
                    )
                    Text(stringResource(R.string.details_speech_rate), style = MuseType.note)
                    Segmented(SpeechRate.speeds.indices.map { SpeechRate.label(it) }, SpeechRate.index(rate)) {
                        app.prefs.setSpeechRate(SpeechRate.speeds[it])
                    }
                    Text(stringResource(R.string.details_voice_note), style = MuseType.small, color = LocalPalette.current.ink2)
                }
                SectionHeading("04", stringResource(R.string.details_guard))
                Module {
                    val lockOn by app.prefs.stopOnLock.collectAsState()
                    SwitchRow(stringResource(R.string.details_stop_lock), lockOn, app.prefs::setStopOnLock,
                        description = stringResource(R.string.details_stop_lock_body))
                    val guardOn by app.prefs.guardEnabled.collectAsState()
                    SwitchRow(stringResource(R.string.details_guard_enable), guardOn, app.prefs::setGuardEnabled,
                        description = stringResource(R.string.details_guard_body))
                    var guardWords by remember { mutableStateOf(app.prefs.guardWords) }
                    InputField(guardWords, { guardWords = it; app.prefs.guardWords = it },
                        label = stringResource(R.string.details_guard_words), placeholder = "pay, buy, delete")
                    Text(stringResource(R.string.details_guard_note), style = MuseType.small, color = LocalPalette.current.ink2)
                }
                SectionHeading("05", stringResource(R.string.details_setup))
                Module {
                    SetupLamp(R.string.setup_accessibility, setup.accessibility)
                    SetupLamp(R.string.setup_mic, setup.microphone)
                    SetupLamp(R.string.setup_notifications, setup.notifications)
                    SetupLamp(R.string.setup_battery, setup.battery)
                    SetupLamp(R.string.setup_pairing, setup.paired)
                    ActionRow(stringResource(R.string.home_setup), onSetup, outward = false)
                    ActionRow(stringResource(R.string.pair_title), if (setup.agreed) onPair else onSetup, outward = false)
                    if (setup.paired) Key(stringResource(R.string.details_forget), { confirm = true })
                }
                if (hasTurn) {
                    SectionHeading("06", stringResource(R.string.details_last_turn))
                    Module {
                        if (heard.isNotBlank()) Text(stringResource(R.string.home_you, heard))
                        if (reply.isNotBlank()) Text(stringResource(R.string.home_muse, reply))
                    }
                }
                SectionHeading(if (hasTurn) "07" else "06", stringResource(R.string.details_commands))
                val stats = remember(trace) { CommandStats.of(trace) }
                if (stats.total == 0) {
                    Text(stringResource(R.string.details_no_commands), style = MuseType.note)
                } else {
                    BorderedCard {
                        Text(stringResource(R.string.details_stats_summary, stats.total, stats.ok, stats.failed, stats.avgMs), style = MuseType.note)
                        stats.top?.let { top ->
                            Text(stringResource(R.string.details_stats_top, top, stats.topCount), style = MuseType.small, color = LocalPalette.current.ink2)
                        }
                    }
                }
            }
            items(trace) { entry ->
                Text(
                    stringResource(R.string.details_command_line, entry.command, entry.code, entry.durationMs),
                    style = MuseType.mono,
                    color = if (entry.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
            }
            item {
                SectionHeading(if (hasTurn) "08" else "07", stringResource(R.string.details_blocked))
                Text(stringResource(R.string.details_blocked_body), style = MuseType.note)
            }
            items(apps, key = { it.packageName + "/" + it.label }) { launcher ->
                val blocked = launcher.packageName in policy.blockedPackages
                Row(
                    Modifier.fillMaxWidth().toggleable(blocked, role = Role.Checkbox) { on ->
                        val packages = policy.blockedPackages
                        app.prefs.setBlocked(if (on) packages + launcher.packageName else packages - launcher.packageName)
                    }.padding(vertical = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = blocked, onCheckedChange = null)
                    Text(launcher.label)
                }
            }
            item {
                Text(stringResource(R.string.details_version, BuildConfig.VERSION_NAME),
                    Modifier.padding(vertical = Space.xl), style = MuseType.small)
            }
        }
    }
}

@Composable
private fun SetupLamp(label: Int, ok: Boolean) {
    val value = stringResource(if (ok) R.string.done_mark else R.string.state_off)
    StatusRow(stringResource(label), ok, value, value)
}

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) = SwitchRow(label, checked, change)

/** The speeds offered for spoken replies, and which one a stored value is closest to. */
internal object SpeechRate {
    val speeds = listOf(0.8f, 1.0f, 1.25f, 1.5f)
    fun label(index: Int): String = if (speeds[index] == 1f) "1×" else "${speeds[index]}×".replace(".0×", "×")
    fun index(rate: Float): Int = speeds.indices.minByOrNull { kotlin.math.abs(speeds[it] - rate) } ?: 1
}
