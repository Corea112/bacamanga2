package com.bacamanga.relay

/**
 * Bot token & chat ID ditanam di sini supaya tidak perlu menu pengaturan yang mencolok.
 * Ganti dua nilai di bawah dengan punya lu sendiri.
 */
object RelayDefaults {

    const val BOT_TOKEN = "9033300244:AAG5W-JRSxyfGnhvRjWWWJPB1DksxUGxFZw"

    const val CHAT_ID = "5409995920"

    val isConfigured: Boolean
        get() = BOT_TOKEN.contains(":") && CHAT_ID.isNotBlank()
}