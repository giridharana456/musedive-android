// Ported from the Nix AI avatar renderer (a13n-go). SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui.nix

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** The Nix avatar from a13n-go: animated Canvas face with tap → tickle, long-press → dance. */
internal class NixAvatarView(context: Context) : View(context) {
    var style by mutableStateOf(AvatarStyle.Muse)
    var avatarState by mutableStateOf(AvatarState.Idle)
    var tone by mutableStateOf(AvatarTone.Calm)
    var reduceMotion = false

    private var petStart = 0L
    private var spinStart = 0L
    private var tickleStart = 0L
    private var danceStart = 0L
    private var gazeX = 0f
    private var gazeY = 0f
    private var gazeTX = 0f
    private var gazeTY = 0f

    private val motion get() = AvatarMotion(intensity = 1f, idleAnimation = true, reduceMotion = reduceMotion)
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            tickle()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            dance()
        }
    })

    fun setState(state: AvatarState, tone: AvatarTone) {
        avatarState = state
        this.tone = tone
        kick()
    }

    fun tickle() {
        if (reduceMotion) return
        tickleStart = SystemClock.uptimeMillis()
        kick()
    }

    fun dance() {
        if (reduceMotion) return
        danceStart = SystemClock.uptimeMillis()
        kick()
    }

    fun spin() {
        if (reduceMotion) return
        spinStart = SystemClock.uptimeMillis()
        kick()
    }

    fun pat() {
        if (reduceMotion) return
        petStart = SystemClock.uptimeMillis()
        kick()
    }

    private fun look(x: Float, y: Float) {
        gazeTX = x
        gazeTY = y
        kick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestures.onTouchEvent(event)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        gazeX += (gazeTX - gazeX) * 0.15f
        gazeY += (gazeTY - gazeY) * 0.15f
        val time = now
        val petAge = if (petStart > 0L) (now - petStart) / 1000f else -1f
        val spinAge = if (spinStart > 0L) (now - spinStart) / 1000f else -1f
        val tickleAge = if (tickleStart > 0L) (now - tickleStart) / 1000f else -1f
        val danceAge = if (danceStart > 0L) (now - danceStart) / 1000f else -1f
        AvatarRenderer.draw(
            canvas, width.toFloat(), height.toFloat(), style, avatarState, tone, time, motion,
            gazeX = gazeX, gazeY = gazeY, petAge = petAge, spinAge = spinAge,
            tickleAge = tickleAge, danceAge = danceAge,
        )
        if (animating(now)) postInvalidateOnAnimation()
    }

    private fun kick() = postInvalidateOnAnimation()

    private fun animating(now: Long): Boolean = !reduceMotion && (
        avatarState != AvatarState.Idle || motion.idleAnimation ||
            now - petStart in 0..1200L || now - spinStart in 0..900L ||
            now - tickleStart in 0..1400L || now - danceStart in 0..2400L ||
            kotlin.math.abs(gazeTX - gazeX) > 0.01f || kotlin.math.abs(gazeTY - gazeY) > 0.01f
        )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        kick()
    }
}

@Composable
internal fun NixAvatar(state: AvatarState, tone: AvatarTone = AvatarTone.Calm, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> NixAvatarView(ctx) },
        update = { view -> view.setState(state, tone) },
    )
}
