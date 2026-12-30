// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import gg.neighbor.musedive.R
import gg.neighbor.musedive.ui.theme.MuseDiveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = Shots.PHONE, sdk = [35])
class QrPermissionTest {
    @get:Rule val compose = createComposeRule()
    private var requests = 0

    private fun openScan(camera: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, camera)
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                check(contract is ActivityResultContracts.RequestPermission)
                assertEquals(Manifest.permission.CAMERA, input)
                requests++
                dispatchResult(requestCode, false)
            }
        }
        val host = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides host) {
                MuseDiveTheme { PairingScreen {} }
            }
        }
        compose.onNodeWithText("Windows").performClick()
        repeat(2) { compose.onNodeWithText("Next").performScrollTo().performClick() }
        assertEquals(0, requests)
        compose.onNodeWithText("Scan QR code").performScrollTo().performClick()
    }

    @Test fun noCameraStillOffersManualPairingAndBackToStepThree() {
        openScan(camera = false)
        compose.onNodeWithText("No front or rear camera", substring = true).assertExists()
        assertEquals(0, requests)
        compose.onNodeWithText("USB, Bluetooth or pairing file").assertDoesNotExist()
        compose.onNodeWithText("Encrypted file").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Muse is on another device").performScrollTo().performClick()
        compose.onNodeWithText("Pair over Bluetooth", substring = true).assertExists()
        compose.onNodeWithText("Choose pairing file", substring = true).assertDoesNotExist()
        compose.onNodeWithText("‹ Back").performScrollTo().performClick()
        compose.onNodeWithText("Windows · 3 / 3").assertExists()
    }

    @Test fun revocationBeforeOpeningReportsPermissionWithoutStartingCamera() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.CAMERA)
        var problem = 0
        compose.setContent {
            MuseDiveTheme {
                QrCamera(onDismiss = {}, onError = { problem = it }, onCode = { error("Unexpected frame") })
            }
        }
        compose.runOnIdle { assertEquals(R.string.qr_permission, problem) }
    }

    @Test fun denialOffersSettingsRetryAndAlternatives() {
        openScan(camera = true)
        compose.onNodeWithText("Camera access is off", substring = true).assertExists()
        compose.onNodeWithText("Open settings").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Scan QR code").performScrollTo().performClick()
        compose.onNodeWithText("Encrypted file").performScrollTo().assertIsDisplayed()
        assertEquals(2, requests)
    }
}
