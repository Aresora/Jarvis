package com.example.jarvis

import java.util.concurrent.CopyOnWriteArrayList

object Bus {
    @Volatile var svc: InsertService? = null
    @Volatile var tap: (() -> Unit)? = null
    val statusL = CopyOnWriteArrayList<(String) -> Unit>()
    val levelL = CopyOnWriteArrayList<(Float) -> Unit>()
    val heardL = CopyOnWriteArrayList<(String) -> Unit>()
    val replyL = CopyOnWriteArrayList<(String) -> Unit>()
    fun status(s: String) { for (l in statusL) l(s) }
    fun level(v: Float) { for (l in levelL) l(v) }
    fun heard(s: String) { for (l in heardL) l(s) }
    fun reply(s: String) { for (l in replyL) l(s) }
}
