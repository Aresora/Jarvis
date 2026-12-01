package com.example.jarvis

import android.app.*
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class GoogleVoiceService : Service(), RecognitionListener {
    private var rec: SpeechRecognizer? = null
    private val h = Handler(Looper.getMainLooper())
    private var running = false
    private var errors = 0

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
        Jarvis.init(applicationContext)
        Overlay.show(this, this)
        Jarvis.speak("Джарвіс на зв'язку. Слухаю вас, сер.")
        h.postDelayed({ begin() }, if (Jarvis.enabled) 2500L else 0L)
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
        listen()
    }

    private fun listen() {
        if (!running) return
        if (Jarvis.busy()) { h.postDelayed({ listen() }, 250); return }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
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
        h.postDelayed({ listen() }, 50)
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
            h.postDelayed({ listen() }, 50)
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

    override fun onReadyForSpeech(p: Bundle?) { Bus.status("Слухаю (Google)…") }
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(t: Int, p: Bundle?) {}

    override fun onDestroy() {
        running = false
        h.removeCallbacksAndMessages(null)
        rec?.destroy()
        Overlay.hide(this)
        super.onDestroy()
    }
}
