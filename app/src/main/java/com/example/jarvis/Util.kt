package com.example.jarvis

object Util {
    // що чує розпізнавання -> частина справжньої назви програми
    val aliases = mapOf(
        "ватсап" to "whatsapp", "вотсап" to "whatsapp", "ютуб" to "youtube",
        "телеграм" to "telegram", "діскорд" to "discord", "дискорд" to "discord",
        "хром" to "chrome", "гугл" to "google", "налаштування" to "settings",
        "камера" to "camera", "галерея" to "gallery", "календар" to "calendar",
        "інстаграм" to "instagram", "тікток" to "tiktok", "спотіфай" to "spotify",
        "вайбер" to "viber", "сигнал" to "signal", "карти" to "maps", "годинник" to "clock",
        "калькулятор" to "calculator", "телефон" to "phone", "повідомлення" to "messages"
    )

    private val tr = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'ґ' to "g", 'д' to "d", 'е' to "e",
        'є' to "ie", 'ж' to "zh", 'з' to "z", 'и' to "i", 'і' to "i", 'ї' to "i", 'й' to "i",
        'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ю' to "iu", 'я' to "ia", 'ы' to "i", 'э' to "e"
    )

    fun norm(src: String): String {
        val sb = StringBuilder()
        for (c in src.lowercase()) sb.append(tr[c] ?: if (c.isLetterOrDigit()) c.toString() else "")
        return sb.toString().replace('c', 'k').replace('w', 'v').replace('y', 'i')
            .replace('h', 'g').replace(Regex("(.)\\1+"), "$1")
    }

    fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    // 0..1: наскільки нормалізований запит q схожий на нормалізований текст n
    fun score(q: String, n: String): Double {
        if (q.isEmpty() || n.isEmpty()) return 0.0
        if (n.contains(q) || q.contains(n)) return 0.9 + 0.1 * minOf(n.length, q.length) / maxOf(n.length, q.length)
        return 1.0 - lev(q, n).toDouble() / maxOf(q.length, n.length)
    }

    private val nums = mapOf(
        "нуль" to 0, "один" to 1, "одна" to 1, "одну" to 1, "два" to 2, "дві" to 2, "три" to 3,
        "чотири" to 4, "пять" to 5, "шість" to 6, "сім" to 7, "вісім" to 8, "девять" to 9,
        "десять" to 10, "одинадцять" to 11, "дванадцять" to 12, "тринадцять" to 13,
        "чотирнадцять" to 14, "пятнадцять" to 15, "шістнадцять" to 16, "сімнадцять" to 17,
        "вісімнадцять" to 18, "девятнадцять" to 19, "двадцять" to 20, "тридцять" to 30,
        "сорок" to 40, "пятдесят" to 50, "шістдесят" to 60, "сімдесят" to 70,
        "вісімдесят" to 80, "девяносто" to 90, "сто" to 100
    )

    fun parseNumber(s: String): Int? {
        Regex("\\d+").find(s)?.let { return it.value.toIntOrNull() }
        var sum = 0
        var found = false
        for (w in s.replace("'", "").replace("’", "").split(" ")) {
            val v = nums[w]
            if (v != null) { sum += v; found = true }
        }
        return if (found) sum else null
    }
}
