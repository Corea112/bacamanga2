package com.bacamanga.di

import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.bacamanga.BuildConfig
import com.bacamanga.auth.AuthRepository
import com.bacamanga.core.AndroidNetworkConnectivity
import com.bacamanga.core.NetworkConnectivity
import com.bacamanga.data.local.BacaMangaDatabase
import com.bacamanga.data.local.UserPreferencesRepository
import com.bacamanga.data.remote.mangadex.MangaDexApiService
import com.bacamanga.data.remote.mangadex.MangaDexDns
import com.bacamanga.data.remote.mangadex.MangaDexRequestExecutor
import com.bacamanga.data.remote.supabase.SupabaseConfig
import com.bacamanga.data.repository.CollectionRepository
import com.bacamanga.data.repository.MangaRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cache
import okhttp3.Call
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val networkConnectivity: NetworkConnectivity by lazy {
        AndroidNetworkConnectivity(appContext)
    }

    private val mangaDexDns: MangaDexDns by lazy {
        MangaDexDns()
    }

    private val tlsSpecs = listOf(
        ConnectionSpec.MODERN_TLS,
        ConnectionSpec.COMPATIBLE_TLS
    )

    private val apiOkHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor { message ->
            android.util.Log.d("BacaMangaOkHttp", message)
        }.apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("Set-Cookie")
            redactHeader("apikey")
        }

        val apiDispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 4
        }

        val httpCache = Cache(
            directory = appContext.cacheDir.resolve("mangadex_http_cache"),
            maxSize = 25L * 1024L * 1024L
        )

        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .dns(mangaDexDns)
            .connectionSpecs(tlsSpecs)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .dispatcher(apiDispatcher)
            .cache(httpCache)
            .eventListenerFactory {
                object : EventListener() {
                    override fun connectFailed(
                        call: Call,
                        inetSocketAddress: InetSocketAddress,
                        proxy: Proxy,
                        protocol: Protocol?,
                        ioe: IOException
                    ) {
                        android.util.Log.w(
                            "BacaMangaNet",
                            "API connectFailed host=${call.request().url.host} addr=$inetSocketAddress err=${ioe.message}"
                        )
                        mangaDexDns.reportConnectionFailure(call.request().url.host)
                    }
                }
            }
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "BacaManga/1.0 (Android)")
                    .header("Accept", "application/json")
                    .build()

                val endpoint = "${request.method} ${request.url.encodedPath}"
                val queryParams = request.url.encodedQuery ?: "none"
                val startMs = System.currentTimeMillis()
                val startFormatted = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(startMs))

                android.util.Log.d(
                    "BacaMangaApi",
                    "START endpoint=$endpoint params=[$queryParams] startAt=$startFormatted"
                )

                try {
                    val response = chain.proceed(request)
                    val durationMs = System.currentTimeMillis() - startMs
                    if (response.isSuccessful) {
                        android.util.Log.d(
                            "BacaMangaApi",
                            "DONE endpoint=$endpoint status=${response.code} durationMs=$durationMs"
                        )
                    } else {
                        val errorBody = runCatching { response.peekBody(1024).string() }.getOrNull()
                        android.util.Log.e(
                            "BacaMangaApi",
                            "HTTP_ERROR endpoint=$endpoint params=[$queryParams] status=${response.code} durationMs=$durationMs body=${errorBody ?: "empty"}"
                        )
                    }
                    response
                } catch (e: Exception) {
                    val durationMs = System.currentTimeMillis() - startMs
                    android.util.Log.e(
                        "BacaMangaApi",
                        "NET_EXCEPTION endpoint=$endpoint params=[$queryParams] startAt=$startFormatted durationMs=$durationMs exception=${e::class.java.simpleName} error=${e.message}",
                        e
                    )
                    throw e
                }
            }
            .addInterceptor(logging)
            .build()
    }

    // Separate client for covers & dynamic MangaDex@Home image servers across any host
    private val imageOkHttpClient: OkHttpClient by lazy {
        val imageDispatcher = Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 6
        }
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .dns(mangaDexDns)
            .connectionSpecs(tlsSpecs)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .dispatcher(imageDispatcher)
            .eventListenerFactory {
                object : EventListener() {
                    override fun connectFailed(
                        call: Call,
                        inetSocketAddress: InetSocketAddress,
                        proxy: Proxy,
                        protocol: Protocol?,
                        ioe: IOException
                    ) {
                        android.util.Log.w(
                            "BacaMangaNet",
                            "Image connectFailed host=${call.request().url.host} addr=$inetSocketAddress err=${ioe.message}"
                        )
                        mangaDexDns.reportConnectionFailure(call.request().url.host)
                    }
                }
            }
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "BacaManga/1.0 (Android)")
                    .header("Referer", "https://mangadex.org/")
                    .build()
                val startMs = System.currentTimeMillis()
                try {
                    val response = chain.proceed(request)
                    if (!response.isSuccessful) {
                        val durationMs = System.currentTimeMillis() - startMs
                        android.util.Log.e(
                            "BacaMangaAtHome",
                            "IMAGE_HTTP_ERROR url=${request.url} status=${response.code} durationMs=$durationMs"
                        )
                    }
                    response
                } catch (e: Exception) {
                    val durationMs = System.currentTimeMillis() - startMs
                    android.util.Log.e(
                        "BacaMangaAtHome",
                        "IMAGE_EXCEPTION url=${request.url} durationMs=$durationMs exception=${e::class.java.simpleName} error=${e.message}"
                    )
                    throw e
                }
            }
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mangaDexApiService: MangaDexApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.MANGADEX_BASE_URL)
            .client(apiOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MangaDexApiService::class.java)
    }

    private val requestExecutor: MangaDexRequestExecutor by lazy {
        MangaDexRequestExecutor(networkConnectivity = networkConnectivity)
    }

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(appContext)
            .okHttpClient(imageOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(appContext.cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(200L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .allowHardware(true)
            .allowRgb565(false)
            .crossfade(false)
            .build()
    }

    val mangaRepository: MangaRepository by lazy {
        MangaRepository(
            api = mangaDexApiService,
            requestExecutor = requestExecutor,
            networkConnectivity = networkConnectivity
        )
    }

    private val database: BacaMangaDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            BacaMangaDatabase::class.java,
            "bacamanga_db"
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    val collectionRepository: CollectionRepository by lazy {
        CollectionRepository(database.collectionDao())
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val authRepository: AuthRepository by lazy {
        val client = SupabaseConfig.createClientOrNull()
        AuthRepository(client)
    }
}
