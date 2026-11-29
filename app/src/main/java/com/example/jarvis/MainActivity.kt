package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        status = TextView(this).apply { text = "Готово. Спершу ввімкни доступність."; textSize = 16f }
        val b1 = Button(this).apply {
            text = "1. Ввімкнути «Спеціальні можливості»"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val b2 = Button(this).apply {
            text = "2. Старт (Vosk, офлайн)"
            setOnClickListener {
                stopService(Intent(this@MainActivity, GoogleVoiceService::class.java))
                startForegroundService(Intent(this@MainActivity, VoiceService::class.java))
            }
        }
        val b2g = Button(this).apply {
            text = "2. Старт (Google, краще розуміє)"
            setOnClickListener {
                stopService(Intent(this@MainActivity, VoiceService::class.java))
                startForegroundService(Intent(this@MainActivity, GoogleVoiceService::class.java))
            }
        }
        val b3 = Button(this).apply {
            text = "Стоп"
            setOnClickListener {
                stopService(Intent(this@MainActivity, VoiceService::class.java))
                stopService(Intent(this@MainActivity, GoogleVoiceService::class.java))
                status.text = "Зупинено"
            }
        }
        val b4 = Button(this).apply {
            text = "3. Дозволити «Поверх інших вікон»"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        listOf(b1, b4, b2g, b2, b3, status).forEach { root.addView(it) }
        setContentView(root)
        Bus.status = { m -> runOnUiThread { status.text = m } }
    }
}
