package com.bacamanga.core

import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

sealed class AppResult<out T> {
    data object Loading : AppResult<Nothing>()
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(
        val message: String,
        val isNetworkError: Boolean = false,
        val isRateLimit: Boolean = false
    ) : AppResult<Nothing>()
}

object NetworkErrorMapper {

    fun toIndonesianMessage(
        throwable: Throwable,
        isInternetAvailable: Boolean = true
    ): AppResult.Error {
        if (!isInternetAvailable && throwable is IOException) {
            return AppResult.Error(
                message = "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler Anda.",
                isNetworkError = true
            )
        }

        return when (throwable) {
            is SSLHandshakeException -> AppResult.Error(
                message = "Verifikasi keamanan SSL ke MangaDex gagal. Periksa tanggal dan waktu perangkat Anda.",
                isNetworkError = true
            )
            is SSLException -> AppResult.Error(
                message = "Koneksi terenkripsi (SSL) ke server MangaDex terputus. Coba beberapa saat lagi.",
                isNetworkError = true
            )
            is UnknownHostException -> AppResult.Error(
                message = if (!isInternetAvailable) {
                    "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler Anda."
                } else {
                    "Gagal menyelesaikan alamat server MangaDex (DNS failure). Periksa koneksi atau DNS jaringan Anda."
                },
                isNetworkError = true
            )
            is ConnectException -> AppResult.Error(
                message = "Gagal menjangkau server MangaDex (Connection timeout). Periksa jaringan Anda.",
                isNetworkError = true
            )
            is SocketTimeoutException -> {
                val msg = throwable.message.orEmpty().lowercase()
                val isConnectTimeout = msg.contains("connect") || msg.contains("failed to connect")
                AppResult.Error(
                    message = if (isConnectTimeout) {
                        "Waktu koneksi ke server MangaDex habis (Connection timeout). Silakan coba lagi."
                    } else {
                        "Server MangaDex terlalu lama merespons (Read timeout). Silakan coba beberapa saat lagi."
                    },
                    isNetworkError = true
                )
            }
            is InterruptedIOException -> AppResult.Error(
                message = "Permintaan ke server MangaDex melebihi batas waktu (Call timeout). Silakan coba lagi.",
                isNetworkError = true
            )
            is IOException -> AppResult.Error(
                message = if (!isInternetAvailable) {
                    "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler Anda."
                } else {
                    "Gangguan jaringan saat menghubungi MangaDex. Periksa kestabilan internet Anda."
                },
                isNetworkError = true
            )
            is HttpException -> mapHttpException(throwable.code())
            else -> AppResult.Error(
                message = throwable.localizedMessage ?: "Terjadi kesalahan yang tidak terduga."
            )
        }
    }

    fun mapHttpException(code: Int): AppResult.Error {
        return when (code) {
            400 -> AppResult.Error(
                message = "Permintaan data tidak valid (HTTP 400)."
            )
            401, 403 -> AppResult.Error(
                message = "Akses ke resource MangaDex ditolak (HTTP $code)."
            )
            404 -> AppResult.Error(
                message = "Data komik atau chapter tidak ditemukan di MangaDex (HTTP 404)."
            )
            429 -> AppResult.Error(
                message = "Batas permintaan MangaDex tercapai (HTTP 429). Tunggu beberapa detik lalu coba lagi.",
                isRateLimit = true
            )
            500 -> AppResult.Error(
                message = "Terjadi kesalahan internal pada server MangaDex (HTTP 500). Silakan coba lagi nanti."
            )
            502 -> AppResult.Error(
                message = "Gateway server MangaDex bermasalah sementara (HTTP 502). Silakan coba lagi."
            )
            503 -> AppResult.Error(
                message = "Server MangaDex sedang sibuk atau dalam pemeliharaan (HTTP 503). Coba sebentar lagi."
            )
            504 -> AppResult.Error(
                message = "Gateway server MangaDex tidak merespons tepat waktu (HTTP 504). Silakan coba lagi."
            )
            in 500..599 -> AppResult.Error(
                message = "Server MangaDex mengalami gangguan sementara (HTTP $code). Silakan coba lagi."
            )
            else -> AppResult.Error(
                message = "Terjadi kesalahan dari server MangaDex (HTTP $code)."
            )
        }
    }
}
