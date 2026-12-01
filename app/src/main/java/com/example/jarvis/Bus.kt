package com.example.jarvis

object Bus {
    @Volatile var svc: InsertService? = null
    @Volatile var status: ((String) -> Unit)? = null
}
