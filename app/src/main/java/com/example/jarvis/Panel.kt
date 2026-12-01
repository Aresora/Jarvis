package com.example.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class RingView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cyan = 0xFF00E5FF.toInt()
    private val n = 64
    private val phase = FloatArray(n) { (Math.random() * 6.28).toFloat() }
    private var target = 0f
    private var level = 0f
    private var t = 0f

    fun pulse(v: Float) { target = v.coerceIn(0f, 1f) }

    override fun onDraw(c: Canvas) {
        t += 0.05f
        level += (target - level) * 0.25f
        target *= 0.96f
        val talk = if (Jarvis.speaking) 0.4f + 0.3f * (0.5f + 0.5f * sin(t * 7f)) else 0f
        val lv = max(level, talk)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) * 0.55f
        fill.color = cyan
        fill.alpha = (20 + 60 * lv).toInt()
        c.drawCircle(cx, cy, r * (0.92f + 0.08f * lv), fill)
        paint.color = cyan
        paint.strokeWidth = r * 0.05f
        paint.alpha = 120
        c.drawCircle(cx, cy, r, paint)
        paint.strokeWidth = r * 0.055f
        for (i in 0 until n) {
            val a = (2.0 * PI * i / n).toFloat()
            val wob = 0.5f + 0.5f * sin(t * (1.5f + (i % 5) * 0.45f) + phase[i])
            val len = r * (0.05f + 0.6f * lv * (0.3f + 0.7f * wob))
            val r0 = r * 1.12f
            paint.alpha = (110 + 145 * lv).toInt().coerceIn(0, 255)
            c.drawLine(cx + cos(a) * r0, cy + sin(a) * r0, cx + cos(a) * (r0 + len), cy + sin(a) * (r0 + len), paint)
        }
        postInvalidateOnAnimation()
    }
}

class JarvisPanel(ctx: Context, ringDp: Int, private val showText: Boolean = true) : LinearLayout(ctx) {
    private val ring = RingView(ctx)
    private val heardV = TextView(ctx)
    private val replyV = TextView(ctx)
    private val ui = Handler(Looper.getMainLooper())
    private val textOnly = ringDp == 0

    private val clear = Runnable {
        heardV.text = ""; replyV.text = ""
        if (textOnly) visibility = GONE
    }
    private val onLevel: (Float) -> Unit = { v -> ring.pulse(v) }
    private val onHeard: (String) -> Unit = { s ->
        ui.post {
            heardV.text = s
            replyV.text = ""
            if (textOnly) visibility = VISIBLE
            ui.removeCallbacks(clear)
            ui.postDelayed(clear, 5000)
        }
    }
    private val onReply: (String) -> Unit = { s ->
        ui.post {
            replyV.text = s
            if (textOnly) visibility = VISIBLE
            ui.removeCallbacks(clear)
            ui.postDelayed(clear, 5000)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val d = resources.displayMetrics.density
        background = GradientDrawable().apply { setColor(0xCC050B14.toInt()); cornerRadius = 28 * d }
        setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
        if (ringDp > 0) addView(ring, LayoutParams((ringDp * d).toInt(), (ringDp * d).toInt()))
        if (showText) {
            heardV.apply { setTextColor(Color.WHITE); textSize = 17f; gravity = Gravity.CENTER; maxLines = 3; maxWidth = (300 * d).toInt() }
            replyV.apply { setTextColor(0xFF00E5FF.toInt()); textSize = 15f; gravity = Gravity.CENTER; maxLines = 3; maxWidth = (300 * d).toInt() }
            addView(heardV, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(replyV, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        if (textOnly) visibility = GONE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Bus.levelL.add(onLevel)
        if (showText) { Bus.heardL.add(onHeard); Bus.replyL.add(onReply) }
    }

    override fun onDetachedFromWindow() {
        Bus.levelL.remove(onLevel); Bus.heardL.remove(onHeard); Bus.replyL.remove(onReply)
        ui.removeCallbacks(clear)
        super.onDetachedFromWindow()
    }
}
