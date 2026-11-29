package com.example.jarvis

object Commands {
    fun handle(raw: String) {
        val t = raw.trim().lowercase().replace(Regex("[.,!?]"), "").trim()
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
}
