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

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        requestPermissions(arrayOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE
        ), 1)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 80, 40, 40) }
        status = TextView(this).apply { text = "Готово. Спершу налаштуй дозволи (кнопки 1, 3, 4)."; textSize = 17f; setPadding(0, 0, 0, 24) }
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
            stopService(Intent(this, VoiceService::class.java))
            startForegroundService(Intent(this, GoogleVoiceService::class.java))
        })
        root.addView(btn("2. Старт (Vosk, офлайн)") {
            stopService(Intent(this, GoogleVoiceService::class.java))
            startForegroundService(Intent(this, VoiceService::class.java))
        })
        root.addView(btn("Стоп") {
            stopService(Intent(this, VoiceService::class.java))
            stopService(Intent(this, GoogleVoiceService::class.java))
            status.text = "Зупинено"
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
• вимкнися (зупинити прослуховування)"""
        })
        setContentView(ScrollView(this).apply { addView(root) })
        Bus.status = { m -> runOnUiThread { status.text = m } }
    }
}
