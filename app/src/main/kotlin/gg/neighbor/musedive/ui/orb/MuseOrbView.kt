// An original, Canvas-drawn glossy orb character for MuseDive.
// Inspired by the idea of a mood ball (see Andee, Apache-2.0 + conditions); no code copied from it.

package gg.neighbor.musedive.ui.orb

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Feelings the orb can wear. */
enum class OrbMood(val accent: Int, val base: Int, val light: Int) {
    Calm(0xFF8B7CF6.toInt(), 0xFF7C6CF2.toInt(), 0xFFE6E0FF.toInt()),
    Happy(0xFFF59E0B.toInt(), 0xFFF6A723.toInt(), 0xFFFFF0C2.toInt()),
    Curious(0xFF22D3EE.toInt(), 0xFF19B8D4.toInt(), 0xFFD3F7FD.toInt()),
    Thinking(0xFF6366F1.toInt(), 0xFF5154E0.toInt(), 0xFFDCDEFF.toInt()),
    Speaking(0xFFEC4899.toInt(), 0xFFE43C8E.toInt(), 0xFFFFD9EC.toInt()),
    Listening(0xFF10B981.toInt(), 0xFF0FA174.toInt(), 0xFFCFFFF0.toInt()),
    Excited(0xFFF43F5E.toInt(), 0xFFE63554.toInt(), 0xFFFFD6DD.toInt()),
    Sleepy(0xFF64748B.toInt(), 0xFF556273.toInt(), 0xFFDDE3EA.toInt()),
    Sad(0xFF3B82F6.toInt(), 0xFF2E73E8.toInt(), 0xFFD4E4FF.toInt()),
    Error(0xFFEF4444.toInt(), 0xFFD93A3A.toInt(), 0xFFFFD0D0.toInt()),
}

/**
 * A glossy jelly ball with eyes, brows, a morphing mouth and blush, drawn with plain Canvas
 * so it works in any window. It breathes, blinks, looks where you touch, hops on a tap and
 * spins on a long press.
 */
internal class MuseOrbView(context: Context) : View(context) {
    var mood by mutableStateOf(OrbMood.Calm)
    var reduceMotion = false
    var onTickle: (() -> Unit)? = null
    var onDance: (() -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val oval = RectF()

    private var started = 0L
    private var blinkAt = 0L
    private var blinkStart = -1L
    private var hopStart = -1L
    private var spinStart = -1L
    private var popStart = -1L
    private var lookX = 0f
    private var lookY = 0f
    private var lookTargetX = 0f
    private var lookTargetY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var downAt = 0L
    private var longFired = false

    // Tweened mood colours (r,g,b floats 0..255).
    private var curAccent = FloatArray(3)
    private var curBase = FloatArray(3)
    private var curLight = FloatArray(3)
    private var lastMood = OrbMood.Calm

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        paint.isFilterBitmap = true
    }

    private fun rgb(c: Int) = floatArrayOf(Color.red(c).toFloat(), Color.green(c).toFloat(), Color.blue(c).toFloat())

    private fun syncTargets(now: Long) {
        if (started == 0L) started = now
        if (mood != lastMood) {
            lastMood = mood
            if (reduceMotion) {
                rgb(mood.accent).copyInto(curAccent); rgb(mood.base).copyInto(curBase); rgb(mood.light).copyInto(curLight)
            }
            popStart = now
        }
        if (blinkAt == 0L) blinkAt = now + 2400L
    }

    private fun mix(target: OrbMood, k: Float) {
        val a = rgb(target.accent); val b = rgb(target.base); val l = rgb(target.light)
        for (i in 0..2) {
            curAccent[i] += (a[i] - curAccent[i]) * k
            curBase[i] += (b[i] - curBase[i]) * k
            curLight[i] += (l[i] - curLight[i]) * k
        }
    }

    private fun argb(r: FloatArray, alpha: Float, lift: Float = 0f): Int = Color.argb(
        (alpha.coerceIn(0f, 1f) * 255).toInt(),
        (r[0] + lift).coerceIn(0f, 255f).toInt(),
        (r[1] + lift).coerceIn(0f, 255f).toInt(),
        (r[2] + lift).coerceIn(0f, 255f).toInt(),
    )

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (curBase[0] + curBase[1] + curBase[2] == 0f) {
            rgb(mood.accent).copyInto(curAccent); rgb(mood.base).copyInto(curBase); rgb(mood.light).copyInto(curLight)
        }
        syncTargets(now)
        if (!reduceMotion) mix(mood, 0.12f)

        val t = if (reduceMotion) 0f else (now - started) / 1000f
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val r = min(w, h) * 0.34f

        // Blink scheduling.
        if (!reduceMotion && now >= blinkAt) {
            blinkStart = now
            blinkAt = now + 2600L + (abs((now * 7919L) % 2300L))
        }
        val blink = if (blinkStart >= 0 && now - blinkStart < 150L) sin((now - blinkStart) / 150f * PI.toFloat()) else 0f
        if (blinkStart >= 0 && now - blinkStart >= 150L) blinkStart = -1L

        // Springs.
        val hop = if (hopStart >= 0) (now - hopStart) / 480f else 1f
        val hopY = if (hop in 0f..1f) -sin(hop * PI.toFloat()) * r * 0.42f * (1f - hop * 0.35f) else 0f
        val spin = if (spinStart >= 0) ((now - spinStart) / 720f).coerceIn(0f, 1f) else -1f
        val pop = if (popStart >= 0) ((now - popStart) / 260f) else 1f
        val popK = if (pop in 0f..1f) sin(pop * PI.toFloat()) * 0.10f else 0f

        lookX += (lookTargetX - lookX) * 0.16f
        lookY += (lookTargetY - lookY) * 0.16f

        val breath = if (reduceMotion) 0f else sin(t * 1.9f) * 0.022f
        val squash = hopY / r * 0.18f
        val sx = 1f + breath + popK + squash * 0.5f
        val sy = 1f + breath - popK * 0.4f + squash
        val bob = if (reduceMotion) 0f else sin(t * 0.9f) * r * 0.015f
        val bx = cx; val by = cy + hopY + bob

        // Halo.
        paint.shader = RadialGradient(bx, by, r * 1.9f,
            intArrayOf(argb(curAccent, 0.26f), argb(curAccent, 0.10f), argb(curAccent, 0f)),
            floatArrayOf(0.42f, 0.68f, 1f), Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(bx, by, r * 1.9f, paint)

        // Listening rings.
        if (mood == OrbMood.Listening && !reduceMotion) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            for (i in 0..1) {
                val p = ((t * 0.9f + i * 0.5f) % 1f)
                paint.color = argb(curAccent, 0.55f * (1f - p))
                paint.strokeWidth = r * 0.06f * (1f - p * 0.6f)
                canvas.drawCircle(bx, by, r * (1.08f + p * 0.62f) * sx, paint)
            }
            paint.style = Paint.Style.FILL
        }
        // Thinking orbit dots.
        if (mood == OrbMood.Thinking && !reduceMotion) {
            paint.shader = null
            for (i in 0..2) {
                val a = t * 2.6f + i * (2f * PI.toFloat() / 3f)
                val rad = r * 1.28f
                paint.color = argb(curAccent, 0.9f, 70f)
                canvas.drawCircle(bx + cos(a) * rad * 0.78f, by + sin(a) * rad * 0.30f - r * 0.18f, r * 0.085f, paint)
            }
        }

        canvas.save()
        canvas.translate(bx, by)
        if (spin >= 0f) canvas.rotate(spin * 360f)
        canvas.scale(sx, sy)

        // Ground shadow.
        paint.shader = null
        oval.set(-r * 0.66f, r * 1.02f, r * 0.66f, r * 1.20f)
        paint.color = Color.argb(40, 0, 0, 0)
        canvas.drawOval(oval, paint)

        // Body: dark rim → base → highlight.
        paint.shader = RadialGradient(-r * 0.30f, -r * 0.38f, r * 1.75f,
            intArrayOf(argb(curLight, 1f, 30f), argb(curBase, 1f), argb(curBase, 1f, -66f), argb(curBase, 1f, -96f)),
            floatArrayOf(0f, 0.36f, 0.80f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, r, paint)

        // Rim.
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.045f
        paint.color = argb(curBase, 0.55f, -40f)
        canvas.drawCircle(0f, 0f, r * 0.975f, paint)
        paint.style = Paint.Style.FILL

        // Specular highlight + bounce light.
        oval.set(-r * 0.62f, -r * 0.74f, -r * 0.02f, -r * 0.24f)
        paint.color = Color.argb(120, 255, 255, 255)
        canvas.drawOval(oval, paint)
        oval.set(-r * 0.48f, -r * 0.62f, -r * 0.26f, -r * 0.44f)
        paint.color = Color.argb(190, 255, 255, 255)
        canvas.drawOval(oval, paint)
        oval.set(r * 0.30f, r * 0.42f, r * 0.86f, r * 0.82f)
        paint.shader = RadialGradient(r * 0.58f, r * 0.62f, r * 0.34f,
            intArrayOf(Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawOval(oval, paint)
        paint.shader = null

        drawFace(canvas, r, t, blink, spin)

        canvas.restore()
        if (spin >= 0f && now - spinStart > 720L) spinStart = -1L
        if (hopStart >= 0 && now - hopStart > 480L) hopStart = -1L
        if (popStart >= 0 && now - popStart > 260L) popStart = -1L

        if (animating(now)) postInvalidateOnAnimation()
    }

    private fun drawFace(canvas: Canvas, r: Float, t: Float, blink: Float, spin: Float) {
        if (spin >= 0f) return // hide the face while spinning
        val ink = 0xFF1B1838.toInt()
        val eyeY = -r * 0.10f
        val eyeDX = r * 0.30f
        val eyeW = r * 0.135f
        val eyeH = r * 0.185f
        val happyEyes = mood == OrbMood.Happy || mood == OrbMood.Excited
        val closed = mood == OrbMood.Sleepy
        val gaze = (r * 0.05f)

        // Blush.
        if (mood == OrbMood.Happy || mood == OrbMood.Excited || mood == OrbMood.Speaking) {
            val blushA = if (mood == OrbMood.Excited) 130 else 90
            paint.shader = RadialGradient(0f, r * 0.18f, r * 0.16f,
                intArrayOf(Color.argb(blushA, 255, 110, 150), Color.argb(0, 255, 110, 150)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawOval(RectF(-eyeDX - r * 0.18f, r * 0.06f, -eyeDX + r * 0.14f, r * 0.32f), paint)
            canvas.drawOval(RectF(eyeDX - r * 0.14f, r * 0.06f, eyeDX + r * 0.18f, r * 0.32f), paint)
            paint.shader = null
        }

        // Eyes.
        for (side in intArrayOf(-1, 1)) {
            val ex = side * eyeDX + lookX * gaze
            val ey = eyeY + lookY * gaze
            if (closed) {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = r * 0.05f
                paint.color = ink
                path.reset()
                path.moveTo(ex - eyeW, ey)
                path.quadTo(ex, ey + eyeH * 0.5f, ex + eyeW, ey)
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                paint.strokeCap = Paint.Cap.BUTT
                continue
            }
            if (happyEyes) {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = r * 0.055f
                paint.color = ink
                path.reset()
                path.moveTo(ex - eyeW, ey + eyeH * 0.25f)
                path.quadTo(ex, ey - eyeH * 0.95f, ex + eyeW, ey + eyeH * 0.25f)
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                paint.strokeCap = Paint.Cap.BUTT
                continue
            }
            val openK = (1f - blink).coerceAtLeast(0.08f)
            val wEye = eyeW * (1f + openK * 0.15f)
            val hEye = eyeH * openK
            // Sclera.
            oval.set(ex - wEye, ey - hEye, ex + wEye, ey + hEye)
            paint.color = Color.WHITE
            canvas.drawOval(oval, paint)
            // Soft shading on the top of the eye.
            paint.shader = RadialGradient(ex, ey - hEye, hEye * 1.8f,
                intArrayOf(Color.argb(40, 120, 140, 200), Color.argb(0, 120, 140, 200)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawOval(oval, paint)
            paint.shader = null
            // Pupil sits on the sclera but never escapes it.
            val pr = wEye * 0.62f
            val px = ex + (lookX * wEye * 0.42f).coerceIn(-wEye + pr, wEye - pr)
            val py = ey + (lookY * hEye * 0.34f).coerceIn(-hEye + pr, hEye - pr)
            paint.color = ink
            canvas.drawCircle(px, py, pr * (0.55f + 0.45f * openK), paint)
            if (mood == OrbMood.Error) {
                // Dilated, uneasy pupil.
                paint.color = argb(curAccent, 0.75f)
                canvas.drawCircle(px, py, pr * 0.30f, paint)
            }
            // Glint.
            paint.color = Color.WHITE
            canvas.drawCircle(px - pr * 0.32f, py - pr * 0.38f, pr * 0.26f * openK, paint)
        }

        // Brows.
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = r * 0.045f
        paint.color = ink
        val browLift = when (mood) {
            OrbMood.Curious -> 0.26f
            OrbMood.Sad, OrbMood.Error -> -0.10f
            OrbMood.Sleepy -> 0.02f
            else -> 0.10f
        }
        val browTilt = when (mood) {
            OrbMood.Error -> 0.16f
            OrbMood.Sad -> 0.12f
            OrbMood.Curious -> -0.08f
            else -> 0f
        }
        for (side in intArrayOf(-1, 1)) {
            val bx0 = side * eyeDX
            val by0 = -r * 0.36f - browLift * r
            path.reset()
            if (mood == OrbMood.Excited) {
                path.moveTo(bx0 - eyeW * 0.9f, by0 - r * 0.06f)
                path.quadTo(bx0, by0 - r * 0.20f, bx0 + eyeW * 0.9f, by0 - r * 0.06f)
            } else {
                path.moveTo(bx0 - eyeW * 0.85f, by0 + side * browTilt * r)
                path.lineTo(bx0 + eyeW * 0.85f, by0 - side * browTilt * r)
            }
            canvas.drawPath(path, paint)
        }
        paint.strokeCap = Paint.Cap.BUTT
        paint.style = Paint.Style.FILL

        // Mouth.
        val mouthY = r * 0.30f
        val mw = r * 0.20f
        paint.color = ink
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = r * 0.05f
        when (mood) {
            OrbMood.Speaking -> {
                // Flapping open mouth.
                val open = 0.35f + 0.65f * abs(sin(t * 9.5f))
                paint.style = Paint.Style.FILL
                oval.set(-mw * 0.72f, mouthY - r * 0.02f, mw * 0.72f, mouthY + r * 0.02f + r * 0.20f * open)
                paint.color = 0xFF3A1D3F.toInt()
                canvas.drawOval(oval, paint)
                // Tongue.
                paint.color = 0xFFFF8FB6.toInt()
                oval.set(-mw * 0.42f, mouthY + r * 0.05f + r * 0.09f * open, mw * 0.42f, mouthY + r * 0.02f + r * 0.20f * open)
                canvas.drawOval(oval, paint)
            }
            OrbMood.Happy, OrbMood.Excited -> {
                // Open smile.
                paint.style = Paint.Style.FILL
                paint.color = 0xFF3A1D3F.toInt()
                path.reset()
                path.moveTo(-mw * 0.9f, mouthY - r * 0.03f)
                path.quadTo(0f, mouthY + r * 0.22f, mw * 0.9f, mouthY - r * 0.03f)
                path.close()
                canvas.drawPath(path, paint)
                paint.color = 0xFFFF8FB6.toInt()
                oval.set(-mw * 0.4f, mouthY + r * 0.06f, mw * 0.4f, mouthY + r * 0.16f)
                canvas.drawOval(oval, paint)
            }
            OrbMood.Sad, OrbMood.Error, OrbMood.Listening -> {
                val curve = if (mood == OrbMood.Listening) 0.02f else -0.10f
                path.reset()
                path.moveTo(-mw * 0.6f, mouthY + r * 0.04f)
                path.quadTo(0f, mouthY + r * curve, mw * 0.6f, mouthY + r * 0.04f)
                canvas.drawPath(path, paint)
            }
            OrbMood.Sleepy -> {
                paint.style = Paint.Style.FILL
                oval.set(-mw * 0.30f, mouthY - r * 0.03f, mw * 0.30f, mouthY + r * 0.07f)
                paint.color = ink
                canvas.drawOval(oval, paint)
            }
            OrbMood.Thinking -> {
                // Small straight mouth, slightly pursed to one side.
                canvas.drawLine(-mw * 0.35f, mouthY, mw * 0.45f, mouthY - r * 0.015f, paint)
            }
            else -> {
                path.reset()
                path.moveTo(-mw * 0.7f, mouthY - r * 0.02f)
                path.quadTo(0f, mouthY + r * 0.12f, mw * 0.7f, mouthY - r * 0.02f)
                canvas.drawPath(path, paint)
            }
        }
        paint.strokeCap = Paint.Cap.BUTT

        // Sweat drop when upset.
        if (mood == OrbMood.Error) {
            paint.style = Paint.Style.FILL
            paint.color = 0xFF7DD3FC.toInt()
            val dx = r * 0.52f; val dy = -r * 0.48f + (if (reduceMotion) 0f else sin(t * 3f).coerceAtLeast(0f) * r * 0.03f)
            path.reset()
            path.moveTo(dx, dy - r * 0.13f)
            path.quadTo(dx + r * 0.10f, dy + r * 0.04f, dx, dy + r * 0.08f)
            path.quadTo(dx - r * 0.10f, dy + r * 0.04f, dx, dy - r * 0.13f)
            canvas.drawPath(path, paint)
        }
        // Zzz floats when sleepy.
        if (mood == OrbMood.Sleepy) {
            paint.style = Paint.Style.STROKE
            paint.color = argb(curLight, 0.9f, 20f)
            paint.strokeWidth = r * 0.05f
            paint.strokeCap = Paint.Cap.ROUND
            for (i in 0..1) {
                val float = if (reduceMotion) 0f else ((t * 0.35f + i * 0.5f) % 1f)
                val zx = r * (0.56f + i * 0.26f)
                val zy = -r * (0.55f + i * 0.28f) - float * r * 0.22f
                val z = r * (0.10f + i * 0.03f)
                paint.color = argb(curLight, (0.85f * (1f - float)).coerceAtLeast(0.25f), 20f)
                path.reset()
                path.moveTo(zx - z, zy - z); path.lineTo(zx + z, zy - z); path.lineTo(zx - z, zy + z); path.lineTo(zx + z, zy + z)
                canvas.drawPath(path, paint)
            }
            paint.strokeCap = Paint.Cap.BUTT
        }
        paint.style = Paint.Style.FILL
    }

    private fun animating(now: Long): Boolean {
        return !reduceMotion
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = SystemClock.uptimeMillis()
                longFired = false
                lastTouchX = event.x; lastTouchY = event.y
                lookTargetX = ((event.x - width / 2f) / (width * 0.34f)).coerceIn(-1f, 1f)
                lookTargetY = ((event.y - height / 2f) / (height * 0.34f)).coerceIn(-1f, 1f)
                kick()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!longFired) {
                    lookTargetX = ((event.x - width / 2f) / (width * 0.34f)).coerceIn(-1f, 1f)
                    lookTargetY = ((event.y - height / 2f) / (height * 0.34f)).coerceIn(-1f, 1f)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                lookTargetX = 0f; lookTargetY = 0f
                val held = SystemClock.uptimeMillis() - downAt
                if (held >= 500L || longFired) {
                    longFired = true
                    spinStart = SystemClock.uptimeMillis()
                    onDance?.invoke()
                } else {
                    hopStart = SystemClock.uptimeMillis()
                    onTickle?.invoke()
                }
                kick()
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> { lookTargetX = 0f; lookTargetY = 0f; return true }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun kick() = postInvalidateOnAnimation()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        kick()
    }
}

@Composable
internal fun MuseOrb(mood: OrbMood, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> MuseOrbView(ctx) },
        update = { view -> view.mood = mood },
    )
}
