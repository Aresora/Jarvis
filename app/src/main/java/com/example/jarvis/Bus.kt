package com.example.jarvis

object Bus {
    @Volatile var insert: ((String) -> Boolean)? = null
    @Volatile var status: ((String) -> Unit)? = null
}
