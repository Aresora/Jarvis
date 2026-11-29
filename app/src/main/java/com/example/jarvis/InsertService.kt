package com.example.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class InsertService : AccessibilityService() {
    override fun onServiceConnected() { Bus.insert = ::insertText; Bus.open = ::openApp }
    override fun onDestroy() { Bus.insert = null; Bus.open = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun insertText(text: String): Boolean {
        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        // 1) вставка через буфер: поважає позицію курсора
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("jarvis", text))
        if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true
        // 2) запасний варіант: дописати в кінець
        val cur = if (node.isShowingHintText) "" else node.text?.toString() ?: ""
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cur + text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    // свої псевдоніми: що чує розпізнавання -> частина справжньої назви
    private val aliases = mapOf(
        "ватсап" to "whatsapp", "вотсап" to "whatsapp", "ютуб" to "youtube",
        "телеграм" to "telegram", "діскорд" to "discord", "дискорд" to "discord",
        "хром" to "chrome", "гугл" to "google", "налаштування" to "settings",
        "камера" to "camera", "галерея" to "gallery", "календар" to "calendar"
    )

    private val tr = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'ґ' to "g", 'д' to "d", 'е' to "e",
        'є' to "ie", 'ж' to "zh", 'з' to "z", 'и' to "i", 'і' to "i", 'ї' to "i", 'й' to "i",
        'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ю' to "iu", 'я' to "ia", 'ы' to "i", 'э' to "e"
    )

    private fun norm(src: String): String {
        val sb = StringBuilder()
        for (c in src.lowercase()) sb.append(tr[c] ?: if (c.isLetterOrDigit()) c.toString() else "")
        return sb.toString().replace('c', 'k').replace('w', 'v').replace('y', 'i')
            .replace('h', 'g').replace(Regex("(.)\\1+"), "$1")
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    private fun openApp(spoken: String): String? {
        val key = aliases.entries.firstOrNull { spoken.contains(it.key) }?.value ?: spoken
        val q = norm(key)
        if (q.isEmpty()) return null
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        var bestScore = 0.0
        var bestPkg: String? = null
        var bestLabel = ""
        for (ri in packageManager.queryIntentActivities(main, 0)) {
            val label = ri.loadLabel(packageManager).toString()
            val n = norm(label)
            if (n.isEmpty()) continue
            val score = if (n.contains(q) || q.contains(n)) 0.9 + 0.1 * minOf(n.length, q.length) / maxOf(n.length, q.length)
                        else 1.0 - lev(q, n).toDouble() / maxOf(q.length, n.length)
            if (score > bestScore) { bestScore = score; bestPkg = ri.activityInfo.packageName; bestLabel = label }
        }
        if (bestScore < 0.6 || bestPkg == null) return null
        val launch = packageManager.getLaunchIntentForPackage(bestPkg) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pkg = bestPkg
        startActivity(launch)
        Handler(Looper.getMainLooper()).postDelayed({
            val cur = rootInActiveWindow?.packageName?.toString()
            if (cur != pkg) Bus.status?.invoke("Система не пустила «$bestLabel» зі фону. Дозволь «Поверх інших вікон» (кнопка 3) і спливаючі вікна у фоні")
        }, 2000)
        return bestLabel
    }
}
