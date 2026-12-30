// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import gg.neighbor.musedive.pairing.BlePairingPeripheral.State
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = Shots.PHONE, sdk = [35])
class BleScreenTest {
    @get:Rule val compose = createComposeRule()
    private val state = mutableStateOf<State?>(null)
    private val visible = mutableStateOf(true)
    private lateinit var view: View
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private fun open(alreadyOn: Boolean = false) {
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (visible.value) keepScreenOnDuringBlePairing(state.value)
            }
        }
        compose.runOnIdle { view.keepScreenOn = alreadyOn }
    }

    private fun checkScreen(expected: Boolean, change: () -> Unit) {
        compose.runOnIdle { change() }
        compose.runOnIdle { assertEquals(expected, view.keepScreenOn) }
    }

    @Test fun onlyWaitingAndConnectedPreventAutoLock() {
        open()
        checkScreen(false) { state.value = State.Idle }
        checkScreen(true) { state.value = State.Advertising }
        checkScreen(true) { state.value = State.Connected }
        checkScreen(false) { state.value = State.Paired("vm") }
        checkScreen(true) { state.value = State.Advertising }
        checkScreen(false) { state.value = State.Failed("timeout") }
        checkScreen(true) { state.value = State.Advertising }
        checkScreen(false) { state.value = State.Idle }
    }

    @Test fun pauseAndNavigationReleaseTheView() {
        open()
        checkScreen(true) { state.value = State.Advertising }
        checkScreen(false) { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        checkScreen(true) { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        checkScreen(false) { visible.value = false }
        checkScreen(false) { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        checkScreen(false) { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
    }

    @Test fun preservesPriorHostRequest() {
        open(alreadyOn = true)
        checkScreen(true) { state.value = State.Advertising }
        checkScreen(true) { visible.value = false }
    }
}
