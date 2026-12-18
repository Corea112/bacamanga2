package com.bacamanga.relay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Telegram {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun send(settings: RelaySettings, message: String): Result<Unit> = withContext(Dispatchers.IO) {
        val token = settings.botToken.trim()
        val chatId = settings.chatId.trim()
        if (token.isEmpty() || chatId.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Bot token / chat ID belum diisi"))
        }

        runCatching {
            for (chunk in chunk(message, 3600)) {
                val form = FormBody.Builder()
                    .add("chat_id", chatId)
                    .add("parse_mode", "HTML")
                    .add("disable_web_page_preview", "true")
                    .add("text", chunk)
                    .build()

                val request = Request.Builder()
                    .url("https://api.telegram.org/bot$token/sendMessage")
                    .post(form)
                    .build()

                client.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val description = runCatching { JSONObject(raw).optString("description") }
                            .getOrNull().orEmpty()
                        error("Telegram ${response.code}: ${description.ifBlank { raw.take(180) }}")
                    }
                }
            }
        }
    }

    suspend fun getMe(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.telegram.org/bot${token.trim()}/getMe")
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Token ditolak Telegram (${response.code})")
                JSONObject(raw).optJSONObject("result")?.optString("username").orEmpty()
            }
        }
    }

    private fun chunk(text: String, size: Int): List<String> {
        if (text.length <= size) return listOf(text)
        return text.chunked(size)
    }
}