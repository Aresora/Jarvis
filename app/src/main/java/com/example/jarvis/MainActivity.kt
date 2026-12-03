package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val onStatus: (String) -> Unit = { m -> runOnUiThread { status.text = m } }

    private fun btn(label: String, onClick: (Button) -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick(this) }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        requestPermissions(arrayOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE
        ), 1)
        Jarvis.init(applicationContext)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 60, 40, 40) }
        val panel = JarvisPanel(this, 200)
        panel.setOnClickListener { Bus.tap?.invoke() }
        root.addView(panel)
        status = TextView(this).apply { text = "Готово. Налаштуй дозволи (кнопки 1, 3, 4) і натисни Старт."; textSize = 16f; setPadding(0, 24, 0, 24) }
        root.addView(status)
        root.addView(btn("1. Ввімкнути «Спеціальні можливості»") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(btn("3. Дозволити «Поверх інших вікон»") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        root.addView(btn("4. Дозволити «Змінювати налаштування» (яскравість)") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        })
        root.addView(btn("2. Старт (Google, краще розуміє)") {
            stopService(Intent(this, WhisperService::class.java))
            startForegroundService(Intent(this, GoogleVoiceService::class.java))
        })
        root.addView(btn("2. Старт (Whisper, найточніший, офлайн)") {
            stopService(Intent(this, GoogleVoiceService::class.java))
            startForegroundService(Intent(this, WhisperService::class.java))
        })
        root.addView(btn("Стоп") {
            stopService(Intent(this, WhisperService::class.java))
            stopService(Intent(this, GoogleVoiceService::class.java))
            status.text = "Зупинено"
        })
        root.addView(btn("Перевірити голос Джарвіса") {
            Jarvis.enabled = true
            Jarvis.speak("Добрий день, сер. Усі системи в нормі.")
        })
        root.addView(btn(if (Overlay.enabled(this)) "Кільце поверх екрана: увімкнено" else "Кільце поверх екрана: вимкнено") { b ->
            val v = !Overlay.enabled(this)
            Overlay.setEnabled(this, v)
            b.text = if (v) "Кільце поверх екрана: увімкнено (діє з наступного Старту)" else "Кільце поверх екрана: вимкнено"
        })
        root.addView(btn(if (Overlay.tapMode(this)) "Режим: по дотику до кільця" else "Режим: постійне слухання") { b ->
            val v = !Overlay.tapMode(this)
            Overlay.setTapMode(this, v)
            b.text = (if (v) "Режим: по дотику до кільця" else "Режим: постійне слухання") + " (діє з наступного Старту)"
        })
        root.addView(TextView(this).apply {
            textSize = 14f
            setPadding(0, 32, 0, 0)
            text = """Команди (можна починати зі слова «Джарвіс»):
• напиши … (кома, крапка, знак питання, новий рядок)
• видали слово / видали все / виділи все / копіюй / встав / надішли
• відкрий … (будь-яка програма)
• натисни … (кнопка за написом на екрані)
• назад, додому, останні, сповіщення, швидкі налаштування
• прокрути вниз / вгору, свайп вліво / вправо
• скріншот, заблокуй екран
• гучніше, тихіше, гучність 50, вимкни звук
• яскравіше, темніше, яскравість 50
• увімкни / вимкни ліхтарик
• пауза, грай, наступна, попередня
• вайфай, блютуз, інтернет (відкриває панель)
• таймер на 5 хвилин, будильник на 7:30
• подзвони … (з контактів)
• знайди … (пошук в інтернеті)
• без голосу / з голосом
• вимкнися (зупинити прослуховування)"""
        })
        setContentView(ScrollView(this).apply { addView(root) })
        Bus.statusL.add(onStatus)
    }

    override fun onDestroy() {
        Bus.statusL.remove(onStatus)
        super.onDestroy()
    }
}
