package com.bacamanga.data.remote.mangadex

import android.util.Log
import com.bacamanga.core.NetworkConnectivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

private const val TAG = "BacaMangaRetry"

class MangaDexRequestExecutor(
    private val networkConnectivity: NetworkConnectivity,
    private val sleepProvider: suspend (Long) -> Unit = { delay(it) },
    private val maxRetries: Int = 3,
    private val baseBackoffMs: Long = 1_000L,
    private val maxTotalWaitBudgetMs: Long = 55_000L,
    private val logger: (String, Throwable?) -> Unit = { message, err ->
        runCatching {
            if (err != null) Log.w(TAG, message, err) else Log.d(TAG, message)
        }
    }
) {
    /**
     * Executes a MangaDex API suspend block with bounded automatic retries,
     * exponential backoff, HTTP 429 Retry-After compliance, and structured Logcat diagnostics.
     */
    suspend fun <T> execute(
        operationName: String,
        maxRetriesOverride: Int = maxRetries,
        block: suspend () -> T
    ): T {
        var attempt = 0
        var lastException: Exception? = null
        val effectiveMaxRetries = maxRetriesOverride.coerceIn(0, maxRetries)
        val totalStartMs = System.currentTimeMillis()

        while (attempt <= effectiveMaxRetries) {
            val startMs = System.currentTimeMillis()
            try {
                return block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val durationMs = System.currentTimeMillis() - startMs
                lastException = e
                val statusCode = (e as? HttpException)?.code()
                val retryAfterMs = (e as? HttpException)?.let { extractRetryAfterMs(it) }

                val delayMs = computeDelayMs(
                    attempt = attempt,
                    statusCode = statusCode,
                    retryAfterMs = retryAfterMs
                )
                val elapsedTotalMs = System.currentTimeMillis() - totalStartMs
                val withinBudget = (elapsedTotalMs + delayMs) <= maxTotalWaitBudgetMs
                val shouldRetry = attempt < effectiveMaxRetries &&
                    withinBudget &&
                    isRetryable(e, attempt)

                logger(
                    "op=$operationName attempt=${attempt + 1}/${effectiveMaxRetries + 1} " +
                        "startAtMs=$startMs durationMs=$durationMs elapsedMs=$elapsedTotalMs status=${statusCode ?: "-"} " +
                        "exception=${e::class.java.simpleName} retry=$shouldRetry msg=${e.message}",
                    if (shouldRetry) null else e
                )

                if (!shouldRetry) {
                    throw e
                }

                logger("op=$operationName waiting ${delayMs}ms before retry #${attempt + 2}", null)
                sleepProvider(delayMs)
                attempt++
            }
        }

        throw lastException ?: IllegalStateException("MangaDex request failed without exception")
    }

    internal fun isRetryable(throwable: Throwable, currentAttempt: Int): Boolean {
        if (currentAttempt >= maxRetries) return false

        return when (throwable) {
            is HttpException -> {
                val code = throwable.code()
                // Never retry permanent client errors (400, 401, 403, 404, etc.)
                if (code in setOf(400, 401, 403, 404)) {
                    false
                } else {
                    code == 429 || code == 502 || code == 503 || code == 504
                }
            }
            is SSLException -> false
            is SocketTimeoutException, is IOException -> {
                networkConnectivity.isInternetAvailable()
            }
            else -> false
        }
    }

    internal fun computeDelayMs(
        attempt: Int,
        statusCode: Int?,
        retryAfterMs: Long?
    ): Long {
        if (statusCode == 429 && retryAfterMs != null && retryAfterMs > 0L) {
            // Respect Retry-After header cleanly bounded to avoid indefinite hangs
            return retryAfterMs.coerceIn(1_000L, 15_000L)
        }
        val exponential = baseBackoffMs * (1L shl attempt.coerceIn(0, 4))
        val jitter = (0L..250L).random()
        return (exponential + jitter).coerceAtMost(15_000L)
    }

    internal fun extractRetryAfterMs(exception: HttpException): Long? {
        val raw = exception.response()?.headers()?.get("Retry-After")?.trim() ?: return null
        val seconds = raw.toLongOrNull()
        if (seconds != null && seconds > 0L) {
            return seconds * 1_000L
        }
        return null
    }
}
