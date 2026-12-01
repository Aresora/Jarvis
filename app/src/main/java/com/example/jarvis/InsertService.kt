package com.example.jarvis

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class InsertService : AccessibilityService() {
    override fun onServiceConnected() { Bus.svc = this }
    override fun onUnbind(intent: Intent?): Boolean { if (Bus.svc === this) Bus.svc = null; return super.onUnbind(intent) }
    override fun onDestroy() { if (Bus.svc === this) Bus.svc = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    // ---------- текст ----------
    private fun focused(): AccessibilityNodeInfo? =
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    private fun curText(n: AccessibilityNodeInfo): String =
        if (n.isShowingHintText) "" else n.text?.toString() ?: ""

    private fun setText(n: AccessibilityNodeInfo, v: String): Boolean {
        val a = Bundle()
        a.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, v)
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, a)
    }

    fun insertText(text: String): Boolean {
        val node = focused() ?: return false
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("jarvis", text))
        if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true
        return setText(node, curText(node) + text)
    }

    fun clearText(): Boolean {
        val n = focused() ?: return false
        return setText(n, "")
    }

    fun deleteWord(): Boolean {
        val n = focused() ?: return false
        val t = curText(n).trimEnd()
        val i = t.lastIndexOf(' ')
        return setText(n, if (i < 0) "" else t.substring(0, i + 1))
    }

    fun edit(kind: String): Boolean {
        val n = focused() ?: return false
        return when (kind) {
            "all" -> {
                val a = Bundle()
                a.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                a.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, curText(n).length)
                n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, a)
            }
            "copy" -> n.performAction(AccessibilityNodeInfo.ACTION_COPY)
            "cut" -> n.performAction(AccessibilityNodeInfo.ACTION_CUT)
            "paste" -> n.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            else -> false
        }
    }

    // ---------- екран ----------
    fun global(action: Int): Boolean = performGlobalAction(action)

    fun swipe(dir: String): Boolean {
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        val p = Path()
        when (dir) {
            "down" -> { p.moveTo(w * 0.5f, h * 0.72f); p.lineTo(w * 0.5f, h * 0.30f) }
            "up" -> { p.moveTo(w * 0.5f, h * 0.30f); p.lineTo(w * 0.5f, h * 0.72f) }
            "left" -> { p.moveTo(w * 0.85f, h * 0.5f); p.lineTo(w * 0.15f, h * 0.5f) }
            else -> { p.moveTo(w * 0.15f, h * 0.5f); p.lineTo(w * 0.85f, h * 0.5f) }
        }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 300)).build()
        return dispatchGesture(g, null, null)
    }

    fun clickByText(q: String, minScore: Double): String? {
        val root = rootInActiveWindow ?: return null
        val nq = Util.norm(q)
        if (nq.isEmpty()) return null
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0.0
        var bestLabel = ""
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            for (lab in listOf(n.text, n.contentDescription)) {
                val s = lab?.toString() ?: continue
                if (s.isBlank() || s.length > 60) continue
                val sc = Util.score(nq, Util.norm(s))
                if (sc > bestScore) { bestScore = sc; best = n; bestLabel = s }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        val b = best ?: return null
        if (bestScore < minScore) return null
        var t: AccessibilityNodeInfo? = b
        while (t != null && !t.isClickable) t = t.parent
        val target = t ?: b
        return if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) bestLabel else null
    }

    fun send(): Boolean {
        for (w in listOf("надіслати", "відправити", "send", "надсилання")) {
            if (clickByText(w, 0.8) != null) return true
        }
        val n = focused() ?: return false
        if (Build.VERSION.SDK_INT >= 30) {
            return n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return false
    }

    // ---------- застосунки ----------
    fun launch(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { startActivity(i); true } catch (e: Exception) { false }
    }

    fun openApp(spoken: String): String? {
        val key = Util.aliases.entries.firstOrNull { spoken.contains(it.key) }?.value ?: spoken
        val q = Util.norm(key)
        if (q.isEmpty()) return null
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        var bestScore = 0.0
        var bestPkg: String? = null
        var bestLabel = ""
        for (ri in packageManager.queryIntentActivities(main, 0)) {
            val label = ri.loadLabel(packageManager).toString()
            val sc = Util.score(q, Util.norm(label))
            if (sc > bestScore) { bestScore = sc; bestPkg = ri.activityInfo.packageName; bestLabel = label }
        }
        if (bestScore < 0.6 || bestPkg == null) return null
        val pkg: String = bestPkg
        val li = packageManager.getLaunchIntentForPackage(pkg) ?: return null
        if (!launch(li)) return null
        Handler(Looper.getMainLooper()).postDelayed({
            val cur = rootInActiveWindow?.packageName?.toString()
            if (cur != pkg) Bus.status?.invoke("Система не пустила «$bestLabel» зі фону. Дозволь «Поверх інших вікон» (кнопка 3) і спливаючі вікна у фоні")
        }, 2500)
        return bestLabel
    }
}
