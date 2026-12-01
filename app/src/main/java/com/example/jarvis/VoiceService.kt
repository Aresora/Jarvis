package com.example.jarvis

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.AssetManager
import android.os.IBinder
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File

class VoiceService : Service(), RecognitionListener {
    private var speech: SpeechService? = null
    private var model: Model? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(ch, "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Jarvis слухає")
            .setContentText("Скажи: «напиши …»")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        Jarvis.init(applicationContext)
        Overlay.show(this, this, false)
        Jarvis.speak("Джарвіс на зв'язку. Слухаю вас, сер.")
        Thread {
            try {
                val dir = File(filesDir, "model-uk")
                if (!File(dir, ".done").exists()) {
                    Bus.status("Розпаковую модель…")
                    copyAssets(assets, "model-uk", dir)
                    File(dir, ".done").createNewFile()
                }
                model = Model(dir.absolutePath)
                speech = SpeechService(Recognizer(model, 16000f), 16000f).also { it.startListening(this) }
                Bus.status("Слухаю. Скажи: «напиши привіт кома як справи»")
            } catch (e: Exception) { Bus.status("Помилка: ${e.message}") }
        }.start()
        return START_NOT_STICKY
    }

    private fun copyAssets(am: AssetManager, path: String, out: File) {
        val list = am.list(path) ?: return
        if (list.isEmpty()) {
            out.parentFile?.mkdirs()
            am.open(path).use { a -> out.outputStream().use { a.copyTo(it) } }
        } else {
            out.mkdirs()
            list.forEach { copyAssets(am, "$path/$it", File(out, it)) }
        }
    }

    private fun handle(json: String) {
        if (Jarvis.busy()) return
        val text = JSONObject(json).optString("text")
        if (text.isNotEmpty()) Bus.heard(text)
        Commands.handle(listOf(text))
    }

    override fun onResult(h: String?) { h?.let(::handle) }
    override fun onFinalResult(h: String?) { h?.let(::handle) }
    override fun onPartialResult(h: String?) {
        if (h == null || Jarvis.busy()) return
        val p = JSONObject(h).optString("partial")
        if (p.isNotEmpty()) { Bus.heard(p); Bus.level(0.6f) }
    }
    override fun onError(e: Exception?) { Bus.status("Помилка: ${e?.message}") }
    override fun onTimeout() {}

    override fun onDestroy() {
        Overlay.hide(this)
        speech?.stop(); speech?.shutdown(); model?.close()
        super.onDestroy()
    }
}
