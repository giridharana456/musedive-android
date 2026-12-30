// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = Shots.PHONE, sdk = [35])
class SetupShots {
    @get:Rule val compose = createComposeRule()
    private val initial = SetupState(false, false, false, false, false, false)

    @Test fun welcome() {
        compose.shoot("setup_welcome") { SetupPage(Step.WELCOME, initial) {} }
        compose.onNodeWithText("English").assertIsDisplayed()
    }

    @Test fun consentBeforeSettings() {
        var action: SetupAction? = null
        compose.shoot("setup_disclosure") { SetupPage(Step.DISCLOSURE, initial) { action = it } }
        compose.onNodeWithText("Open settings").assertDoesNotExist()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(SetupAction.DECLINE, action)
    }

    @Test fun restoredStepStillNeedsConsent() {
        compose.shoot("setup_guard") { SetupPage(Step.ACCESSIBILITY, initial) {} }
        compose.onNodeWithText("Open settings").assertDoesNotExist()
        compose.onNodeWithText("Agree").assertExists()
    }

    @Config(qualifiers = "+ja")
    @Test fun restricted() {
        compose.shoot("setup_accessibility_ja") { SetupPage(Step.ACCESSIBILITY, initial.copy(agreed = true)) {} }
        compose.onNodeWithText("制限付き設定", substring = true).assertIsDisplayed()
    }

    @Test fun microphoneGranted() {
        compose.shoot("setup_mic") { SetupPage(Step.MICROPHONE, initial.copy(agreed = true, microphone = true)) {} }
        compose.onNodeWithText("Allow").assertDoesNotExist()
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Config(qualifiers = "+ja-night")
    @Test fun shortcut() = compose.shoot("setup_shortcut_ja") {
        SetupPage(Step.BUTTON, initial.copy(agreed = true)) {}
    }

    @Test fun blockedNotificationsHaveSettingsFallback() {
        var action: SetupAction? = null
        compose.shoot("setup_notifications") {
            SetupPage(Step.NOTIFICATIONS, initial.copy(agreed = true)) { action = it }
        }
        compose.onNodeWithText("Open App info").performClick()
        assertEquals(SetupAction.APP_INFO, action)
    }

    @Test fun windowsPairingWalkthrough() {
        compose.shoot("pair_options") { PairingScreen {} }
        compose.onNodeWithText("Windows").performClick()
        compose.onNodeWithText("muse-pair-windows", substring = true).assertExists()
        compose.onNodeWithText("Muse-Pair-Windows.zip", substring = true).assertExists()
        compose.onNodeWithText("MuseDive", substring = true).assertExists()
        compose.capture("pair_win_step1")
        compose.onNodeWithText("Copy download link").performClick()
        compose.onNodeWithText("Link copied ✓").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("mgst_", substring = true).assertExists()
        compose.onNodeWithText("Get an SDK token", substring = true).assertExists()
        compose.capture("pair_win_step2")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Scan QR code").assertIsDisplayed()
        compose.capture("pair_win_step3")
    }

    @Config(qualifiers = "+ja")
    @Test fun macPairingWalkthrough() {
        compose.shoot("pair_options_ja") { PairingScreen {} }
        compose.onNodeWithText("Mac").performClick()
        compose.onNodeWithText("museearth.ai/download/muse-pair", substring = true).assertExists()
        compose.onNodeWithText("Muse-Pair-macOS.dmg", substring = true).assertExists()
        compose.onNodeWithText("「MuseDive」", substring = true).assertExists()
        compose.capture("pair_mac_ja_step1")
        compose.onNodeWithText("ダウンロード URL をコピー").performClick()
        compose.onNodeWithText("コピーしました ✓").assertIsDisplayed()
        compose.onNodeWithText("次へ").performClick()
        compose.onNodeWithText("mgst_", substring = true).assertExists()
        compose.capture("pair_mac_ja_step2")
        compose.onNodeWithText("次へ").performClick()
        compose.onNodeWithText("QR コードを読み取る").assertIsDisplayed()
        compose.capture("pair_mac_ja_step3")
    }

    @Test fun pairing() = compose.shoot("pairing") { PairingScreen {} }

    @Test fun noMacHelp() = checkHelp("No Mac? Advanced setup", "Revoke")

    @Config(qualifiers = "+ja")
    @Test fun noMacHelpJa() = checkHelp("Mac がない場合（上級者向け）", "解除")

    private fun checkHelp(label: String, cleanup: String) {
        compose.shoot("pairing_" + cleanup) { PairingScreen {} }
        val help = compose.onNodeWithText(label)
        val details = compose.onNodeWithText("SSH", substring = true)
        details.assertDoesNotExist()
        help.assertIsDisplayed().performClick()
        details.assertIsDisplayed()
        compose.onNodeWithText("ADB", substring = true).assertExists()
        compose.onNodeWithText(cleanup, substring = true).assertExists()
        help.performClick()
        details.assertDoesNotExist()
    }

    @Test fun skippedEssentials() {
        compose.shoot("setup_skipped") { SetupPage(Step.START, initial.copy(agreed = true)) {} }
        compose.onNodeWithText("Start").assertDoesNotExist()
    }
}
