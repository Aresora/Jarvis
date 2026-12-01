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
        h.post { begin() }
        return START_NOT_STICKY
    }

    private fun begin() {
        if (!running) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Bus.status?.invoke("На цьому телефоні немає розпізнавання Google. Користуйся режимом Vosk.")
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
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        rec?.startListening(intent)
    }

    override fun onResults(r: Bundle?) {
        errors = 0
        r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { Commands.handle(it) }
        h.postDelayed({ listen() }, 50)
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
            Bus.status?.invoke("Google зупинено: $reason")
            stopSelf()
        } else {
            Bus.status?.invoke("Google: $reason, пробую ще раз")
            h.postDelayed({ begin() }, 1200)
        }
    }

    override fun onReadyForSpeech(p: Bundle?) { Bus.status?.invoke("Слухаю (Google)…") }
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(v: Float) {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(p: Bundle?) {}
    override fun onEvent(t: Int, p: Bundle?) {}

    override fun onDestroy() {
        running = false
        h.removeCallbacksAndMessages(null)
        rec?.destroy()
        super.onDestroy()
    }
}
