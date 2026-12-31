// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.a11y

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as Params
import gg.neighbor.musedive.Approval
import gg.neighbor.musedive.R
import gg.neighbor.musedive.link.MuseLinkService
import gg.neighbor.musedive.museDive
import gg.neighbor.musedive.talk.TalkTrigger
import gg.neighbor.musedive.ui.MainActivity
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * A chat bubble that floats over other apps (an accessibility overlay, like the avatar): a small round handle
 * that opens into a card with Muse's last exchange, the work in progress, and one-tap controls — Talk (or
 * Interject while Muse works), Stop, Stop voice, and Allow / Deny when a guarded action waits for the owner.
 * The idea comes from phone agents that keep control visible while the owner is in another app (BigBirdUI's
 * "stop / I'll take over", DeftHand's progress island, Open-AutoGLM's confirmation of sensitive steps).
 */
internal class MuseChatBubble(private val service: PilotAccessibilityService) : View(service) {
    private val app = service.museDive
    private val wm = service.getSystemService(WindowManager::class.java)
    private val display = DisplayInfo(service)
    private val position = service.getSharedPreferences("bubble_position", Context.MODE_PRIVATE)
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private var fx = position.getFloat("x", 1f)
    private var fy = position.getFloat("y", .32f)

    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())
    private val screen = MutableStateFlow(true)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screen.value = intent.action != Intent.ACTION_SCREEN_OFF &&
                !service.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        }
    }
    private val flagsBase = Params.FLAG_NOT_FOCUSABLE or Params.FLAG_NOT_TOUCH_MODAL
    private val params = Params(0, 0, Params.TYPE_ACCESSIBILITY_OVERLAY, flagsBase, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.START
        title = "MuseDive chat bubble"
    }
    private val collapsedSize = dp(54)
    private val expandedW = dp(304)

    private var expanded = false
    private var heard = ""
    private var reply = ""
    private var working = false
    private var speaking = false
    private var approval: Approval? = null
    private var steps = 0
    private var blocks: List<Block> = emptyList()
    private var hits: List<Hit> = emptyList()
    private var contentHeight = 0
    private var lastReply = ""
    private var lastApprovalId = -1
    private var wasWorking = false
    private var workStart = Long.MAX_VALUE
    private var lastTouch = 0L

    private var violet = false
    private var cSurface = 0
    private var cKey = 0
    private var cInk = 0
    private var cInk2 = 0
    private var cHairline = 0
    private var cAccent = 0
    private var cOnAccent = 0
    private val cStop = 0xFFF03A2E.toInt()
    private val cAllow = 0xFF21854D.toInt()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private class Block(
        val layout: StaticLayout, val box: RectF, val fill: Int, val stroke: Int, val padX: Float, val padY: Float,
    )
    private class Hit(
        val label: String, val fill: Int, val text: Int, val outline: Int, val box: RectF, val onTap: () -> Unit,
    )
    private class BtnSpec(val label: String, val fill: Int, val text: Int, val outline: Int, val onTap: () -> Unit)

    private var tickerOn = false
    private val ticker = object : Runnable {
        override fun run() {
            invalidate()
            if (tickerOn) main.postDelayed(this, 1_000L)
        }
    }
    private val autoCollapse = Runnable {
        if (approval == null) {
            if (SystemClock.uptimeMillis() - lastTouch < AUTO_COLLAPSE_MS) scheduleCollapse() else setExpanded(false)
        }
    }

    fun start() {
        screen.value = service.getSystemService(PowerManager::class.java).isInteractive &&
            !service.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        service.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        lastReply = app.status.reply.value
        theme()
        val base = combine(app.prefs.agreed, app.pairing.paired, MuseLinkService.running) { agreed, paired, running ->
            agreed && paired && running
        }
        val visible = combine(base, app.status.appInFront, app.prefs.policy, app.prefs.chatBubble) { ok, front, policy, bubble ->
            ok && !front && !policy.paused && bubble
        }
        val turn = combine(app.status.heard, app.status.reply, app.status.working) { h, r, w -> Triple(h, r, w) }
        val extra = combine(app.status.speaking, app.status.approval) { sp, ap -> Pair(sp, ap) }
        scope.launch {
            combine(visible, screen, turn, extra) { show, awake, t, e ->
                if (!show || !awake) {
                    hide()
                } else {
                    val nowWorking = t.third
                    if (nowWorking && !wasWorking) workStart = SystemClock.uptimeMillis()
                    if (!nowWorking) workStart = Long.MAX_VALUE
                    wasWorking = nowWorking
                    val count = if (nowWorking) {
                        app.status.trace.entries.value.count { it.atMs >= workStart - START_SLACK_MS }
                    } else 0
                    render(t.first, t.second, nowWorking, e.first, e.second, count)
                }
            }.collect {}
        }
    }

    fun stop() {
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        runCatching { service.unregisterReceiver(receiver) }
        hide()
    }

    private fun theme() {
        violet = app.prefs.violet.value
        if (violet) {
            cSurface = 0xFFF2EEFF.toInt(); cKey = 0xFFFFFFFF.toInt(); cInk = 0xFF191733.toInt()
            cInk2 = 0xFF4E4A72.toInt(); cHairline = 0xFFC6B9F2.toInt(); cAccent = 0xFF5B4BD6.toInt()
            cOnAccent = Color.WHITE
        } else {
            cSurface = 0xFFEFEFEC.toInt(); cKey = 0xFFF7F7F5.toInt(); cInk = 0xFF111111.toInt()
            cInk2 = 0xFF535351.toInt(); cHairline = 0xFFCBCBC6.toInt(); cAccent = 0xFFFF5B14.toInt()
            cOnAccent = 0xFF111111.toInt()
        }
    }

    private fun render(h: String, r: String, w: Boolean, sp: Boolean, ap: Approval?, st: Int) {
        theme()
        val before = approval
        heard = h
        reply = r
        working = w
        speaking = sp
        approval = ap
        steps = st
        contentDescription = service.getString(R.string.bubble_desc)
        if (r.isBlank()) lastReply = ""
        else if (r != lastReply) {
            lastReply = r
            setExpanded(true)
            scheduleCollapse()
        }
        if (ap != null && ap.id != lastApprovalId) {
            lastApprovalId = ap.id
            setExpanded(true)
            main.removeCallbacks(autoCollapse)
        }
        if (ap == null && before != null) {
            lastApprovalId = -1
            if (expanded) scheduleCollapse()
        }
        if (parent == null) {
            applySize()
            runCatching { wm.addView(this, params) }
        }
        if (w != tickerOn) {
            tickerOn = w
            main.removeCallbacks(ticker)
            if (w) main.postDelayed(ticker, 1_000L)
        }
        requestLayout()
        invalidate()
    }

    private fun hide() {
        main.removeCallbacks(autoCollapse)
        tickerOn = false
        main.removeCallbacks(ticker)
        if (parent != null) runCatching { wm.removeViewImmediate(this) }
        expanded = false
        blocks = emptyList()
        hits = emptyList()
    }

    private fun applySize() {
        if (expanded) {
            params.width = expandedW
            params.height = Params.WRAP_CONTENT
        } else {
            params.width = collapsedSize
            params.height = collapsedSize
        }
        if (parent != null) runCatching { wm.updateViewLayout(this, params) }
    }

    private fun setExpanded(value: Boolean) {
        if (expanded == value) {
            invalidate()
            return
        }
        expanded = value
        blocks = emptyList()
        hits = emptyList()
        applySize()
        requestLayout()
        invalidate()
    }

    private fun scheduleCollapse() {
        main.removeCallbacks(autoCollapse)
        main.postDelayed(autoCollapse, AUTO_COLLAPSE_MS)
    }

    private fun fit() {
        val size = display.sizePx()
        val w = if (expanded) expandedW else collapsedSize
        val h = if (expanded) contentHeight.coerceAtLeast(dp(60)) else collapsedSize
        val roomW = (size.x - w - dp(16)).coerceAtLeast(1)
        val roomH = (size.y - h - dp(16)).coerceAtLeast(1)
        val x = dp(8) + (fx * roomW).toInt()
        val y = dp(8) + (fy * roomH).toInt()
        if (x != params.x || y != params.y) {
            params.x = x
            params.y = y
            if (parent != null) runCatching { wm.updateViewLayout(this, params) }
        }
    }

    private fun place(dx: Float = 0f, dy: Float = 0f) {
        val size = display.sizePx()
        val w = if (expanded) expandedW else collapsedSize
        val h = if (expanded) contentHeight.coerceAtLeast(dp(60)) else collapsedSize
        val roomW = (size.x - w - dp(16)).coerceAtLeast(1)
        val roomH = (size.y - h - dp(16)).coerceAtLeast(1)
        if (dx != 0f || dy != 0f) {
            fx = (fx + dx / roomW).coerceIn(0f, 1f)
            fy = (fy + dy / roomH).coerceIn(0f, 1f)
            position.edit().putFloat("x", fx).putFloat("y", fy).apply()
        }
        params.x = dp(8) + (fx * roomW).toInt()
        params.y = dp(8) + (fy * roomH).toInt()
        if (parent != null) runCatching { wm.updateViewLayout(this, params) }
    }

    /** After a drag, slide to the nearer side and stick there (DSH-Mobile's edge-hugging bubble). */
    private fun snapToEdge() {
        fx = if (fx < .5f) 0f else 1f
        position.edit().putFloat("x", fx).apply()
        place()
    }

    private var x0 = 0f
    private var y0 = 0f
    private var moving = false
    private val slop = ViewConfiguration.get(service).scaledTouchSlop

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = event.rawX
                y0 = event.rawY
                moving = false
                lastTouch = SystemClock.uptimeMillis()
                main.removeCallbacks(autoCollapse)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - x0
                val dy = event.rawY - y0
                if (!moving && dx * dx + dy * dy > slop * slop) moving = true
                if (moving) {
                    place(dx, dy)
                    x0 = event.rawX
                    y0 = event.rawY
                }
            }
            MotionEvent.ACTION_UP -> {
                lastTouch = SystemClock.uptimeMillis()
                if (moving) {
                    moving = false
                    snapToEdge()
                    scheduleCollapse()
                } else tap(event.x, event.y)
            }
            MotionEvent.ACTION_CANCEL -> {
                moving = false
                scheduleCollapse()
            }
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        if (!expanded) {
            setExpanded(true)
            scheduleCollapse()
            return
        }
        for (hit in hits) {
            if (hit.box.contains(x, y)) {
                main.removeCallbacks(autoCollapse)
                hit.onTap()
                return
            }
        }
        openApp()
    }

    private fun openApp() {
        runCatching {
            service.startActivity(
                Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    private fun buttonSpecs(): List<BtnSpec> {
        val list = mutableListOf<BtnSpec>()
        val ap = approval
        if (ap != null) {
            list += BtnSpec(service.getString(R.string.bubble_allow), cAllow, Color.WHITE, 0) {
                app.approvals.answer(true)
            }
            list += BtnSpec(service.getString(R.string.bubble_allow_all), cKey, cAllow, cAllow) {
                app.approvals.answerAll()
            }
            list += BtnSpec(service.getString(R.string.bubble_deny), cStop, Color.WHITE, 0) {
                app.approvals.answer(false)
            }
            return list
        }
        val talk = if (working) R.string.bubble_interject else R.string.bubble_talk
        list += BtnSpec(service.getString(talk), cAccent, cOnAccent, 0) {
            TalkTrigger.press(service)
            setExpanded(false)
        }
        if (working) {
            list += BtnSpec(service.getString(R.string.bubble_stop), cKey, cStop, cStop) {
                MuseLinkService.instance?.stopWork()
            }
        } else if (speaking) {
            list += BtnSpec(service.getString(R.string.bubble_stop_voice), cKey, cStop, cStop) {
                MuseLinkService.instance?.talk?.stopSpeech()
            }
        }
        return list
    }

    private fun elapsed(): String {
        if (!working || workStart == Long.MAX_VALUE) return ""
        val secs = ((SystemClock.uptimeMillis() - workStart) / 1_000L).coerceAtLeast(0)
        return "%d:%02d".format(secs / 60, secs % 60)
    }

    private fun statusText(): String = when {
        approval != null -> service.getString(R.string.bubble_status_ok)
        working && steps > 0 -> service.getString(R.string.bubble_status_steps_time, steps, elapsed())
        working -> service.getString(R.string.bubble_status_working_time, elapsed())
        speaking -> service.getString(R.string.bubble_status_speaking)
        else -> ""
    }

    private fun wrap(text: String, sp: Float, color: Int, width: Int, maxLines: Int): StaticLayout {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sp * scaled
            this.color = color
            typeface = Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun maxLineWidth(layout: StaticLayout): Float {
        var w = 0f
        for (i in 0 until layout.lineCount) w = maxOf(w, layout.getLineWidth(i))
        return w
    }

    private fun buttonWidth(label: String): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 12.5f * scaled
            typeface = Typeface.DEFAULT_BOLD
        }
        return p.measureText(label) + dpf(28f)
    }

    private fun tint(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        theme()
        if (!expanded) {
            blocks = emptyList()
            hits = emptyList()
            contentHeight = collapsedSize
            setMeasuredDimension(collapsedSize, collapsedSize)
            fit()
            return
        }
        val w = expandedW
        val pad = dpf(14f)
        val inner = w - pad * 2
        var y = pad + dpf(18f) + dpf(8f)
        val list = mutableListOf<Block>()
        if (heard.isNotBlank()) {
            val lay = wrap(service.getString(R.string.home_you, heard), 13f, cInk, (inner - dpf(20f)).toInt(), 2)
            val bw = maxLineWidth(lay).coerceAtMost(inner - dpf(20f)) + dpf(20f)
            val bh = lay.height + dpf(14f)
            val x = pad + inner - bw
            list += Block(lay, RectF(x, y, x + bw, y + bh), tint(cAccent, 0x24), 0, dpf(10f), dpf(7f))
            y += bh + dpf(6f)
        }
        if (reply.isNotBlank()) {
            val lay = wrap(reply, 13.5f, cInk, (inner - dpf(20f)).toInt(), 6)
            val bw = maxLineWidth(lay).coerceAtMost(inner - dpf(20f)) + dpf(20f)
            val bh = lay.height + dpf(14f)
            list += Block(lay, RectF(pad, y, pad + bw, y + bh), cKey, cHairline, dpf(10f), dpf(7f))
            y += bh + dpf(6f)
        }
        approval?.let { ap ->
            val lay = wrap(service.getString(R.string.bubble_needs_ok, ap.summary), 12.5f, cInk, (inner - dpf(20f)).toInt(), 3)
            val bh = lay.height + dpf(12f)
            list += Block(lay, RectF(pad, y, w - pad, y + bh), tint(cStop, 0x22), cStop, dpf(10f), dpf(6f))
            y += bh + dpf(6f)
        }
        blocks = list
        val hitList = mutableListOf<Hit>()
        val specs = buttonSpecs()
        if (specs.isNotEmpty()) {
            y += dpf(2f)
            val btnH = dpf(34f)
            val gapX = dpf(8f)
            val gapY = dpf(8f)
            var rx = pad
            var rowY = y
            for (spec in specs) {
                val bw = buttonWidth(spec.label)
                if (rx > pad && rx + bw > pad + inner) {
                    rx = pad
                    rowY += btnH + gapY
                }
                hitList += Hit(spec.label, spec.fill, spec.text, spec.outline, RectF(rx, rowY, rx + bw, rowY + btnH), spec.onTap)
                rx += bw + gapX
            }
            y = rowY + btnH
        }
        hits = hitList
        contentHeight = (y + pad).toInt().coerceAtLeast(dp(60))
        setMeasuredDimension(w, contentHeight)
        fit()
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        fit()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (expanded) drawExpanded(canvas) else drawCollapsed(canvas)
    }

    private fun drawCollapsed(canvas: Canvas) {
        val s = width.toFloat()
        val cx = s / 2f
        val cy = s / 2f
        val r = s / 2f - dpf(2f)
        fillPaint.color = cSurface
        canvas.drawCircle(cx, cy, r, fillPaint)
        strokePaint.color = cHairline
        strokePaint.strokeWidth = dpf(1.2f)
        canvas.drawCircle(cx, cy, r, strokePaint)
        // A speech bubble with three dots.
        val bw = s * 0.50f
        val bh = s * 0.34f
        val left = cx - bw / 2f
        val top = cy - bh / 2f - s * 0.03f
        fillPaint.color = cAccent
        canvas.drawRoundRect(left, top, left + bw, top + bh, bh * 0.34f, bh * 0.34f, fillPaint)
        val tail = Path().apply {
            moveTo(left + bw * 0.24f, top + bh - dpf(1f))
            lineTo(left + bw * 0.18f, top + bh + s * 0.12f)
            lineTo(left + bw * 0.44f, top + bh - dpf(1f))
            close()
        }
        canvas.drawPath(tail, fillPaint)
        fillPaint.color = cOnAccent
        val dr = s * 0.034f
        for (i in -1..1) canvas.drawCircle(cx + i * s * 0.12f, top + bh / 2f, dr, fillPaint)
        val badge = when {
            approval != null -> cStop
            working || speaking -> cAccent
            else -> 0
        }
        if (badge != 0) {
            fillPaint.color = cSurface
            canvas.drawCircle(s - dpf(11f), dpf(11f), dpf(7.5f), fillPaint)
            fillPaint.color = badge
            canvas.drawCircle(s - dpf(11f), dpf(11f), dpf(5f), fillPaint)
        }
    }

    private fun drawExpanded(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        fillPaint.color = cSurface
        canvas.drawRoundRect(0f, 0f, w, h, dpf(20f), dpf(20f), fillPaint)
        strokePaint.color = cHairline
        strokePaint.strokeWidth = dpf(1.2f)
        canvas.drawRoundRect(0f, 0f, w, h, dpf(20f), dpf(20f), strokePaint)
        val pad = dpf(14f)
        val dot = when {
            approval != null -> cStop
            working || speaking -> cAccent
            else -> cAllow
        }
        fillPaint.color = dot
        canvas.drawCircle(pad + dpf(5f), pad + dpf(8.5f), dpf(4f), fillPaint)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.textSize = 11f * scaled
        textPaint.color = cInk2
        canvas.drawText(service.getString(R.string.app_name).uppercase(), pad + dpf(14f), pad + dpf(12f), textPaint)
        val status = statusText()
        if (status.isNotEmpty()) {
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.color = if (approval != null) cStop else cInk2
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(status, w - pad, pad + dpf(12f), textPaint)
        }
        for (b in blocks) {
            fillPaint.color = b.fill
            canvas.drawRoundRect(b.box, dpf(14f), dpf(14f), fillPaint)
            if (b.stroke != 0) {
                strokePaint.color = b.stroke
                strokePaint.strokeWidth = dpf(1f)
                canvas.drawRoundRect(b.box, dpf(14f), dpf(14f), strokePaint)
            }
            canvas.save()
            canvas.translate(b.box.left + b.padX, b.box.top + b.padY)
            b.layout.draw(canvas)
            canvas.restore()
        }
        for (hit in hits) {
            val rr = hit.box
            val radius = rr.height() / 2f
            if (hit.outline != 0) {
                fillPaint.color = cKey
                canvas.drawRoundRect(rr, radius, radius, fillPaint)
                strokePaint.color = hit.outline
                strokePaint.strokeWidth = dpf(1.2f)
                canvas.drawRoundRect(rr, radius, radius, strokePaint)
            } else {
                fillPaint.color = hit.fill
                canvas.drawRoundRect(rr, radius, radius, fillPaint)
            }
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.textSize = 12.5f * scaled
            textPaint.color = hit.text
            canvas.drawText(hit.label, rr.centerX(), rr.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()
    private fun dpf(v: Float): Float = v * density

    private companion object {
        /** How long an answer bubble stays open after a reply or a touch. */
        const val AUTO_COLLAPSE_MS = 10_000L
        /** The first command of a job may be logged a moment before the working flag flips. */
        const val START_SLACK_MS = 1_500L
    }
}
