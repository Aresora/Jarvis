package com.example.jarvis

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent

object Commands {
    private var torchOn = false
    private const val NEED = "Увімкни Jarvis у «Спеціальних можливостях»"

    fun handle(cands: List<String>) {
        if (Jarvis.busy()) return
        val list = cands.map { clean(it) }.filter { it.isNotEmpty() }
        if (list.isEmpty()) return
        for (t in list) {
            val r = try { exec(t) } catch (e: Exception) { "Помилка: ${e.message}" }
            if (r != null) {
                Bus.status(r)
                Bus.reply(r)
                if (r != NEED) Jarvis.respond(r)
                buzz()
                return
            }
        }
        Bus.status("Почув: ${list[0]}")
    }

    private fun clean(raw: String): String {
        var t = raw.lowercase().replace(Regex("[.,!?;«»\"]"), " ")
            .replace("'", "").replace("’", "").replace("ʼ", "")
        t = t.replace(Regex("\\s+"), " ").trim()
        val first = t.substringBefore(' ')
        if (first.length >= 5 && Util.lev(Util.norm(first), Util.norm("джарвіс")) <= 2) {
            t = t.substringAfter(' ', "").trim()
        }
        return t
    }

    private fun arg(t: String, vararg p: String): String? {
        for (x in p) {
            if (t == x) return ""
            if (t.startsWith("$x ")) return t.substring(x.length + 1).trim()
        }
        return null
    }

    private fun punct(body: String): String {
        var b = " $body"
        b = b.replace(" кома", ",").replace(" крапка", ".")
            .replace(" знак питання", "?").replace(" знак оклику", "!")
            .replace(" новий рядок", "\n").trim()
        return b.replaceFirstChar { it.uppercase() } + " "
    }

    private fun buzz() {
        try {
            val v = Bus.svc?.getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    private fun g(s: InsertService, a: Int, ok: String) = if (s.global(a)) ok else "Не вдалось виконати"

    private fun exec(t: String): String? {
        val s = Bus.svc ?: return NEED

        // ---- текст ----
        arg(t, "напиши", "надрукуй", "введи")?.let { body ->
            if (body.isEmpty()) return "Що написати?"
            val txt = punct(body)
            return if (s.insertText(txt)) "Вставлено: $txt" else "Немає активного поля вводу"
        }
        val noField = "Немає активного поля вводу"
        if (t == "новий рядок") return if (s.insertText("\n")) "Новий рядок" else noField
        if (t in setOf("видали все", "очисти поле", "очисти все")) return if (s.clearText()) "Поле очищено" else noField
        if (t in setOf("видали слово", "видали останнє слово", "видали останнє")) return if (s.deleteWord()) "Слово видалено" else noField
        if (t in setOf("виділи все", "виділити все")) return if (s.edit("all")) "Виділено все" else noField
        if (t in setOf("копіюй", "скопіюй", "копіювати")) return if (s.edit("copy")) "Скопійовано" else noField
        if (t in setOf("виріж", "вирізати", "вирізай")) return if (s.edit("cut")) "Вирізано" else noField
        if (t in setOf("встав", "вставити", "вставляй")) return if (s.edit("paste")) "Вставлено з буфера" else noField
        if (t in setOf("надішли", "надіслати", "відправ", "відправити", "відправляй"))
            return if (s.send()) "Надіслано" else "Не знайшов кнопку «Надіслати»"

        if (t in setOf("без голосу", "помовч", "мовчи")) { Jarvis.enabled = false; return "Голос вимкнено" }
        if (t in setOf("з голосом", "говори", "відповідай голосом")) {
            Jarvis.enabled = true; Jarvis.speak("Слухаю вас, сер."); return "Голос увімкнено"
        }

        // ---- навігація ----
        when (t) {
            "назад", "повернись" -> return g(s, AccessibilityService.GLOBAL_ACTION_BACK, "Назад")
            "додому", "на головну", "головний екран", "головна" -> return g(s, AccessibilityService.GLOBAL_ACTION_HOME, "Додому")
            "останні", "недавні", "мультизавдання", "останні програми" -> return g(s, AccessibilityService.GLOBAL_ACTION_RECENTS, "Останні програми")
            "сповіщення", "шторка", "відкрий шторку" -> return g(s, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Сповіщення")
            "швидкі налаштування" -> return g(s, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Швидкі налаштування")
            "заблокуй екран", "заблокувати екран", "заблокуй телефон" -> return g(s, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Екран заблоковано")
            "скріншот", "зроби скріншот", "знімок екрана" -> return g(s, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Скріншот")
            "прокрути вниз", "вниз" -> return if (s.swipe("down")) "Вниз" else "Не вдалось"
            "прокрути вгору", "вгору" -> return if (s.swipe("up")) "Вгору" else "Не вдалось"
            "свайп вліво" -> return if (s.swipe("left")) "Вліво" else "Не вдалось"
            "свайп вправо" -> return if (s.swipe("right")) "Вправо" else "Не вдалось"
            "вимкнися", "відключись", "стоп прослуховування", "закінчити прослуховування" -> {
                s.stopService(Intent(s, VoiceService::class.java))
                s.stopService(Intent(s, GoogleVoiceService::class.java))
                s.stopService(Intent(s, WhisperService::class.java))
                return "Прослуховування вимкнено"
            }
        }

        // ---- натиснути кнопку за назвою ----
        arg(t, "натисни", "тисни", "клікни", "тапни", "натиснути")?.let { raw ->
            val q = raw.removePrefix("на ").trim()
            if (q.isEmpty()) return "Що натиснути?"
            val r = s.clickByText(q, 0.7)
            return if (r != null) "Натиснув: $r" else "Не знайшов на екрані «$q»"
        }

        // ---- ліхтарик ----
        if (t.contains("ліхтар")) {
            val off = t.contains("вимкн") || t.contains("погас") || t.contains("виключ")
            return try {
                if (torch(s, !off)) (if (off) "Ліхтарик вимкнено" else "Ліхтарик увімкнено") else "Немає спалаху"
            } catch (e: Exception) { "Ліхтарик: ${e.message}" }
        }

        // ---- звук ----
        val am = s.getSystemService(AudioManager::class.java)
        if (t in setOf("гучніше", "голосніше", "додай гучність")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); return "Гучніше"
        }
        if (t in setOf("тихіше", "зменш гучність", "менше гучність")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); return "Тихіше"
        }
        if (t in setOf("вимкни звук", "без звуку")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); return "Звук вимкнено"
        }
        if (t in setOf("увімкни звук", "верни звук")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI); return "Звук увімкнено"
        }
        arg(t, "встанови гучність на", "встанови гучність", "постав гучність на", "постав гучність", "гучність на", "гучність")?.let { r ->
            val n = Util.parseNumber(r) ?: return "Яку гучність поставити?"
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (n.coerceIn(0, 100) * max / 100), AudioManager.FLAG_SHOW_UI)
            return "Гучність $n%"
        }

        // ---- яскравість ----
        if (t in setOf("яскравіше", "додай яскравість")) return bright(s, 40)
        if (t in setOf("темніше", "тьмяніше", "зменш яскравість")) return bright(s, -40)
        arg(t, "встанови яскравість на", "встанови яскравість", "постав яскравість на", "постав яскравість", "яскравість на", "яскравість")?.let { r ->
            val n = Util.parseNumber(r) ?: return "Яку яскравість поставити?"
            return setBright(s, n * 255 / 100, "Яскравість $n%")
        }

        // ---- музика ----
        if (t in setOf("пауза", "постав на паузу", "зупини музику", "стоп музика")) { media(s, KeyEvent.KEYCODE_MEDIA_PAUSE); return "Пауза" }
        if (t in setOf("грай", "продовжуй", "продовжити", "відтвори", "плей", "play")) { media(s, KeyEvent.KEYCODE_MEDIA_PLAY); return "Відтворення" }
        if (t in setOf("наступна", "наступний", "наступна пісня", "наступний трек", "далі пісня")) { media(s, KeyEvent.KEYCODE_MEDIA_NEXT); return "Наступний трек" }
        if (t in setOf("попередня", "попередній", "попередня пісня", "попередній трек")) { media(s, KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "Попередній трек" }

        // ---- мережі ----
        if (t.contains("wi-fi") || t.contains("wifi") || t.contains("вайфай") || t.contains("вай фай")) {
            val i = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            return if (s.launch(i)) "Панель Wi-Fi" else "Не вдалось відкрити"
        }
        if (t.contains("блютуз") || t.contains("bluetooth") || t.contains("блютус")) {
            return if (s.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) "Налаштування Bluetooth" else "Не вдалось відкрити"
        }
        if (t == "інтернет" || t == "мобільний інтернет" || t == "мобільні дані") {
            val i = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIRELESS_SETTINGS)
            return if (s.launch(i)) "Панель інтернету" else "Не вдалось відкрити"
        }

        // ---- таймер, будильник ----
        if (t.contains("таймер")) {
            val n = Util.parseNumber(t.substringAfter("таймер")) ?: return "На скільки поставити таймер?"
            val secs = when { t.contains("секунд") -> n; t.contains("годин") -> n * 3600; else -> n * 60 }
            val ok = s.launch(Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            return if (ok) "Таймер: $secs с" else "Не вдалось поставити таймер"
        }
        if (t.contains("будильник")) {
            val rest = t.substringAfter("будильник")
            val m2 = Regex("(\\d{1,2})[: ](\\d{2})").find(rest)
            val h: Int
            val mi: Int
            if (m2 != null) { h = m2.groupValues[1].toInt(); mi = m2.groupValues[2].toInt() }
            else { h = Util.parseNumber(rest) ?: return "На котру годину?"; mi = 0 }
            if (h !in 0..23 || mi !in 0..59) return "Не зрозумів час"
            val ok = s.launch(Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, mi)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            return if (ok) "Будильник на %02d:%02d".format(h, mi) else "Не вдалось поставити будильник"
        }

        // ---- дзвінок ----
        arg(t, "подзвони", "зателефонуй", "набери", "подзвонити")?.let { raw ->
            val name = raw.removePrefix("до ").removePrefix("по ").trim()
            if (name.isEmpty()) return "Кому подзвонити?"
            return call(s, name)
        }

        // ---- пошук в інтернеті ----
        arg(t, "знайди", "пошукай", "загугли", "пошук")?.let { q ->
            if (q.isEmpty()) return "Що шукати?"
            val ok = s.launch(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
            return if (ok) "Шукаю: $q" else "Не вдалось відкрити пошук"
        }

        // ---- відкрити застосунок ----
        arg(t, "відкрий програму", "відкрий додаток", "відкрий застосунок", "відкрий", "відкрити", "запусти", "запустити")?.let { q ->
            if (q.isEmpty()) return "Що відкрити?"
            val r = s.openApp(q)
            return if (r != null) "Відкриваю: $r" else "Не знайшов застосунок «$q»"
        }

        return null
    }

    // ---------- допоміжні ----------
    private fun torch(s: InsertService, on: Boolean): Boolean {
        val cm = s.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        cm.setTorchMode(id, on)
        torchOn = on
        return true
    }

    private fun setBright(s: InsertService, v255: Int, ok: String): String {
        if (!Settings.System.canWrite(s)) return "Дай дозвіл «Змінювати налаштування системи» (кнопка 4 у застосунку)"
        Settings.System.putInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v255.coerceIn(1, 255))
        return ok
    }

    private fun bright(s: InsertService, delta: Int): String {
        val cur = Settings.System.getInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return setBright(s, cur + delta, if (delta > 0) "Яскравіше" else "Темніше")
    }

    private fun media(s: InsertService, code: Int) {
        val am = s.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun call(s: InsertService, name: String): String {
        if (s.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return "Немає дозволу на контакти (відкрий Jarvis і дозволь)"
        val nq = Util.norm(name)
        var bestScore = 0.0
        var bestNum = ""
        var bestName = ""
        s.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                val sc = Util.score(nq, Util.norm(n))
                if (sc > bestScore) { bestScore = sc; bestNum = num; bestName = n }
            }
        }
        if (bestScore < 0.7) return "Не знайшов контакт «$name»"
        val canCall = s.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val i = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(bestNum)))
        return if (s.launch(i)) "Дзвоню: $bestName" else "Не вдалось подзвонити"
    }
}
