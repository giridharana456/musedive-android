package gg.neighbor.musedive.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import gg.neighbor.musedive.Finish
import gg.neighbor.musedive.R
import gg.neighbor.musedive.avatar.MuseAvatar
import gg.neighbor.musedive.avatar.MuseMode
import gg.neighbor.musedive.avatar.museAccent
import gg.neighbor.musedive.ui.nix.AvatarState
import gg.neighbor.musedive.ui.nix.AvatarTone
import gg.neighbor.musedive.ui.nix.NixAvatar
import gg.neighbor.musedive.ui.orb.MuseOrb
import gg.neighbor.musedive.ui.orb.OrbMood
import gg.neighbor.musedive.ui.robot.RobotAvatar
import gg.neighbor.musedive.link.MuseLinkService
import gg.neighbor.musedive.museDive
import gg.neighbor.musedive.talk.TalkTrigger
import gg.neighbor.musedive.ui.home.*
import gg.neighbor.musedive.ui.theme.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(setup: SetupState, onDetails: () -> Unit, onSetup: () -> Unit, onPair: () -> Unit) {
    val context = LocalContext.current
    val app = context.museDive
    val link by app.status.link.collectAsState()
    val phase by app.status.talk.collectAsState()
    val banner by app.status.banner.collectAsState()
    val working by app.status.working.collectAsState()
    val policy by app.prefs.policy.collectAsState()
    val running by MuseLinkService.running.collectAsState()
    val remaining = listOf(setup.microphone, setup.notifications, setup.battery).count { !it }
    val home = HomeModel.of(HomeInputs(setup.essentials, remaining, link, phase, policy.paused, running, working, setup.microphone))
    LaunchedEffect(banner) {
        val shown = banner ?: return@LaunchedEffect
        delay(3000)
        app.status.banner.compareAndSet(shown, null)
    }
    val resident by app.prefs.showAvatar.collectAsState()
    val heard by app.status.heard.collectAsState()
    val reply by app.status.reply.collectAsState()
    val captions by app.prefs.captions.collectAsState()
    val speaking by app.status.speaking.collectAsState()
    val avatarStyle by app.prefs.avatar.collectAsState()
    HomePanel(home, banner, { app.status.banner.value = null }, onDetails, resident = resident, avatarStyle = avatarStyle,
        speaking = speaking, replay = { MuseLinkService.instance?.talk?.replay() },
        stopSpeech = { MuseLinkService.instance?.talk?.stopSpeech() },
        quit = { MuseLinkService.quit(context) }, toggle = { app.prefs.setAvatar(!resident) },
        transcript = if (captions) listOf(heard, reply).filter { it.isNotBlank() }.joinToString("\n") else "",
        quickEnabled = link === gg.neighbor.musedive.AppStatus.Link.Ready && !policy.paused && running &&
            phase == gg.neighbor.musedive.core.cue.TalkPhase.IDLE,
        quick = { kind ->
            val (command, params) = when (kind) {
                "home" -> "phone.home" to JsonObject(emptyMap())
                "back" -> "phone.back" to JsonObject(emptyMap())
                else -> "phone.swipe" to JsonObject(mapOf("direction" to JsonPrimitive("down")))
            }
            val answer = { ok: Boolean, error: String? ->
                val text = if (ok) context.getString(R.string.quick_done) else error ?: context.getString(R.string.quick_failed)
                android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
            }
            val service = MuseLinkService.instance
            if (service == null) answer(false, null) else service.quick(command, params, answer)
        },
        press = {
        when (home.primary) {
            Primary.TALK, Primary.SEND -> TalkTrigger.press(context)
            Primary.STOP -> context.startService(Intent(context, MuseLinkService::class.java).setAction(MuseLinkService.ACTION_STOP_WORK))
            Primary.RESUME -> app.prefs.setPaused(false)
            Primary.START -> MuseLinkService.start(context, withMicrophone = setup.microphone)
            Primary.PAIR -> onPair()
            Primary.SETUP -> onSetup()
        }
    })
}

@Composable
internal fun HomePanel(home: HomeModel, banner: Finish?, dismiss: () -> Unit, details: () -> Unit, press: () -> Unit,
    resident: Boolean = true, toggle: () -> Unit = {}, transcript: String = "", quit: () -> Unit = {},
    speaking: Boolean = false, replay: () -> Unit = {}, stopSpeech: () -> Unit = {}, avatarStyle: String = "orb",
    quickEnabled: Boolean = false, quick: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val waiting = home.primary == Primary.TALK && !home.talking
    val palette = LocalPalette.current
    val ink = palette.ink
    val label = stringResource(home.primary.label)
    val accent = museAccent(home.look) ?: if (home.problem) Signal.stop else Signal.done
    Box(Modifier.fillMaxSize().background(palette.paper), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(horizontal = Space.side, vertical = Space.l),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // Top bar: brand dot and word on the left, Details as a quiet bordered pill on the right.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Box(Modifier.size(10.dp).background(accent, CircleShape))
                Text("musedive for android", Modifier.weight(1f), style = MuseType.brand, color = ink)
                Key(stringResource(R.string.home_details), details, style = MuseType.keySmall)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side = minOf(360.dp, maxWidth - 32.dp, (maxHeight - 160.dp).coerceAtLeast(112.dp))
                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(Space.l))
                    DisplayPanel(Modifier.fillMaxWidth(), press.takeIf { home.primary == Primary.TALK || home.primary == Primary.SEND }, label) {
                        if (avatarStyle == "orb") {
                            val orbMood = when (home.look.mode) {
                                MuseMode.IDLE -> OrbMood.Calm
                                MuseMode.BOOT -> OrbMood.Sleepy
                                MuseMode.LISTENING -> OrbMood.Listening
                                MuseMode.THINKING -> if (home.look.working) OrbMood.Excited else OrbMood.Thinking
                                MuseMode.SPEAKING -> OrbMood.Speaking
                                MuseMode.ERROR -> OrbMood.Error
                                MuseMode.OFF -> OrbMood.Sleepy
                            }
                            MuseOrb(orbMood, Modifier.padding(top = Space.l).size(side))
                        }
                        else if (avatarStyle == "robot") {
                            RobotAvatar(Modifier.padding(top = Space.l).size(side))
                        }
                        else if (avatarStyle == "nix") {
                            val nixState = when (home.look.mode) {
                                MuseMode.IDLE -> AvatarState.Idle
                                MuseMode.BOOT -> AvatarState.Thinking
                                MuseMode.LISTENING -> AvatarState.Listening
                                MuseMode.THINKING -> if (home.look.working) AvatarState.Acting else AvatarState.Thinking
                                MuseMode.SPEAKING -> AvatarState.Speaking
                                MuseMode.ERROR -> AvatarState.Error
                                MuseMode.OFF -> AvatarState.Paused
                            }
                            val nixTone = when (home.look.mode) {
                                MuseMode.SPEAKING, MuseMode.IDLE -> AvatarTone.Happy
                                MuseMode.LISTENING -> AvatarTone.Curious
                                MuseMode.THINKING -> AvatarTone.Thoughtful
                                MuseMode.ERROR -> AvatarTone.Concerned
                                else -> AvatarTone.Calm
                            }
                            NixAvatar(nixState, nixTone, Modifier.padding(top = Space.l).size(side))
                        }
                        else if (museAccent(home.look) != null) MuseAvatar(home.look, Modifier.padding(top = Space.l).size(side))
                        else Spacer(Modifier.height(Space.xl))
                        DisplayStrip(home.look, accent, "muse", Modifier.padding(Space.l))
                    }
                    // Status line: a badge with the avatar's mode word, then the phase sentence.
                    Row(Modifier.fillMaxWidth().padding(top = Space.l), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Badge(modeWord(home.look), tone = if (home.problem) Signal.stop else accent)
                        Text(stringResource(home.phase), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                            color = ink, style = MuseType.phase, textAlign = TextAlign.Start)
                    }
                    // One-tap local actions: the same dispatcher as Muse's commands, without a turn.
                    if (quickEnabled) {
                        BorderedCard(Modifier.padding(top = Space.l)) {
                            Text(stringResource(R.string.home_quick), style = MuseType.mono, color = palette.ink2)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                Key(stringResource(R.string.quick_home), { quick("home") })
                                Key(stringResource(R.string.quick_back), { quick("back") })
                                Key(stringResource(R.string.quick_scroll), { quick("down") })
                            }
                        }
                    }
                    if (transcript.isNotEmpty()) {
                        BorderedCard(Modifier.padding(top = Space.l)) {
                            Text(stringResource(R.string.home_transcript), style = MuseType.mono, color = palette.ink2)
                            Text(transcript, Modifier.fillMaxWidth(), style = MuseType.note, color = ink)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                Key(stringResource(R.string.home_replay), replay, enabled = !speaking)
                                if (speaking) Key(stringResource(R.string.home_stop_voice), stopSpeech, fill = Signal.stop)
                                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                                Key(stringResource(R.string.home_copy), {
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("muse", transcript))
                                    android.widget.Toast.makeText(context, context.getString(R.string.home_copied), android.widget.Toast.LENGTH_SHORT).show()
                                })
                                Key(stringResource(R.string.home_share), {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, transcript)
                                    context.startActivity(Intent.createChooser(send, context.getString(R.string.home_share)))
                                })
                                Key(stringResource(R.string.home_clear), {
                                    context.museDive.status.heard.value = ""
                                    context.museDive.status.reply.value = ""
                                })
                            }
                        }
                    }
                    // Avatar row: a switch (whole row toggles) and the small talk key while a question is waiting.
                    BorderedCard(Modifier.padding(top = Space.l)) {
                        SwitchRow(title = stringResource(if (resident) R.string.avatar_hide else R.string.avatar_show),
                            description = stringResource(R.string.home_avatar_note), checked = resident, onChange = { toggle() })
                        if (waiting) Key(label, press, Modifier.fillMaxWidth(), style = MuseType.keySmall)
                    }
                    Spacer(Modifier.height(Space.l))
                }
            }
            Key(if (waiting) stringResource(R.string.action_stop) else label,
                if (waiting) quit else press, Modifier.fillMaxWidth().heightIn(min = 72.dp),
                fill = if (waiting || home.primary == Primary.STOP) Signal.stop else Signal.hero, style = MuseType.phase)
        }
        if (banner != null) {
            Row(Modifier.widthIn(max = 480.dp).fillMaxWidth().background(palette.surface)
                .clickable(onClickLabel = stringResource(R.string.home_banner_close), onClick = dismiss)
                .semantics { liveRegion = LiveRegionMode.Polite }.padding(Space.l),
                horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
                Lamp(if (banner.ok) Signal.done else Signal.stop, true)
                Column(Modifier.weight(1f)) {
                    Text(banner.title, style = MuseType.phase)
                    Text(banner.body, style = MuseType.mono, maxLines = 3)
                }
                Text(stringResource(R.string.home_banner_close), style = MuseType.keySmall)
            }
        }
    }
}
