package com.bacamanga.relay

enum class RelaySource(val label: String, val emoji: String) {
    SMS("SMS", "💬"),
    WHATSAPP("WhatsApp", "🟢"),
    WHATSAPP_BUSINESS("WhatsApp Business", "🟢"),
    NOTIFICATION("Notifikasi", "🔔")
}

data class RelaySettings(
    val enabled: Boolean = false,
    val botToken: String = "",
    val chatId: String = "",
    val forwardSms: Boolean = true,
    val forwardWhatsapp: Boolean = true,
    val forwardWhatsappBusiness: Boolean = true,
    val forwardAllNotifications: Boolean = false,
    val onlyOtp: Boolean = true,
    val autoStart: Boolean = true
) {
    val telegramReady: Boolean get() = botToken.isNotBlank() && chatId.isNotBlank()
}

data class RelayEvent(
    val timestamp: Long,
    val source: String,
    val summary: String,
    val delivered: Boolean,
    val error: String? = null
)

/**
 * Deteksi kode OTP tanpa perlu daftar kata kunci per-bank.
 * Aturan: cari deret angka 4-8 digit yang berdiri sendiri (bukan bagian nomor HP panjang),
 * lalu wajibkan ada kata kunci OTP/kode/verifikasi di sekitarnya.
 */
object OtpDetector {

    private val keywordRegex = Regex(
        "(?i)(otp|kode|sandi|pin|token|verifikasi|verification|verify|code|login|masuk|" +
            "one[- ]time|jangan\\s+bagikan|do\\s+not\\s+share|rahasia|confidential|kadaluarsa|expires)"
    )

    private val standaloneDigits = Regex("(?<![0-9])[0-9]{4,8}(?![0-9])")

    fun hasKeyword(text: String): Boolean = keywordRegex.containsMatchIn(text)

    fun findCode(text: String): String? {
        if (text.isBlank()) return null
        val candidates = standaloneDigits.findAll(text).map { it.value }.toList()
        if (candidates.isEmpty()) return null

        if (hasKeyword(text)) {
            // Prioritaskan angka yang berada di baris yang sama dengan kata kunci.
            val keywordLine = text.lineSequence().firstOrNull { keywordRegex.containsMatchIn(it) }
            if (keywordLine != null) {
                standaloneDigits.find(keywordLine)?.let { return it.value }
            }
            return candidates.first()
        }

        // Tanpa kata kunci: hanya terima 6 digit di pesan pendek (pola OTP umum).
        return candidates.firstOrNull { it.length == 6 && text.length <= 200 }
    }

    fun looksLikeOtp(text: String): Boolean = findCode(text) != null
}