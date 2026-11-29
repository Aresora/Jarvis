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
        Thread {
            try {
                val dir = File(filesDir, "model-uk")
                if (!File(dir, ".done").exists()) {
                    Bus.status?.invoke("Розпаковую модель…")
                    copyAssets(assets, "model-uk", dir)
                    File(dir, ".done").createNewFile()
                }
                model = Model(dir.absolutePath)
                speech = SpeechService(Recognizer(model, 16000f), 16000f).also { it.startListening(this) }
                Bus.status?.invoke("Слухаю. Скажи: «напиши привіт кома як справи»")
            } catch (e: Exception) { Bus.status?.invoke("Помилка: ${e.message}") }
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
        val t = JSONObject(json).optString("text").trim()
        if (t.isEmpty()) return
        if (t.startsWith("напиши ")) {
            var b = " " + t.removePrefix("напиши ")
            b = b.replace(" кома", ",").replace(" крапка", ".")
                .replace(" знак питання", "?").replace(" знак оклику", "!")
                .replace(" новий рядок", "\n").trim()
            b = b.replaceFirstChar { it.uppercase() } + " "
            val ok = Bus.insert?.invoke(b) ?: false
            Bus.status?.invoke(if (ok) "Вставлено: $b" else "Немає активного поля або не ввімкнено «Спеціальні можливості»")
        } else if (t.startsWith("відкрий ") || t.startsWith("запусти ")) {
            val name = t.substringAfter(" ").trim()
            val r = Bus.open?.invoke(name)
            Bus.status?.invoke(if (r != null) "Відкриваю: $r" else "Не знайшов застосунок «$name»")
        } else Bus.status?.invoke("Почув: $t")
    }

    override fun onResult(h: String?) { h?.let(::handle) }
    override fun onFinalResult(h: String?) { h?.let(::handle) }
    override fun onPartialResult(h: String?) {}
    override fun onError(e: Exception?) { Bus.status?.invoke("Помилка: ${e?.message}") }
    override fun onTimeout() {}

    override fun onDestroy() {
        speech?.stop(); speech?.shutdown(); model?.close()
        super.onDestroy()
    }
}
