package com.bacamanga

import com.bacamanga.core.NetworkConnectivity
import com.bacamanga.core.NetworkErrorMapper
import com.bacamanga.data.remote.mangadex.MangaDexRequestExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class MangaDexRetryAndErrorTest {

    private fun fakeHttpException(code: Int, retryAfter: String? = null): HttpException {
        val headersBuilder = Headers.Builder()
        if (retryAfter != null) {
            headersBuilder.add("Retry-After", retryAfter)
        }
        val rawOkHttpResponse = okhttp3.Response.Builder()
            .code(code)
            .message("Error $code")
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .request(okhttp3.Request.Builder().url("https://api.mangadex.org/manga").build())
            .headers(headersBuilder.build())
            .build()
        val body = """{"result":"error"}""".toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(body, rawOkHttpResponse))
    }

    @Test
    fun errorMapper_distinguishesNetworkAndHttpErrorsInIndonesian() {
        val noInternet = NetworkErrorMapper.toIndonesianMessage(
            UnknownHostException("api.mangadex.org"),
            isInternetAvailable = false
        )
        assertTrue(noInternet.message.contains("Tidak ada koneksi internet"))

        val dnsError = NetworkErrorMapper.toIndonesianMessage(
            UnknownHostException("api.mangadex.org"),
            isInternetAvailable = true
        )
        assertTrue(dnsError.message.contains("DNS failure"))

        val connTimeout = NetworkErrorMapper.toIndonesianMessage(
            ConnectException("failed to connect"),
            isInternetAvailable = true
        )
        assertTrue(connTimeout.message.contains("Connection timeout"))

        val readTimeout = NetworkErrorMapper.toIndonesianMessage(
            SocketTimeoutException("Read timed out"),
            isInternetAvailable = true
        )
        assertTrue(readTimeout.message.contains("Read timeout"))

        val callTimeout = NetworkErrorMapper.toIndonesianMessage(
            InterruptedIOException("timeout"),
            isInternetAvailable = true
        )
        assertTrue(callTimeout.message.contains("Call timeout"))

        val sslError = NetworkErrorMapper.toIndonesianMessage(
            SSLHandshakeException("handshake failed"),
            isInternetAvailable = true
        )
        assertTrue(sslError.message.contains("SSL"))

        val http429 = NetworkErrorMapper.toIndonesianMessage(fakeHttpException(429))
        assertTrue(http429.isRateLimit)
        assertTrue(http429.message.contains("HTTP 429"))

        assertTrue(NetworkErrorMapper.toIndonesianMessage(fakeHttpException(500)).message.contains("HTTP 500"))
        assertTrue(NetworkErrorMapper.toIndonesianMessage(fakeHttpException(502)).message.contains("HTTP 502"))
        assertTrue(NetworkErrorMapper.toIndonesianMessage(fakeHttpException(503)).message.contains("HTTP 503"))
        assertTrue(NetworkErrorMapper.toIndonesianMessage(fakeHttpException(504)).message.contains("HTTP 504"))
    }

    @Test
    fun executor_retriesTransientTimeoutsUpToMaxRetriesAndSucceeds() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            maxRetries = 3,
            baseBackoffMs = 500L,
            logger = { _, _ -> }
        )

        var calls = 0
        val result = executor.execute("test_op") {
            calls++
            if (calls < 3) {
                throw SocketTimeoutException("Read timed out")
            }
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(3, calls)
        assertEquals(2, sleeps.size)
        assertTrue(sleeps[1] > sleeps[0])
    }

    @Test
    fun executor_respectsRetryAfterHeaderOnHttp429() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            maxRetries = 3,
            baseBackoffMs = 500L,
            logger = { _, _ -> }
        )

        var calls = 0
        val result = executor.execute("test_429") {
            calls++
            if (calls == 1) {
                throw fakeHttpException(429, retryAfter = "4")
            }
            "recovered"
        }

        assertEquals("recovered", result)
        assertEquals(listOf(4_000L), sleeps)
    }

    @Test
    fun executor_doesNotRetryPermanentHttpErrors() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            maxRetries = 3,
            logger = { _, _ -> }
        )

        for (code in listOf(400, 401, 403, 404)) {
            var calls = 0
            val thrown = runCatching {
                executor.execute("perm_$code") {
                    calls++
                    throw fakeHttpException(code)
                }
            }.exceptionOrNull()

            assertTrue(thrown is HttpException)
            assertEquals(1, calls)
        }
        assertTrue(sleeps.isEmpty())
    }

    @Test
    fun executor_stopsAtMaxThreeRetriesOnPersistent503() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            maxRetries = 3,
            baseBackoffMs = 100L,
            logger = { _, _ -> }
        )

        var calls = 0
        val thrown = runCatching {
            executor.execute("test_503") {
                calls++
                throw fakeHttpException(503)
            }
        }.exceptionOrNull()

        assertTrue(thrown is HttpException)
        assertEquals(4, calls) // 1 initial + 3 retries
        assertEquals(3, sleeps.size)
    }

    @Test
    fun executor_rethrowsCancellationExceptionImmediately() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            logger = { _, _ -> }
        )

        val thrown = runCatching {
            executor.execute("test_cancel") {
                throw CancellationException("job cancelled")
            }
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertFalse(sleeps.isNotEmpty())
    }

    @Test
    fun dns_prioritizesIpv4AddressesAheadOfIpv6() {
        val ipv6 = java.net.InetAddress.getByName("2606:4700::1")
        val ipv4 = java.net.InetAddress.getByName("104.18.10.1")
        val dns = com.bacamanga.data.remote.mangadex.MangaDexDns(
            systemDns = object : okhttp3.Dns {
                override fun lookup(hostname: String): List<java.net.InetAddress> = listOf(ipv6, ipv4)
            },
            enableDohFallback = false,
            logger = {}
        )

        val resolved = dns.lookup("api.mangadex.org")
        assertTrue(resolved.first() is java.net.Inet4Address)
        assertEquals(2, resolved.size)
    }

    @Test
    fun atHomeMapper_supportsArbitraryDynamicHttpsHostNodes() {
        val dto = com.bacamanga.data.remote.mangadex.AtHomeServerResponse(
            result = "ok",
            baseUrl = "https://cdn-node-42.mangadex.network:443/",
            chapter = com.bacamanga.data.remote.mangadex.AtHomeChapterDto(
                hash = "abc123",
                data = listOf("1.png"),
                dataSaver = listOf("1-saver.jpg")
            )
        )

        val pages = com.bacamanga.data.remote.mangadex.MangaDexMapper.toChapterPages(
            chapterId = "ch-1",
            response = dto,
            quality = com.bacamanga.domain.model.ImageQuality.DATA_SAVER
        )
        assertEquals(
            listOf("https://cdn-node-42.mangadex.network:443/data-saver/abc123/1-saver.jpg"),
            pages.imageUrls
        )
    }

    @Test
    fun dns_filtersOutPrivateLoopbackAndCgnatPoisonedAddresses() {
        val dns = com.bacamanga.data.remote.mangadex.MangaDexDns(
            enableDohFallback = false,
            preferDohForMangaDex = false,
            logger = {}
        )
        assertFalse(dns.isUsablePublicAddress(java.net.InetAddress.getByName("127.0.0.1")))
        assertFalse(dns.isUsablePublicAddress(java.net.InetAddress.getByName("10.10.0.1")))
        assertFalse(dns.isUsablePublicAddress(java.net.InetAddress.getByName("192.168.1.1")))
        assertFalse(dns.isUsablePublicAddress(java.net.InetAddress.getByName("100.64.0.1")))
        assertTrue(dns.isUsablePublicAddress(java.net.InetAddress.getByName("104.18.10.1")))
    }

    @Test
    fun executor_respectsMaxRetriesOverrideZeroForFailFastVerification() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val executor = MangaDexRequestExecutor(
            networkConnectivity = object : NetworkConnectivity {
                override fun isInternetAvailable(): Boolean = true
            },
            sleepProvider = { sleeps.add(it) },
            maxRetries = 3,
            logger = { _, _ -> }
        )

        var calls = 0
        val thrown = runCatching {
            executor.execute("verify_fast_fail", maxRetriesOverride = 0) {
                calls++
                throw SocketTimeoutException("connect timed out")
            }
        }.exceptionOrNull()

        assertTrue(thrown is SocketTimeoutException)
        assertEquals(1, calls)
        assertTrue(sleeps.isEmpty())
    }
}
