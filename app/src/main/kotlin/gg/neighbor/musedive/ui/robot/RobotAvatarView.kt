// Animated robot avatar by ai-calypse/avatar-studio (MIT). See licenses/agent-robot-avatar-LICENSE.txt

package gg.neighbor.musedive.ui.robot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import gg.neighbor.musedive.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** Plays the bundled animated robot GIF (res/raw/robot_avatar.gif) on repeat. */
internal class RobotAvatarView(context: Context) : View(context) {
    var reduceMotion = false

    private val movie: Movie? = runCatching { Movie.decodeStream(context.resources.openRawResource(R.raw.robot_avatar)) }.getOrNull()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var started = 0L

    override fun onDraw(canvas: Canvas) {
        val m = movie ?: return
        val now = SystemClock.uptimeMillis()
        if (started == 0L) started = now
        val t = if (reduceMotion) 0L else (now - started) % m.duration().coerceAtLeast(1)
        m.setTime(t.toInt())
        val w = width.toFloat(); val h = height.toFloat()
        val mw = m.width().toFloat(); val mh = m.height().toFloat()
        val scale = minOf(w / mw, h / mh)
        val dx = (w - mw * scale) / 2f
        canvas.save()
        canvas.translate(dx, (h - mh * scale) / 2f)
        canvas.scale(scale, scale)
        canvas.clipRect(0f, 0f, mw, mh)
        m.draw(canvas, 0f, 0f, paint)
        canvas.restore()
        if (!reduceMotion) postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        started = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        started = 0L
        super.onDetachedFromWindow()
    }
}

@Composable
internal fun RobotAvatar(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> RobotAvatarView(ctx) },
    )
}
