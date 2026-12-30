// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import gg.neighbor.musedive.R
import gg.neighbor.musedive.core.pairing.PairingFile
import gg.neighbor.musedive.museDive
import gg.neighbor.musedive.pairing.PairingImport
import gg.neighbor.musedive.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val SDK_PAGE = "https://gadgets.muse.ai/settings/sdk-tokens"
private const val MUSE_PAIR_MAC_URL = "https://museearth.ai/download/muse-pair"
private const val MUSE_PAIR_WIN_URL = "https://museearth.ai/download/muse-pair-windows"
private const val MUSE_PAIR_MAC_PKG = "Muse-Pair-macOS.dmg"
private const val MUSE_PAIR_WIN_PKG = "Muse-Pair-Windows.zip"

@Composable
fun PairingScreen(onBack: () -> Unit) {
    var platform by rememberSaveable { mutableStateOf("") }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun back() {
        if (busy) return
        when {
            manual -> manual = false
            step > 0 -> step--
            platform.isNotEmpty() -> platform = ""
            else -> onBack()
        }
    }
    BackHandler { back() }
    if (manual) {
        ManualPairing(::back, bluetoothOnly = platform == "Windows")
        return
    }
    PageColumn {
        if (platform.isEmpty()) {
            PageTop(stringResource(R.string.pair_title), ::back)
            Module {
                Text(stringResource(R.string.qr_choose), style = MuseType.body)
                for (name in listOf("Mac", "Windows")) {
                    PairKey(name, { platform = name }, fill = Signal.hero)
                }
            }
            PairKey(stringResource(R.string.qr_other), { manual = true })
            PairKey(stringResource(R.string.no_mac_title), { expanded = !expanded })
            if (expanded) {
                Module(Modifier.padding(top = Space.m)) {
                    Text(stringResource(R.string.no_mac_body), style = MuseType.note)
                }
            }
            return@PageColumn
        }
        PageTop(stringResource(R.string.pair_title), ::back) {
            Text("$platform · ${step + 1} / 3", style = MuseType.mono)
        }
        Row(
            Modifier.padding(vertical = Space.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            repeat(3) { i -> Lamp(if (i == step) Signal.hero else Signal.done, i <= step) }
        }
        val stepTitle = when (step) {
            0 -> R.string.qr_step_download
            1 -> R.string.qr_step_link
            else -> R.string.qr_step_scan
        }
        SectionHeading("0${step + 1}", stringResource(stepTitle), Modifier.padding(top = Space.xs))
        when (step) {
            0 -> {
                val context = LocalContext.current
                val isWindows = platform == "Windows"
                val url = if (isWindows) MUSE_PAIR_WIN_URL else MUSE_PAIR_MAC_URL
                val pkg = if (isWindows) MUSE_PAIR_WIN_PKG else MUSE_PAIR_MAC_PKG
                var copied by remember(platform) { mutableStateOf(false) }
                Module {
                    Text(stringResource(R.string.qr_download, platform, pkg), style = MuseType.body)
                    Text(url, style = MuseType.mono, color = LocalPalette.current.ink2, modifier = Modifier.padding(top = Space.xs))
                    Key(
                        stringResource(if (copied) R.string.qr_copied else R.string.qr_copy_link),
                        {
                            runCatching {
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("Muse Pair", url))
                                copied = true
                            }
                        },
                        Modifier.fillMaxWidth().padding(top = Space.s),
                    )
                }
            }
            1 -> {
                val context = LocalContext.current
                var fallback by remember { mutableStateOf(false) }
                Module {
                    Text(stringResource(R.string.qr_link), style = MuseType.body)
                    ActionRow(stringResource(R.string.pair_sdk_open), {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, SDK_PAGE.toUri())) }
                            .onFailure { fallback = true }
                    })
                    if (fallback) Text(SDK_PAGE, style = MuseType.mono, color = LocalPalette.current.ink2)
                }
            }
            2 -> ScanPairing(platform, busy, { busy = it }, onBack, onManual = { manual = true })
        }
        if (step < 2) {
            Spacer(Modifier.height(Space.s))
            PairKey(stringResource(R.string.next), { step++ }, fill = Signal.hero)
        }
    }
}

@Composable
private fun ScanPairing(
    platform: String,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onBack: () -> Unit,
    onManual: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val paired by context.museDive.pairing.paired.collectAsState()
    var pairedName by remember { mutableStateOf<String?>(null) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var errorText by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) scanning = true else errorText = R.string.qr_permission
    }
    if (paired && !busy) {
        Module {
            val name = pairedName
            if (name != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Lamp(Signal.done)
                    Text(stringResource(R.string.pair_ok, name), style = MuseType.headline)
                }
            } else if (errorText != 0) {
                Text(stringResource(R.string.qr_saved_unverified), style = MuseType.body)
            } else {
                Text(stringResource(R.string.mac_existing), style = MuseType.body)
            }
        }
        Spacer(Modifier.height(Space.s))
        PairKey(stringResource(R.string.next), onBack, fill = Signal.hero)
        return
    }
    fun verify(bytes: ByteArray) {
        errorText = 0
        setBusy(true)
        scope.launch {
            try {
                val result = PairingImport.importBytes(context, bytes, newOnly = true)
                if (result is PairingImport.Result.Paired) {
                    pairedName = result.vmName
                } else {
                    errorText = qrImportText(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                errorText = R.string.qr_import_error
            } finally {
                bytes.fill(0)
                setBusy(false)
            }
        }
    }
    if (scanning) {
        QrCamera(
            onDismiss = { scanning = false },
            onError = { error ->
                scanning = false
                errorText = error
            },
            onCode = { bytes ->
                if (!scanning) {
                    bytes.fill(0)
                    return@QrCamera
                }
                scanning = false
                verify(bytes)
            },
        )
    }
    Module {
        Text(stringResource(R.string.qr_scan_body), style = MuseType.body)
        Text(stringResource(R.string.qr_private), style = MuseType.small, color = LocalPalette.current.ink2)
        if (busy || errorText != 0) {
            Text(
                stringResource(if (busy) R.string.pair_checking else errorText),
                style = MuseType.note,
                color = if (busy) LocalPalette.current.ink else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Space.xs),
            )
        }
    }
    Spacer(Modifier.height(Space.s))
    PairKey(stringResource(R.string.qr_scan), {
        errorText = 0
        when {
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ->
                errorText = R.string.qr_no_camera
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED ->
                scanning = true
            else -> permission.launch(Manifest.permission.CAMERA)
        }
    }, enabled = !busy && !scanning, fill = Signal.hero)
    if (errorText == R.string.qr_permission) {
        PairKey(stringResource(R.string.open_settings), {
            runCatching {
                val app = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
            }.onFailure { errorText = R.string.qr_settings_help }
        })
    }
    PairKey(stringResource(R.string.pair_paste_code), {
        val pasted = PairingImport.readClipboardText(context)
        if (pasted == null) {
            errorText = R.string.pair_paste_empty
            return@PairKey
        }
        errorText = 0
        setBusy(true)
        scope.launch {
            try {
                val result = PairingImport.importText(context, pasted, newOnly = true)
                if (result is PairingImport.Result.Paired) {
                    pairedName = result.vmName
                } else {
                    errorText = qrImportText(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                errorText = R.string.qr_import_error
            } finally {
                setBusy(false)
            }
        }
    }, enabled = !busy)
    if (!busy) {
        val guidance = if (platform == "Windows") R.string.qr_windows_alternatives else R.string.qr_alternatives
        Text(stringResource(guidance), style = MuseType.small, modifier = Modifier.padding(top = Space.l))
        if (platform == "Windows") {
            WindowsFileButton(::verify)
            PairKey(stringResource(R.string.mac_other), onManual)
        } else {
            PairKey(stringResource(R.string.qr_other), onManual)
        }
    }
}

internal fun qrImportText(result: PairingImport.Result): Int = when {
    result is PairingImport.Result.NoNetwork -> R.string.qr_offline
    result is PairingImport.Result.Rejected &&
        (result.reason == PairingFile.Reason.NOT_JSON || result.reason == PairingFile.Reason.MISSING_FIELD) ->
            R.string.qr_wrong_code
    else -> importText(result)
}

@Composable
internal fun PairKey(text: String, onClick: () -> Unit, fill: Color? = null, enabled: Boolean = true) {
    Key(text, onClick, Modifier.fillMaxWidth().padding(top = Space.l), fill, enabled, style = if (fill != null) MuseType.button else MuseType.keySmall)
}
