package com.bacamanga.core

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object DateFormatter {
    private val indoLocale = Locale.forLanguageTag("id-ID")

    private val inputFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun formatPublishedDate(isoString: String?): String {
        if (isoString.isNullOrBlank()) return ""
        for (pattern in inputFormats) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = parser.parse(isoString) ?: continue
                val output = SimpleDateFormat("dd MMM yyyy", indoLocale)
                return output.format(date)
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return isoString.take(10)
    }
}
