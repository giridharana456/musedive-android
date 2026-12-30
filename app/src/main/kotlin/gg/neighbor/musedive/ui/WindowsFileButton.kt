// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import gg.neighbor.musedive.R
import gg.neighbor.musedive.core.pairing.WindowsTransfer
import gg.neighbor.musedive.pairing.PairingImport
import gg.neighbor.musedive.ui.theme.Key
import gg.neighbor.musedive.ui.theme.MuseType
import gg.neighbor.musedive.ui.theme.Space
import gg.neighbor.musedive.ui.theme.LocalPalette
import gg.neighbor.musedive.ui.theme.PageColumn
import gg.neighbor.musedive.ui.theme.PageTop
import gg.neighbor.musedive.ui.theme.Signal
import kotlinx.coroutines.launch

@Composable
internal fun WindowsFileButton(onReady: (ByteArray) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PairKey(stringResource(R.string.win_file), { open = true })
    if (!open) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Never put file contents or the unlock code in saved instance state.
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var code by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            reading = true
            scope.launch {
                file = PairingImport.readWindowsFile(context, uri)
                error = if (file == null) R.string.win_invalid else 0
                reading = false
            }
        }
    }
    Dialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, usePlatformDefaultWidth = false),
        onDismissRequest = { open = false },
    ) {
        Surface(color = LocalPalette.current.paper) {
            PageColumn(Modifier.safeDrawingPadding()) {
                PageTop(stringResource(R.string.win_file), { open = false })
                val current = file
                if (current == null) {
                    Text(stringResource(if (reading) R.string.win_reading else R.string.win_copy))
                    PairKey(stringResource(R.string.win_choose), {
                        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { error = R.string.win_picker }
                    }, enabled = !reading, fill = Signal.hero)
                } else {
                    Text(stringResource(R.string.win_enter))
                    Text(stringResource(R.string.win_code, code.length), style = MuseType.note)
                    // Only the active group is visible. No IME, clipboard or saved text field.
                    val visible = if (code.isEmpty()) "" else code.drop((code.lastIndex / 4) * 4)
                    Text(
                        visible.padEnd(4, '·'), style = MuseType.headline,
                        modifier = Modifier.padding(vertical = Space.s).clearAndSetSemantics {},
                    )
                    for (group in listOf("0123", "4567", "89AB", "CDEF")) {
                        Row(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                            for (digit in group) {
                                Key(digit.toString(), {
                                    if (code.length < 32) code += digit
                                    error = 0
                                }, Modifier.weight(1f), enabled = code.length < 32)
                            }
                        }
                    }
                    PairKey(stringResource(R.string.win_erase), { code = code.dropLast(1) }, enabled = code.isNotEmpty())
                    PairKey(stringResource(R.string.win_unlock), {
                        val bytes = WindowsTransfer.open(current, code)
                        code = ""
                        if (bytes == null) {
                            error = R.string.win_bad_code
                        } else {
                            open = false
                            onReady(bytes)
                        }
                    }, enabled = code.length == 32, fill = Signal.hero)
                }
                if (error != 0) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
