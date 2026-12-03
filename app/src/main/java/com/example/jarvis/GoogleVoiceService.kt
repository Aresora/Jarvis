package com.example.jarvis

import android.app.*
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class GoogleVoiceService : Service(), RecognitionListener {
    private var rec: SpeechRecognizer? = null
    private val h = Handler(Looper.getMainLooper())
    private var running = false
    private var errors = 0
    private var tap = true
    private val tapAction: () -> Unit = { h.post { if (running && !Jarvis.busy()) listen() } }
    private var hintList: ArrayList<String>? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(ch, "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Jarvis слухає (Google)")
            .setContentText("Скажи команду. Щоб вимкнути: «вимкнися»")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        running = true
        errors = 0
        tap = Overlay.tapMode(this)
        Jarvis.init(applicationContext)
        Overlay.show(this, this, tap)
        Bus.tap = if (tap) tapAction else null
        Jarvis.speak(if (tap) "Джарвіс на зв'язку. Торкніться кільця, сер." else "Джарвіс на зв'язку. Слухаю вас, сер.")
        h.postDelayed({ begin() }, if (Jarvis.enabled) 2500L else 0L)
        if (tap) Bus.status("Торкнись кільця й говори")
        return START_NOT_STICKY
    }

    private fun begin() {
        if (!running) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Bus.status("На цьому телефоні немає розпізнавання Google. Користуйся режимом Vosk.")
            return
        }
        rec?.destroy()
        val gPkg = "com.google.android.googlequicksearchbox"
        val hasGoogle = try { packageManager.getPackageInfo(gPkg, 0); true } catch (e: Exception) { false }
        rec = (if (hasGoogle)
            SpeechRecognizer.createSpeechRecognizer(this,
                ComponentName(gPkg, "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"))
        else SpeechRecognizer.createSpeechRecognizer(this)).also { it.setRecognitionListener(this) }
        if (!tap) listen()
    }

    private fun hints(): ArrayList<String> {
        hintList?.let { return it }
        val l = arrayListOf("відкрий", "запусти", "натисни", "напиши", "назад", "додому", "прокрути вниз",
            "прокрути вгору", "скріншот", "гучніше", "тихіше", "ліхтарик", "пауза", "наступна", "таймер",
            "будильник", "подзвони", "знайди", "вимкнися", "надішли", "видали слово", "Джарвіс")
        try {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            for (ri in packageManager.queryIntentActivities(main, 0)) l.add(ri.loadLabel(packageManager).toString())
        } catch (e: Exception) { }
        val out = ArrayList(l.distinct().take(200))
        hintList = out
        return out
    }

    private fun listen() {
        if (!running) return
        if (rec == null) { begin(); if (!tap || rec == null) return }
        if (Jarvis.busy()) { h.postDelayed({ listen() }, 250); return }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, hints())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        rec?.startListening(intent)
    }

    override fun onResults(r: Bundle?) {
        errors = 0
        val list = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (list != null && list.isNotEmpty() && !Jarvis.busy()) {
            Bus.heard(list[0])
            Commands.handle(list)
        }
        if (tap) Bus.status("Торкнись кільця й говори") else h.postDelayed({ listen() }, 50)
    }

    override fun onPartialResults(p: Bundle?) {
        if (Jarvis.busy()) return
        val s = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (!s.isNullOrEmpty()) Bus.heard(s)
    }

    override fun onRmsChanged(v: Float) {
        if (!Jarvis.busy()) Bus.level(((v + 2f) / 12f).coerceIn(0f, 1f))
    }

    override fun onError(e: Int) {
        if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            if (tap) Bus.status("Не розчув. Торкнись кільця ще раз") else h.postDelayed({ listen() }, 50)
            return
        }
        if (tap) {
            Bus.status("Google: помилка $e. Торкнись кільця ще раз")
            if (e == 5 || e == 8) { rec?.destroy(); rec = null }
            return
        }
        errors++
        val reason = when (e) {
            12, 13 -> "мова недоступна: перевір інтернет або завантаж українську в налаштуваннях Google"
            9 -> "немає дозволу на мікрофон"
            1, 2 -> "проблема з мережею, перевір інтернет"
            else -> "код $e"
        }
        if (errors >= 4 || e == 9 || e == 12 || e == 13) {
            running = false
            Bus.status("Google зупинено: $reason")
            stopSelf()
        } else {
            Bus.status("Google: $reason, пробую ще раз")
            h.postDelayed({ begin() }, 1200)
        }
    }

    override fun onReadyForSpeech(p: Bundle?) {
        Bus.status(if (tap) "Говори…" else "Слухаю (Google)…")
        if (tap) {
            try {
                getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) { }
        }
    }
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(t: Int, p: Bundle?) {}

    override fun onDestroy() {
        running = false
        h.removeCallbacksAndMessages(null)
        rec?.destroy()
        if (Bus.tap === tapAction) Bus.tap = null
        Overlay.hide(this)
        super.onDestroy()
    }
}
