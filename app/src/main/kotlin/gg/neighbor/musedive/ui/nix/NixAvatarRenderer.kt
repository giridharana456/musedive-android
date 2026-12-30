package gg.neighbor.musedive.ui.nix

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal enum class AvatarStyle(val accent: Int, val soft: Int) {
    Muse(0xFF8B7CF6.toInt(), 0xFFD7CCFF.toInt()),
    Fox(0xFFF59E0B.toInt(), 0xFFFDE2A7.toInt()),
    Robot(0xFF22D3EE.toInt(), 0xFFC7F5FD.toInt()),
    Stardust(0xFFF472B6.toInt(), 0xFFFBCFE8.toInt()),
    Bloom(0xFFFB7185.toInt(), 0xFFFFE4E6.toInt()),
    Galaxy(0xFF6366F1.toInt(), 0xFFE0E7FF.toInt()),
}

internal enum class AvatarState { Idle, Listening, Thinking, Acting, Speaking, Paused, Error }

internal enum class AvatarTone {
    Calm, Happy, Curious, Concerned, Excited, Sad, Surprised, Confused, Sleepy, Playful,
    Proud, Grateful, Serious, Shy, Brave, Bored, Hopeful, Annoyed, Thoughtful,
}

internal data class AvatarMotion(
    val intensity: Float = 1f,
    val idleAnimation: Boolean = true,
    val reduceMotion: Boolean = false,
)

/** Draws every avatar preset with plain Canvas primitives so it works offline and in overlay windows. */
internal object AvatarRenderer {
    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        style: AvatarStyle,
        state: AvatarState,
        tone: AvatarTone,
        timeMs: Long,
        motion: AvatarMotion,
        gazeX: Float = 0f,
        gazeY: Float = 0f,
        petAge: Float = -1f,
        spinAge: Float = -1f,
        tickleAge: Float = -1f,
        danceAge: Float = -1f,
    ) {
        if (width <= 1f || height <= 1f) return
        val s = min(width, height)
        val cx = width / 2f
        val cy = height / 2f
        val reduced = motion.reduceMotion
        val intensity = if (reduced) 0.2f else motion.intensity.coerceIn(0f, 1.5f)
        val t = if (reduced) 1000L else timeMs
        val sec = t / 1000f
        val idle = !reduced && motion.idleAnimation
        val bob = if (reduced) 0f else sin(sec * 0.9f) * s * 0.012f * intensity
        val r = s * (0.32f + if (idle) sin(sec * 1.5f) * 0.008f * intensity else 0f)
        val headY = cy + bob
        val petK = if (!reduced && petAge in 0f..1.2f) 1f - petAge / 1.2f else 0f
        val wobble = if (petK > 0f) sin(petAge * 24f) * petK * (0.4f + 0.6f * intensity) else 0f
        val spinP = if (!reduced && spinAge in 0f..0.9f) spinAge / 0.9f else -1f
        val spinAngle = if (spinP >= 0f) 720f * (1f - (1f - spinP) * (1f - spinP)) else 0f
        val tickleK = if (!reduced && tickleAge in 0f..1.4f) 1f - tickleAge / 1.4f else 0f
        val tickleRoll = if (tickleK > 0f) sin(tickleAge * 34f) * tickleK * (0.4f + 0.6f * intensity) else 0f
        val danceK = if (!reduced && danceAge in 0f..2.4f) 1f - danceAge / 2.4f else 0f
        val sway = if (danceK > 0f) sin(danceAge * 9f) * (0.3f + 0.7f * danceK) * intensity else 0f
        val transformed = wobble != 0f || spinAngle != 0f || tickleRoll != 0f || sway != 0f
        if (transformed) {
            canvas.save()
            canvas.translate(cx, cy)
            if (spinAngle != 0f) canvas.rotate(spinAngle)
            if (sway != 0f) canvas.rotate(sway * 10f)
            if (sway != 0f) canvas.translate(sin(danceAge * 4.5f) * s * 0.03f * intensity, 0f)
            val squash = 0.16f * wobble + 0.10f * tickleRoll
            canvas.scale(1f + squash, 1f - squash)
            canvas.translate(-cx, -cy)
        }
        val accent = if (state == AvatarState.Error) 0xFFEF4444.toInt() else style.accent
        val soft = if (state == AvatarState.Error) 0xFFFCA5A5.toInt() else style.soft
        val toneHappy = tone in setOf(
            AvatarTone.Happy, AvatarTone.Excited, AvatarTone.Playful, AvatarTone.Proud,
            AvatarTone.Grateful, AvatarTone.Hopeful, AvatarTone.Shy,
        )
        val toneCurious = tone in setOf(
            AvatarTone.Curious, AvatarTone.Surprised, AvatarTone.Confused, AvatarTone.Thoughtful,
        )
        val toneConcerned = tone in setOf(
            AvatarTone.Concerned, AvatarTone.Sad, AvatarTone.Annoyed, AvatarTone.Serious,
        )
        val toneSleepy = tone in setOf(AvatarTone.Sleepy, AvatarTone.Bored)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Aura glow.
        val pulse = when (state) {
            AvatarState.Listening -> 0.78f + 0.22f * sin(sec * 4f) * intensity
            AvatarState.Thinking -> 0.62f
            AvatarState.Acting -> 0.78f + 0.12f * sin(sec * 6f) * intensity
            AvatarState.Speaking -> 0.72f + 0.20f * abs(sin(sec * 6.5f)) * intensity
            AvatarState.Paused -> 0.35f
            AvatarState.Error -> 0.65f
            else -> 0.52f + if (idle) 0.08f * sin(sec * 1.8f) * intensity else 0f
        }
        val auraRadius = s * (0.47f + if (idle) 0.015f * sin(sec * 2.2f) * intensity else 0f)
        paint.shader = RadialGradient(
            cx, headY, auraRadius,
            intArrayOf(
                withAlpha(accent, (pulse * 210).toInt()),
                withAlpha(accent, (pulse * 80).toInt()),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, headY, auraRadius, paint)
        paint.shader = null

        // Presence rings and orbiting signals.
        when (state) {
            AvatarState.Listening -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.012f
                for (i in 0..1) {
                    val phase = ((sec * 0.65f + i * 0.5f) % 1f)
                    paint.color = withAlpha(accent, ((1f - phase) * 150).toInt())
                    canvas.drawCircle(cx, headY, r * (1.15f + phase * 0.42f), paint)
                }
            }
            AvatarState.Acting -> drawOrbit(canvas, cx, headY, r * 1.2f, sec * 2.6f, accent, s, 5, paint)
            AvatarState.Thinking -> {
                val orbitR = r * 0.95f
                paint.style = Paint.Style.FILL
                for (i in 0..2) {
                    val angle = sec * 1.9f + i * (2f * PI.toFloat() / 3f)
                    paint.color = withAlpha(accent, 210 - i * 50)
                    canvas.drawCircle(
                        cx + cos(angle) * orbitR * 0.55f,
                        headY - r * 1.18f + sin(angle) * r * 0.16f,
                        s * 0.022f, paint,
                    )
                }
            }
            AvatarState.Speaking -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.014f
                paint.strokeCap = Paint.Cap.ROUND
                val wave = ((sec * 3f) % 1f)
                paint.color = withAlpha(accent, ((1f - wave) * 130).toInt())
                val rect = RectF(cx - r * (1.3f + wave * 0.25f), headY - r * 1.3f, cx + r * (1.3f + wave * 0.25f), headY + r * 1.3f)
                canvas.drawArc(rect, -35f, 70f, false, paint)
                val rect2 = RectF(cx - r * (1.55f + wave * 0.25f), headY - r * 1.55f, cx + r * (1.55f + wave * 0.25f), headY + r * 1.55f)
                paint.color = withAlpha(accent, ((1f - wave) * 80).toInt())
                canvas.drawArc(rect2, -25f, 50f, false, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
            AvatarState.Paused -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.016f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = withAlpha(soft, 150)
                for (i in 0..2) {
                    val zx = cx + r * (0.85f + i * 0.22f) + sin(sec * 1.2f + i) * s * 0.01f
                    val zy = headY - r * (0.75f + i * 0.28f)
                    val zr = s * (0.035f + i * 0.012f)
                    canvas.drawLine(zx - zr, zy, zx + zr, zy, paint)
                    canvas.drawLine(zx + zr, zy, zx - zr, zy + zr * 1.4f, paint)
                    canvas.drawLine(zx - zr, zy + zr * 1.4f, zx + zr, zy + zr * 1.4f, paint)
                }
                paint.strokeCap = Paint.Cap.BUTT
            }
            else -> Unit
        }

        // Style-specific shapes behind the face.
        when (style) {
            AvatarStyle.Fox -> {
                paint.style = Paint.Style.FILL
                paint.color = accent
                val earY = headY - r * 0.82f
                for (side in intArrayOf(-1, 1)) {
                    val path = Path()
                    path.moveTo(cx + side * r * 0.78f, earY + r * 0.1f)
                    path.lineTo(cx + side * r * 0.62f, headY - r * 1.28f)
                    path.lineTo(cx + side * r * 0.18f, earY - r * 0.12f)
                    path.close()
                    canvas.drawPath(path, paint)
                    paint.color = soft
                    val inner = Path()
                    inner.moveTo(cx + side * r * 0.66f, earY - r * 0.02f)
                    inner.lineTo(cx + side * r * 0.58f, headY - r * 1.1f)
                    inner.lineTo(cx + side * r * 0.3f, earY - r * 0.16f)
                    inner.close()
                    canvas.drawPath(inner, paint)
                    paint.color = accent
                }
            }
            AvatarStyle.Robot -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.028f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = accent
                canvas.drawLine(cx, headY - r * 0.92f, cx, headY - r * 1.22f, paint)
                paint.style = Paint.Style.FILL
                paint.color = soft
                canvas.drawCircle(cx, headY - r * 1.28f, s * 0.036f, paint)
                paint.color = withAlpha(accent, 190)
                for (side in intArrayOf(-1, 1)) {
                    val ear = RectF(cx + side * r * 0.95f - s * 0.045f, headY - s * 0.085f, cx + side * r * 0.95f + s * 0.045f, headY + s * 0.085f)
                    canvas.drawRoundRect(ear, s * 0.03f, s * 0.03f, paint)
                }
                paint.strokeCap = Paint.Cap.BUTT
            }
            AvatarStyle.Stardust -> {
                paint.style = Paint.Style.FILL
                for (i in 0..5) {
                    val angle = i * 1.047f + sec * 0.25f * intensity
                    val radius = r * (1.28f + 0.08f * sin(sec * 2f + i))
                    val size = s * (0.026f + 0.012f * ((i % 3) / 2f))
                    paint.color = withAlpha(if (i % 2 == 0) soft else accent, if (i % 2 == 0) 210 else 160)
                    drawSparkle(canvas, cx + cos(angle) * radius, headY + sin(angle) * radius, size, angle, paint)
                }
            }
            AvatarStyle.Bloom -> {
                paint.style = Paint.Style.FILL
                val sway = if (idle) sin(sec * 1.4f) * 0.08f * intensity else 0f
                for (i in 0..4) {
                    val angle = -1.5f + i * 0.75f + sway
                    val px = cx + cos(angle - PI.toFloat() / 2f) * r * 0.92f
                    val py = headY + sin(angle - PI.toFloat() / 2f) * r * 0.92f - r * 0.55f
                    paint.color = withAlpha(if (i % 2 == 0) accent else soft, 220)
                    canvas.drawOval(
                        RectF(px - r * 0.14f, py - r * 0.09f, px + r * 0.14f, py + r * 0.09f), paint,
                    )
                }
                paint.color = 0xFFFFE066.toInt()
                canvas.drawCircle(cx, headY - r * 0.9f, r * 0.11f, paint)
            }
            AvatarStyle.Galaxy -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.028f
                paint.color = withAlpha(accent, 200)
                val tilt = -s * 0.12f
                canvas.save()
                canvas.rotate(-18f, cx, headY)
                canvas.drawOval(RectF(cx - r * 1.42f, headY + tilt, cx + r * 1.42f, headY + tilt + r * 0.48f), paint)
                canvas.restore()
                paint.style = Paint.Style.FILL
                val orbit = sec * 0.7f * intensity + 1.2f
                paint.color = soft
                canvas.drawCircle(
                    cx + cos(orbit) * r * 1.35f,
                    headY + sin(orbit) * r * 0.26f + r * 0.12f,
                    r * 0.09f, paint,
                )
                paint.strokeCap = Paint.Cap.BUTT
            }
            AvatarStyle.Muse -> Unit
        }

        // Head.
        val headRect = RectF(cx - r, headY - r, cx + r, headY + r)
        paint.style = Paint.Style.FILL
        if (style == AvatarStyle.Robot) {
            paint.shader = LinearGradient(cx - r, headY - r, cx + r, headY + r, soft, accent, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(headRect, r * 0.34f, r * 0.34f, paint)
        } else {
            paint.shader = LinearGradient(cx - r, headY - r, cx + r, headY + r, soft, accent, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, headY, r, paint)
        }
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.012f
        paint.color = withAlpha(Color.WHITE, 90)
        if (style == AvatarStyle.Robot) canvas.drawRoundRect(headRect, r * 0.34f, r * 0.34f, paint)
        else canvas.drawCircle(cx, headY, r, paint)
        paint.style = Paint.Style.FILL

        // Hair or visor accents.
        if (style == AvatarStyle.Muse) {
            paint.color = withAlpha(accent, 190)
            val swoop = Path()
            swoop.moveTo(cx - r * 0.92f, headY - r * 0.35f)
            swoop.quadTo(cx - r * 0.2f, headY - r * 1.18f, cx + r * 0.82f, headY - r * 0.48f)
            swoop.quadTo(cx + r * 0.25f, headY - r * 0.86f, cx - r * 0.92f, headY - r * 0.35f)
            swoop.close()
            canvas.drawPath(swoop, paint)
        }
        if (style == AvatarStyle.Fox) {
            paint.color = withAlpha(soft, 225)
            canvas.drawOval(RectF(cx - r * 0.5f, headY + r * 0.08f, cx + r * 0.5f, headY + r * 0.86f), paint)
        }
        if (style == AvatarStyle.Robot) {
            paint.color = withAlpha(0xFF0F172A.toInt(), 225)
            canvas.drawRoundRect(RectF(cx - r * 0.72f, headY - r * 0.42f, cx + r * 0.72f, headY + r * 0.14f), r * 0.2f, r * 0.2f, paint)
        }
        if (style == AvatarStyle.Bloom) {
            paint.color = withAlpha(0xFFB91C1C.toInt(), 170)
            val leaf = Path()
            leaf.moveTo(cx + r * 0.1f, headY - r * 0.86f)
            leaf.quadTo(cx + r * 0.5f, headY - r * 1.2f, cx + r * 0.72f, headY - r * 0.82f)
            leaf.quadTo(cx + r * 0.42f, headY - r * 0.8f, cx + r * 0.1f, headY - r * 0.86f)
            leaf.close()
            canvas.drawPath(leaf, paint)
        }
        if (style == AvatarStyle.Galaxy) {
            paint.color = withAlpha(accent, 150)
            val band = Path()
            band.moveTo(cx - r * 0.95f, headY - r * 0.42f)
            band.quadTo(cx, headY - r * 1.08f, cx + r * 0.9f, headY - r * 0.36f)
            band.quadTo(cx, headY - r * 0.78f, cx - r * 0.95f, headY - r * 0.42f)
            band.close()
            canvas.drawPath(band, paint)
            paint.color = withAlpha(soft, 230)
            drawSparkle(canvas, cx - r * 0.55f, headY - r * 0.62f, s * 0.03f, sec * 0.4f, paint)
            drawSparkle(canvas, cx + r * 0.48f, headY - r * 0.7f, s * 0.024f, sec * 0.4f, paint)
        }

        // Face geometry.
        val eyeY = headY - r * 0.13f
        val eyeDx = r * 0.36f
        val eyeW = r * 0.17f
        val eyeH = r * 0.22f
        val blink = !reduced && (state == AvatarState.Idle || state == AvatarState.Listening) && (t % 3800L) < 130L
        val closedEyes = state == AvatarState.Paused
        val featureColor = if (style == AvatarStyle.Robot) 0xFFE0F2FE.toInt() else 0xFF1E1B2E.toInt()
        paint.style = Paint.Style.FILL
        paint.color = featureColor

        for (side in intArrayOf(-1, 1)) {
            val ex = cx + side * eyeDx
            val curiousRaise = if (toneCurious && side == -1) -r * 0.05f else 0f
            when {
                closedEyes || blink -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = r * 0.055f
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.color = featureColor
                    canvas.drawLine(ex - eyeW * 0.7f, eyeY + curiousRaise, ex + eyeW * 0.7f, eyeY + curiousRaise, paint)
                    paint.strokeCap = Paint.Cap.BUTT
                    paint.style = Paint.Style.FILL
                }
                toneHappy -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = r * 0.06f
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.color = featureColor
                    val arc = RectF(ex - eyeW * 0.85f, eyeY - eyeH * 0.25f, ex + eyeW * 0.85f, eyeY + eyeH * 0.95f)
                    canvas.drawArc(arc, 200f, 140f, false, paint)
                    paint.strokeCap = Paint.Cap.BUTT
                    paint.style = Paint.Style.FILL
                }
                else -> {
                    val scale = when {
                        toneConcerned -> 0.86f
                        toneSleepy -> 1f - 0.22f * abs(sin(sec * 0.6f)) * (if (reduced) 0.2f else 1f)
                        else -> 1f
                    }
                    val rect = RectF(ex - eyeW * scale, eyeY - eyeH * scale + curiousRaise, ex + eyeW * scale, eyeY + eyeH * scale + curiousRaise)
                    paint.color = featureColor
                    canvas.drawOval(rect, paint)
                    val gx = gazeX.coerceIn(-1f, 1f) * eyeW * 0.42f
                    val gy = gazeY.coerceIn(-1f, 1f) * eyeH * 0.34f
                    if (gx != 0f || gy != 0f) {
                        paint.color = withAlpha(style.soft, 215)
                        canvas.drawCircle(ex + gx, eyeY + gy + curiousRaise, eyeW * 0.36f, paint)
                        paint.color = featureColor
                        canvas.drawCircle(ex + gx * 1.2f, eyeY + gy * 1.2f + curiousRaise, eyeW * 0.2f, paint)
                    }
                    paint.color = withAlpha(Color.WHITE, 220)
                    canvas.drawCircle(ex + gx - eyeW * 0.28f, eyeY + gy - eyeH * 0.3f + curiousRaise, r * 0.035f, paint)
                    paint.color = featureColor
                }
            }
            if (toneConcerned || toneCurious || toneSleepy) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.045f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = featureColor
                val browY = eyeY - eyeH - r * 0.13f + curiousRaise
                val tilt = when {
                    toneConcerned -> if (side == -1) r * 0.07f else -r * 0.07f
                    toneCurious -> if (side == -1) -r * 0.09f else 0f
                    toneSleepy -> if (side == -1) -r * 0.015f else r * 0.015f
                    else -> 0f
                }
                canvas.drawLine(ex - eyeW * 0.8f, browY - tilt, ex + eyeW * 0.8f, browY + tilt, paint)
                paint.strokeCap = Paint.Cap.BUTT
                paint.style = Paint.Style.FILL
            }
        }

        // Cheeks.
        if (toneHappy || state == AvatarState.Speaking) {
            paint.color = withAlpha(0xFFFB7185.toInt(), 90)
            for (side in intArrayOf(-1, 1)) {
                canvas.drawOval(
                    RectF(cx + side * r * 0.58f - r * 0.13f, headY + r * 0.17f, cx + side * r * 0.58f + r * 0.13f, headY + r * 0.33f),
                    paint,
                )
            }
        }

        // Mouth.
        val mouthY = headY + r * 0.36f
        val mouthW = r * 0.38f
        paint.color = if (style == AvatarStyle.Robot) 0xFF0F172A.toInt() else 0xFF1E1B2E.toInt()
        when {
            state == AvatarState.Speaking -> {
                val amp = if (reduced) 0.55f else 0.35f + 0.65f * abs(sin(sec * 10f) * sin(sec * 4.3f + 0.7f))
                val open = r * 0.30f * amp
                paint.style = Paint.Style.FILL
                canvas.drawOval(RectF(cx - mouthW * 0.72f, mouthY - open * 0.35f, cx + mouthW * 0.72f, mouthY + open), paint)
                if (open > r * 0.12f) {
                    paint.color = 0xFFF472B6.toInt()
                    canvas.drawOval(RectF(cx - mouthW * 0.32f, mouthY + open * 0.35f, cx + mouthW * 0.32f, mouthY + open * 0.9f), paint)
                }
            }
            state == AvatarState.Paused -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.05f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(cx - mouthW * 0.55f, mouthY, cx + mouthW * 0.55f, mouthY, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
            toneConcerned || toneSleepy || state == AvatarState.Error -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.055f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(RectF(cx - mouthW, mouthY - r * 0.02f, cx + mouthW, mouthY + r * 0.34f), 205f, 130f, false, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
            toneCurious -> {
                paint.style = Paint.Style.FILL
                canvas.drawOval(RectF(cx - r * 0.085f, mouthY - r * 0.05f, cx + r * 0.085f, mouthY + r * 0.13f), paint)
            }
            toneHappy || state == AvatarState.Listening -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.06f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(RectF(cx - mouthW, mouthY - r * 0.19f, cx + mouthW, mouthY + r * 0.22f), 20f, 140f, false, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
            state == AvatarState.Thinking || state == AvatarState.Acting -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.052f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(cx - mouthW * 0.5f, mouthY, cx + mouthW * 0.5f, mouthY, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
            else -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.055f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(RectF(cx - mouthW * 0.9f, mouthY - r * 0.16f, cx + mouthW * 0.9f, mouthY + r * 0.16f), 30f, 120f, false, paint)
                paint.strokeCap = Paint.Cap.BUTT
            }
        }
        paint.style = Paint.Style.FILL

        if (petK > 0f) {
            val rise = (petAge / 1.2f).coerceIn(0f, 1f)
            paint.style = Paint.Style.FILL
            for (i in 0..2) {
                val hx = cx + (i - 1) * r * 0.58f + sin(petAge * 7f + i * 1.3f) * r * 0.08f
                val hy = headY - r * 1.0f - rise * r * (0.45f + i * 0.12f)
                val hs = r * (0.15f + 0.03f * (i % 2))
                paint.color = withAlpha(0xFFFB7185.toInt(), ((1f - rise) * 255f).toInt())
                drawHeart(canvas, hx, hy, hs, paint)
            }
        }
        if (spinP >= 0f) {
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(0xFFFFE066.toInt(), ((1f - spinP) * 230f).toInt())
            for (i in 0..5) {
                val a = spinP * 5f + i * (PI.toFloat() / 3f)
                drawSparkle(canvas, cx + cos(a) * r * 1.15f, headY + sin(a) * r * 1.15f, s * 0.035f, a, paint)
            }
        }
        if (tickleK > 0f) {
            // Giggles: bright bubbles popping up around the head.
            paint.style = Paint.Style.FILL
            val progress = tickleAge / 1.4f
            for (i in 0..4) {
                val bx = cx + ((i - 2) * r * 0.55f) + sin(tickleAge * 9f + i) * r * 0.08f
                val by = headY - r * (0.75f + ((progress * 1.2f + i * 0.17f) % 1f) * 0.75f)
                val radius = r * 0.09f * (0.6f + 0.4f * ((i + 1) % 2))
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.03f
                paint.color = withAlpha(0xFF7DD3FC.toInt(), ((tickleK) * 220f).toInt())
                canvas.drawCircle(bx, by, radius, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(bx + radius * 0.35f, by - radius * 0.35f, radius * 0.22f, paint)
            }
            paint.style = Paint.Style.FILL
        }
        if (danceK > 0f) {
            // Dancing: little music notes drifting up on both sides.
            val progress = danceAge / 2.4f
            val noteColor = withAlpha(0xFFA78BFA.toInt(), (danceK * 240f).toInt())
            for (i in 0..3) {
                val side = if (i % 2 == 0) -1f else 1f
                val nx = cx + side * r * (1.05f + 0.12f * ((i / 2) % 2)) + sin(danceAge * 5f + i) * r * 0.06f
                val ny = headY - r * 0.3f - ((progress * 1.4f + i * 0.21f) % 1f) * r * 1.15f
                val head = r * 0.085f
                paint.color = noteColor
                canvas.drawOval(RectF(nx - head, ny - head * 0.75f, nx + head, ny + head * 0.75f), paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.035f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(nx + head * 0.9f, ny, nx + head * 0.9f, ny - head * 2.6f, paint)
                canvas.drawLine(nx + head * 0.9f, ny - head * 2.6f, nx + head * 2.1f, ny - head * 1.9f, paint)
                paint.style = Paint.Style.FILL
                paint.strokeCap = Paint.Cap.BUTT
            }
        }
        if (transformed) canvas.restore()
    }

    private fun drawHeart(canvas: Canvas, x: Float, y: Float, size: Float, paint: Paint) {
        val path = Path()
        path.moveTo(x, y + size * 0.75f)
        path.cubicTo(x - size * 1.25f, y - size * 0.1f, x - size * 0.55f, y - size * 0.95f, x, y - size * 0.3f)
        path.cubicTo(x + size * 0.55f, y - size * 0.95f, x + size * 1.25f, y - size * 0.1f, x, y + size * 0.75f)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawOrbit(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        angleBase: Float,
        color: Int,
        size: Float,
        count: Int,
        paint: Paint,
    ) {
        paint.style = Paint.Style.FILL
        for (i in 0 until count) {
            val angle = angleBase + i * (2f * PI.toFloat() / count)
            paint.color = withAlpha(color, 220 - (i % 3) * 50)
            canvas.drawCircle(cx + cos(angle) * radius, cy + sin(angle) * radius, size * (0.018f + (i % 2) * 0.008f), paint)
        }
    }

    private fun drawSparkle(canvas: Canvas, x: Float, y: Float, radius: Float, angle: Float, paint: Paint) {
        val path = Path()
        for (i in 0 until 8) {
            val a = angle + i * (PI.toFloat() / 4f)
            val rr = if (i % 2 == 0) radius else radius * 0.36f
            val px = x + cos(a) * rr
            val py = y + sin(a) * rr
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
}
