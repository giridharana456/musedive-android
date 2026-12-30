// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import gg.neighbor.musedive.ui.theme.MuseDiveTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = Shots.PHONE, sdk = [35])
class WindowsFileTest {
    @get:Rule val compose = createComposeRule()
    private var received: ByteArray? = null

    private fun choose(bytes: ByteArray) {
        Shots.holdStill()
        val uri = Uri.parse("content://test/phone.musedive")
        shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStream(uri, bytes.inputStream())
        val host = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
                ) {
                    check(contract is ActivityResultContracts.OpenDocument)
                    dispatchResult(requestCode, uri)
                }
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides host) {
                MuseDiveTheme { WindowsFileButton { received = it } }
            }
        }
        compose.onNodeWithText("Encrypted file").performClick()
        compose.onNodeWithText("Choose .musedive file").performClick()
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun nonTransferIsRefusedBeforeCodeEntry() {
        choose("not a transfer".toByteArray())
        waitFor("Choose the .musedive file saved")
        compose.onNodeWithText("Unlock and pair").assertDoesNotExist()
        assertNull(received)
    }

    @Test fun wrongCodeThenCorrectCodeReleasesOnlyTheAuthenticatedPayload() {
        val clear = "synthetic pairing".toByteArray()
        val header = "MUSDIVE1".toByteArray()
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        val key = SecretKeySpec(ByteArray(16) { 0xab.toByte() }, "AES")
        aes.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, ByteArray(12)))
        aes.updateAAD(header)
        choose(header + aes.iv + aes.doFinal(clear))
        waitFor("Unlock and pair")
        compose.onNodeWithText("F").performClick()
        compose.onNodeWithText("Delete last digit").performClick()
        repeat(32) { compose.onNodeWithText("0").performClick() }
        compose.onNodeWithText("Unlock and pair").performClick()
        compose.onNodeWithText("File and code do not match", substring = true).assertExists()
        assertNull(received)
        repeat(16) {
            compose.onNodeWithText("A").performClick()
            compose.onNodeWithText("B").performClick()
        }
        compose.onNodeWithText("Unlock and pair").performClick()
        compose.onNodeWithText("Unlock and pair").assertDoesNotExist()
        assertArrayEquals(clear, received)
    }
}
