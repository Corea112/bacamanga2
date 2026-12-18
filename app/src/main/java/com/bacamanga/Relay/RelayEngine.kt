package com.bacamanga.relay

import android.content.Context
import android.text.Html
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RelayEngine {

    private const val DEDUPE_WINDOW_MS = 20_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null
    private val recent = HashMap<String, Long>()

    @Volatile
    var cached: RelaySettings = RelaySettings()
        private set

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        RelayNotifications.ensureChannels(ctx)
        scope.launch {
            RelayStore.settings(ctx).collect { settings ->
                val wasEnabled = cached.enabled
                cached = settings
                if (settings.enabled && (settings.autoStart || !wasEnabled)) {
                    RelayPermissions.requestRebind(ctx)
                    RelayPermissions.startKeepAlive(ctx)
                } else if (!settings.enabled && wasEnabled) {
                    RelayPermissions.stopKeepAlive(ctx)
                }
            }
        }
    }

    val isInitialized: Boolean get() = appContext != null

    fun submit(source: RelaySource, appLabel: String?, title: String, body: String) {
        val ctx = appContext ?: return
        val settings = cached
        if (!settings.enabled) return

        when (source) {
            RelaySource.SMS -> if (!settings.forwardSms) return
            RelaySource.WHATSAPP -> if (!settings.forwardWhatsapp) return
            RelaySource.WHATSAPP_BUSINESS -> if (!settings.forwardWhatsappBusiness) return
            RelaySource.NOTIFICATION -> if (!settings.forwardAllNotifications) return
        }

        val cleanTitle = title.trim().take(180)
        val cleanBody = body.trim().take(3500)
        if (cleanTitle.isBlank() && cleanBody.isBlank()) return

        val code = OtpDetector.findCode("$cleanTitle $cleanBody")
        if (settings.onlyOtp && code == null) return

        val dedupeKey = buildString {
            append(source.name).append('|')
            append(appLabel.orEmpty()).append('|')
            append(cleanTitle).append('|')
            append(cleanBody.take(120))
        }
        if (isDuplicate(dedupeKey)) return

        val message = buildMessage(source, appLabel, cleanTitle, cleanBody, code)
        scope.launch {
            val result = Telegram.send(settings, message)
            RelayStore.appendLog(
                ctx,
                RelayEvent(
                    timestamp = System.currentTimeMillis(),
                    source = source.label,
                    summary = summarize(cleanTitle, cleanBody, code),
                    delivered = result.isSuccess,
                    error = result.exceptionOrNull()?.message
                )
            )
        }
    }

    fun sendTest(): Result<Unit> {
        val ctx = appContext ?: return Result.failure(IllegalStateException("Engine belum siap"))
        val settings = cached
        return runCatching { kotlinx.coroutines.runBlocking { Telegram.send(settings, testMessage()) } }
            .fold(
                onSuccess = { it },
                onFailure = { Result.failure(it) }
            )
            .also { result ->
                kotlinx.coroutines.runBlocking {
                    RelayStore.appendLog(
                        ctx,
                        RelayEvent(
                            timestamp = System.currentTimeMillis(),
                            source = "Tes",
                            summary = "Pesan uji dari BacaManga",
                            delivered = result.isSuccess,
                            error = result.exceptionOrNull()?.message
                        )
                    )
                }
            }
    }

    fun testMessage(): String =
        "🔔 <b>Tes Penerus BacaManga</b>\n\nKalau pesan ini masuk, berarti bot dan chat ID sudah benar."

    private fun buildMessage(
        source: RelaySource,
        appLabel: String?,
        title: String,
        body: String,
        code: String?
    ): String {
        val time = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID")).format(Date())
        return buildString {
            append(source.emoji).append(" <b>").append(escape(source.label)).append("</b>")
            if (!appLabel.isNullOrBlank() && source != RelaySource.SMS) {
                append(" • <i>").append(escape(appLabel)).append("</i>")
            }
            append("\n")
            if (code != null) append("<b>Kode: ").append(code).append("</b>\n")
            if (title.isNotBlank()) append("<b>").append(escape(title)).append("</b>\n")
            if (body.isNotBlank()) append(escape(body)).append("\n")
            append("🕒 ").append(time)
        }
    }

    private fun summarize(title: String, body: String, code: String?): String {
        val base = if (title.isBlank()) body else "$title: $body"
        val short = base.take(80)
        return if (code != null) "[$code] $short" else short
    }

    private fun escape(text: String): String =
        Html.escapeHtml(text).replace("&amp;", "&")

    @Synchronized
    private fun isDuplicate(key: String): Boolean {
        val now = System.currentTimeMillis()
        recent.entries.removeAll { now - it.value > DEDUPE_WINDOW_MS }
        if (recent.containsKey(key)) return true
        recent[key] = now
        return false
    }
}