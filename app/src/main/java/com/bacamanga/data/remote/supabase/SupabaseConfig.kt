package com.bacamanga.data.remote.supabase

import com.bacamanga.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.okhttp.OkHttp

object SupabaseConfig {
    private const val PLACEHOLDER_URL = "https://kfwclyvznpcijecxcgcs.supabase.co"
    private const val PLACEHOLDER_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imtmd2NseXZ6bnBjaWplY3hjZ2NzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc1OTExOTIsImV4cCI6MjExMzE2NzE5Mn0.JIxzzz-A5iDnIb5hlpugr9efqaVETbsy7GN4gx4ptS4"

    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim()

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() = supabaseUrl.isNotBlank() &&
            supabaseUrl != PLACEHOLDER_URL &&
            (supabaseUrl.startsWith("https://") || supabaseUrl.startsWith("http://")) &&
            supabaseAnonKey.isNotBlank() &&
            supabaseAnonKey != PLACEHOLDER_KEY

    fun createClientOrNull(): SupabaseClient? {
        if (!isConfigured) return null
        return createSupabaseClient(
            supabaseUrl = supabaseUrl,
            supabaseKey = supabaseAnonKey
        ) {
            httpEngine = OkHttp.create()
            install(Auth) {
                scheme = "bacamanga"
                host = "auth-callback"
            }
            install(Postgrest)
        }
    }
}
