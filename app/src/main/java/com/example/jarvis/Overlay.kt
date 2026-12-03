package com.example.jarvis

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager

object Overlay {
    private var ringP: JarvisPanel? = null
    private var textP: JarvisPanel? = null
    private var owner: Any? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", 0)
    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean("overlay", true)
    fun setEnabled(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("overlay", v).apply() }
    fun tapMode(ctx: Context): Boolean = prefs(ctx).getBoolean("tap", true)
    fun setTapMode(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("tap", v).apply() }

    // touchable = кільце реагує на дотик (режим «торкнись і говори»)
    fun show(ctx: Context, who: Any, touchable: Boolean) {
        owner = who
        removeAll()
        val app = ctx.applicationContext
        if (!Settings.canDrawOverlays(app) || !enabled(app)) return
        val d = app.resources.displayMetrics.density
        val wm = app.getSystemService(WindowManager::class.java)
        val untouch = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val ringFlags = if (touchable) WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE else untouch

        val ring = JarvisPanel(app, 110, false)
        ring.setOnClickListener { Bus.tap?.invoke() }
        val lpRing = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, ringFlags, PixelFormat.TRANSLUCENT)
        lpRing.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lpRing.y = (56 * d).toInt()

        val text = JarvisPanel(app, 0, true)
        val lpText = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, untouch, PixelFormat.TRANSLUCENT)
        lpText.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lpText.y = (190 * d).toInt()

        try { wm.addView(ring, lpRing); ringP = ring } catch (e: Exception) { }
        try { wm.addView(text, lpText); textP = text } catch (e: Exception) { }
    }

    fun hide(who: Any) {
        if (owner !== who) return
        owner = null
        removeAll()
    }

    private fun removeAll() {
        for (p in listOf(ringP, textP)) {
            if (p == null) continue
            try { p.context.getSystemService(WindowManager::class.java).removeView(p) } catch (e: Exception) { }
        }
        ringP = null
        textP = null
    }
}
