package com.example.jarvis

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.Random

object Jarvis {
    @Volatile var speaking = false
    @Volatile private var endTs = 0L
    @Volatile var enabled = true
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private val rnd = Random()
    private val acks = listOf("Зроблено, сер.", "Виконую.", "Звісно, сер.", "Як забажаєте.", "Готово, сер.", "Одну мить.")

    // поки Джарвіс говорить (і трохи після), мікрофон не сприймає команди
    fun busy(): Boolean = speaking || System.currentTimeMillis() - endTs < 700

    private fun done() { speaking = false; endTs = System.currentTimeMillis() }

    fun init(ctx: Context) {
        if (tts != null) return
        val app = ctx.applicationContext
        tts = TextToSpeech(app) { st ->
            val t = tts
            if (st == TextToSpeech.SUCCESS && t != null) {
                val r = t.setLanguage(Locale("uk", "UA"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Bus.status("Немає української озвучки. Встанови: Налаштування → Синтез мовлення (Google) → Мова")
                }
                t.setPitch(0.78f)
                t.setSpeechRate(0.97f)
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { speaking = true }
                    override fun onDone(id: String?) { done() }
                    override fun onError(id: String?) { done() }
                })
                ready = true
                val p = pending
                if (p != null) { pending = null; speak(p) }
            } else {
                done()
            }
        }
    }

    fun speak(text: String) {
        if (!enabled || text.isBlank()) return
        val t = tts
        if (!ready || t == null) {
            pending = text
            speaking = true
            Handler(Looper.getMainLooper()).postDelayed({ if (!ready) done() }, 4000)
            return
        }
        speaking = true
        if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "j" + System.nanoTime()) != TextToSpeech.SUCCESS) done()
    }

    // перетворює службовий статус на фразу в манері Джарвіса
    fun respond(r: String) {
        if (r == "Голос увімкнено" || r == "Голос вимкнено") return
        val bad = r.startsWith("Не ") || r.startsWith("Немає") || r.startsWith("Помилка") ||
                r.startsWith("Увімкни") || r.startsWith("Дай ")
        val text = when {
            r == "Прослуховування вимкнено" -> "До зустрічі, сер."
            r.endsWith("?") -> r
            bad -> "Вибачте, сер. $r"
            r.startsWith("Відкриваю: ") -> "Відкриваю ${r.removePrefix("Відкриваю: ")}, сер."
            r.startsWith("Дзвоню: ") -> "Телефоную: ${r.removePrefix("Дзвоню: ")}."
            r.startsWith("Шукаю: ") -> "Шукаю ${r.removePrefix("Шукаю: ")}."
            r.startsWith("Таймер") -> "Таймер запущено, сер."
            r.startsWith("Будильник") -> "Будильник налаштовано, сер."
            r.startsWith("Вставлено") -> "Записано."
            else -> acks[rnd.nextInt(acks.size)]
        }
        speak(text)
    }
}
