package com.example.jarvis

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager

object Overlay {
    private var panel: JarvisPanel? = null
    private var owner: Any? = null

    fun enabled(ctx: Context): Boolean = ctx.getSharedPreferences("jarvis", 0).getBoolean("overlay", true)
    fun setEnabled(ctx: Context, v: Boolean) { ctx.getSharedPreferences("jarvis", 0).edit().putBoolean("overlay", v).apply() }

    fun show(ctx: Context, who: Any) {
        owner = who
        if (panel != null) return
        val app = ctx.applicationContext
        if (!Settings.canDrawOverlays(app) || !enabled(app)) return
        val d = app.resources.displayMetrics.density
        val p = JarvisPanel(app, 150)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = (96 * d).toInt()
        try {
            app.getSystemService(WindowManager::class.java).addView(p, lp)
            panel = p
        } catch (e: Exception) { }
    }

    fun hide(who: Any) {
        if (owner !== who) return
        owner = null
        val p = panel ?: return
        try { p.context.getSystemService(WindowManager::class.java).removeView(p) } catch (e: Exception) { }
        panel = null
    }
}
