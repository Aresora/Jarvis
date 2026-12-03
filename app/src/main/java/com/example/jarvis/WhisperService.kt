package com.example.jarvis

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.sqrt

class WhisperService : Service() {
    private var rec: OfflineRecognizer? = null
    private val h = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var working = false

    private val base = "https://github.com/Aresora/Jarvis/releases/download/whisper-model/"

    private val tapAction: () -> Unit = {
        when {
            rec == null -> Bus.status("Whisper ще завантажується…")
            working || Jarvis.busy() -> {}
            else -> Thread { listenOnce() }.start()
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(ch, "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Jarvis (Whisper)")
            .setContentText("Торкнись кільця й говори")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        running = true
        Jarvis.init(applicationContext)
        Overlay.show(this, this, true)
        Bus.tap = tapAction
        Thread { load() }.start()
        return START_NOT_STICKY
    }

    private fun download(name: String, f: File): Boolean {
        val part = File(f.parentFile, "$name.part")
        try {
            val c = URL(base + name).openConnection() as HttpURLConnection
            c.connectTimeout = 20000
            c.readTimeout = 30000
            if (c.responseCode != 200) { Bus.status("Не вдалось завантажити $name (код ${c.responseCode})"); return false }
            val total = c.contentLengthLong
            var done = 0L
            var lastPct = -1
            c.inputStream.use { inp ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = inp.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        done += r
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct) { lastPct = pct; Bus.status("Завантажую $name: $pct%") }
                        }
                    }
                }
            }
            return part.renameTo(f)
        } catch (e: Exception) {
            part.delete()
            Bus.status("Помилка завантаження $name: ${e.message}")
            return false
        }
    }

    private fun load() {
        try {
            val dir = File(filesDir, "whisper")
            dir.mkdirs()
            for (name in listOf("tokens.txt", "encoder.int8.onnx", "decoder.int8.onnx")) {
                val f = File(dir, name)
                if (f.exists() && f.length() > 0) continue
                if (!download(name, f)) { stopSelf(); return }
            }
            Bus.status("Завантажую Whisper у пам'ять…")
            val cfg = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = File(dir, "encoder.int8.onnx").absolutePath,
                        decoder = File(dir, "decoder.int8.onnx").absolutePath,
                        language = "uk",
                        task = "transcribe"
                    ),
                    tokens = File(dir, "tokens.txt").absolutePath,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                    modelType = "whisper"
                )
            )
            rec = OfflineRecognizer(config = cfg)
            Bus.status("Whisper готовий. Торкнись кільця й говори")
            Jarvis.speak("Whisper готовий. Торкніться кільця, сер.")
        } catch (e: Throwable) {
            Bus.status("Whisper не запустився: ${e.message}")
        }
    }

    private fun listenOnce() {
        working = true
        try {
            val sr = 16000
            val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val ar = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sr,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, sr))
            if (ar.state != AudioRecord.STATE_INITIALIZED) { Bus.status("Не вдалось відкрити мікрофон"); ar.release(); return }
            try {
                getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) { }
            Bus.status("Говори…")
            ar.startRecording()
            val frame = ShortArray(320)           // 20 мс
            val buf = ShortArray(sr * 8)          // максимум 8 с
            var n = 0
            var frames = 0
            var started = false
            var silent = 0
            var noise = 0.0
            while (running && n + frame.size <= buf.size) {
                val r = ar.read(frame, 0, frame.size)
                if (r <= 0) break
                var sum = 0.0
                for (i in 0 until r) { val v = frame[i].toDouble(); sum += v * v }
                val rms = sqrt(sum / r)
                Bus.level((rms / 3000.0).coerceIn(0.0, 1.0).toFloat())
                System.arraycopy(frame, 0, buf, n, r)
                n += r
                frames++
                if (frames <= 5) { noise = maxOf(noise, minOf(rms, 1200.0)); continue }
                val thr = maxOf(noise * 3.0, 600.0)
                if (rms > thr) { started = true; silent = 0 } else if (started) silent++
                if (started && silent > 40) break      // 0,8 с тиші після мови
                if (!started && frames > 250) break    // 5 с нічого не сказав
            }
            ar.stop()
            ar.release()
            if (!started) { Bus.status("Нічого не почув. Торкнись кільця ще раз"); return }
            Bus.status("Розпізнаю…")
            val r = rec ?: return
            val samples = FloatArray(n) { buf[it] / 32768f }
            val s = r.createStream()
            s.acceptWaveform(samples, sr)
            r.decode(s)
            val text = r.getResult(s).text.trim()
            s.release()
            val low = text.lowercase()
            if (text.length < 2 || low.contains("дякую за перегляд") || low.contains("субтитр")) {
                Bus.status("Не розчув. Торкнись кільця ще раз")
                return
            }
            Bus.heard(text)
            h.post { Commands.handle(listOf(text)) }
        } catch (e: Throwable) {
            Bus.status("Whisper: ${e.message}")
        } finally {
            working = false
        }
    }

    override fun onDestroy() {
        running = false
        if (Bus.tap === tapAction) Bus.tap = null
        Overlay.hide(this)
        try { rec?.release() } catch (e: Throwable) { }
        super.onDestroy()
    }
}
