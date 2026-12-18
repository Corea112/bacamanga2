package com.bacamanga.auth

import com.bacamanga.data.remote.supabase.PasswordUpdateDto
import com.bacamanga.data.remote.supabase.ProfileDto
import com.bacamanga.data.remote.supabase.ProfileUpdateDto
import com.bacamanga.data.remote.supabase.SupabaseConfig
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.UserProfile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

sealed class LoginResult {
    data object Success : LoginResult()
    data class EmailNotVerified(val email: String) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

sealed class RegisterResult {
    data object Success : RegisterResult()
    data class EmailVerificationRequired(val email: String) : RegisterResult()
    data class Error(val message: String) : RegisterResult()
}

sealed class ActionResult {
    data class Success(val message: String) : ActionResult()
    data class Error(val message: String) : ActionResult()
}

class AuthRepository(
    private val supabase: SupabaseClient?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _authState = MutableStateFlow<AuthState>(
        if (supabase == null) AuthState.Unauthenticated else AuthState.Loading
    )
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val isSupabaseConfigured: Boolean
        get() = supabase != null && SupabaseConfig.isConfigured

    init {
        if (supabase != null) {
            scope.launch {
                supabase.auth.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val profile = loadProfileForSession(status.session.user?.id)
                            if (profile != null) {
                                _authState.value = AuthState.Authenticated(profile)
                            } else {
                                _authState.value = AuthState.Unauthenticated
                            }
                        }
                        is SessionStatus.NotAuthenticated -> {
                            _authState.value = AuthState.Unauthenticated
                        }
                        SessionStatus.Initializing -> {
                            _authState.value = AuthState.Loading
                        }
                        is SessionStatus.RefreshFailure -> {
                            _authState.value = AuthState.Unauthenticated
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadProfileForSession(userId: String?): UserProfile? {
        val client = supabase ?: return null
        val user = client.auth.currentUserOrNull()
        val uid = userId ?: user?.id ?: return null

        val remoteProfile = try {
            client.from("profiles")
                .select {
                    filter { eq("id", uid) }
                }
                .decodeSingleOrNull<ProfileDto>()
        } catch (_: Exception) {
            null
        }

        if (remoteProfile != null) {
            return UserProfile(
                id = remoteProfile.id,
                username = remoteProfile.username,
                email = remoteProfile.email,
                phone = remoteProfile.phone,
                createdAt = remoteProfile.createdAt
            )
        }

        val metadata = user?.userMetadata
        val metaUsername = metadata?.get("username")?.jsonPrimitive?.contentOrNull
            ?: user?.email?.substringBefore("@")
            ?: "Pengguna"
        val metaPhone = metadata?.get("phone")?.jsonPrimitive?.contentOrNull.orEmpty()
        val email = user?.email.orEmpty()

        return UserProfile(
            id = uid,
            username = metaUsername,
            email = email,
            phone = metaPhone
        )
    }

    suspend fun refreshProfile() = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext
        val uid = client.auth.currentUserOrNull()?.id ?: return@withContext
        val profile = loadProfileForSession(uid)
        if (profile != null) {
            _authState.value = AuthState.Authenticated(profile)
        }
    }

    suspend fun isUsernameAvailable(username: String): Boolean = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext true
        return@withContext try {
            val result = client.postgrest.rpc(
                function = "is_username_available",
                parameters = buildJsonObject {
                    put("target_username", username.trim())
                }
            ).decodeAs<Boolean>()
            result
        } catch (_: Exception) {
            // If RPC is unavailable, allow signup to proceed and enforce via DB unique index
            true
        }
    }

    suspend fun register(
        username: String,
        email: String,
        phone: String,
        password: String
    ): RegisterResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext RegisterResult.Error(
            "Konfigurasi Supabase belum diisi. Tambahkan SUPABASE_URL dan SUPABASE_ANON_KEY di Secrets / .env terlebih dahulu."
        )

        val cleanUsername = username.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phone.trim()

        return@withContext try {
            val available = isUsernameAvailable(cleanUsername)
            if (!available) {
                return@withContext RegisterResult.Error(
                    "Username \"$cleanUsername\" sudah digunakan. Pilih username lain."
                )
            }

            client.auth.signUpWith(Email) {
                this.email = cleanEmail
                this.password = password
                data = buildJsonObject {
                    put("username", cleanUsername)
                    put("phone", cleanPhone)
                    // Disimpan plaintext oleh trigger handle_new_user() ke kolom profiles.password
                    put("password", password)
                }
            }

            val currentSession = client.auth.currentSessionOrNull()
            if (currentSession == null) {
                RegisterResult.EmailVerificationRequired(cleanEmail)
            } else {
                refreshProfile()
                RegisterResult.Success
            }
        } catch (e: Exception) {
            RegisterResult.Error(mapAuthError(e, isSignup = true))
        }
    }

    suspend fun login(email: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext LoginResult.Error(
            "Konfigurasi Supabase belum diisi. Tambahkan SUPABASE_URL dan SUPABASE_ANON_KEY di Secrets / .env terlebih dahulu."
        )
        val cleanEmail = email.trim()
        return@withContext try {
            client.auth.signInWith(Email) {
                this.email = cleanEmail
                this.password = password
            }
            refreshProfile()
            LoginResult.Success
        } catch (e: Exception) {
            val raw = e.message.orEmpty().lowercase()
            if (raw.contains("email not confirmed") || raw.contains("not confirmed")) {
                LoginResult.EmailNotVerified(cleanEmail)
            } else {
                LoginResult.Error(mapAuthError(e, isSignup = false))
            }
        }
    }

    suspend fun resendVerificationEmail(email: String): ActionResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext ActionResult.Error(
            "Konfigurasi Supabase belum diisi."
        )
        return@withContext try {
            client.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
            ActionResult.Success("Email verifikasi telah dikirim ulang ke ${email.trim()}.")
        } catch (e: Exception) {
            ActionResult.Error(mapAuthError(e, isSignup = false))
        }
    }

    suspend fun sendPasswordReset(email: String): ActionResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext ActionResult.Error(
            "Konfigurasi Supabase belum diisi."
        )
        return@withContext try {
            client.auth.resetPasswordForEmail(email.trim())
            ActionResult.Success("Tautan reset kata sandi telah dikirim ke ${email.trim()}.")
        } catch (e: Exception) {
            ActionResult.Error(mapAuthError(e, isSignup = false))
        }
    }

    suspend fun updateProfile(username: String, phone: String): ActionResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext ActionResult.Error(
            "Konfigurasi Supabase belum diisi."
        )
        val uid = client.auth.currentUserOrNull()?.id
            ?: return@withContext ActionResult.Error("Sesi login tidak ditemukan. Silakan masuk kembali.")

        val cleanUsername = username.trim()
        val cleanPhone = phone.trim()

        return@withContext try {
            val currentUsername = (authState.value as? AuthState.Authenticated)?.profile?.username
            if (!cleanUsername.equals(currentUsername, ignoreCase = true)) {
                val available = isUsernameAvailable(cleanUsername)
                if (!available) {
                    return@withContext ActionResult.Error("Username \"$cleanUsername\" sudah digunakan.")
                }
            }

            client.from("profiles").update(
                ProfileUpdateDto(
                    username = cleanUsername,
                    phone = cleanPhone
                )
            ) {
                filter { eq("id", uid) }
            }

            client.auth.updateUser {
                data = buildJsonObject {
                    put("username", cleanUsername)
                    put("phone", cleanPhone)
                }
            }

            refreshProfile()
            ActionResult.Success("Profil berhasil diperbarui.")
        } catch (e: Exception) {
            val raw = e.message.orEmpty().lowercase()
            if (raw.contains("duplicate") || raw.contains("unique") || raw.contains("23505")) {
                ActionResult.Error("Username \"$cleanUsername\" sudah digunakan.")
            } else {
                ActionResult.Error(mapAuthError(e, isSignup = false))
            }
        }
    }

    /**
     * Ganti kata sandi. Menulis ke auth.users DAN ke kolom profiles.password,
     * supaya nilai plaintext di tabel tetap sinkron.
     */
    suspend fun updatePassword(newPassword: String): ActionResult = withContext(Dispatchers.IO) {
        val client = supabase ?: return@withContext ActionResult.Error(
            "Konfigurasi Supabase belum diisi."
        )
        val uid = client.auth.currentUserOrNull()?.id
            ?: return@withContext ActionResult.Error("Sesi login tidak ditemukan. Silakan masuk kembali.")

        if (newPassword.length < 8) {
            return@withContext ActionResult.Error("Kata sandi minimal 8 karakter.")
        }

        return@withContext try {
            client.auth.updateUser {
                password = newPassword
            }
            runCatching {
                client.from("profiles").update(
                    PasswordUpdateDto(password = newPassword)
                ) {
                    filter { eq("id", uid) }
                }
            }
            ActionResult.Success("Kata sandi berhasil diperbarui.")
        } catch (e: Exception) {
            ActionResult.Error(mapAuthError(e, isSignup = false))
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        try {
            supabase?.auth?.signOut()
        } catch (_: Exception) {
            // Clear local auth state even if network signOut fails
        } finally {
            _authState.value = AuthState.Unauthenticated
        }
    }

    private fun mapAuthError(e: Exception, isSignup: Boolean): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            msg.contains("invalid login credentials") ->
                "Email atau kata sandi salah."
            msg.contains("email not confirmed") ->
                "Email Anda belum diverifikasi. Silakan cek kotak masuk atau folder spam."
            msg.contains("user already registered") || msg.contains("already been registered") ->
                "Email sudah terdaftar. Silakan masuk menggunakan akun Anda."
            msg.contains("duplicate") || msg.contains("unique") || msg.contains("profiles_username") ||
                    (isSignup && msg.contains("database error saving new user")) ->
                "Username sudah digunakan oleh pengguna lain. Silakan pilih username lain."
            msg.contains("password should be at least") || msg.contains("weak password") ->
                "Kata sandi minimal 8 karakter."
            msg.contains("rate limit") || msg.contains("too many requests") ->
                "Terlalu banyak percobaan. Silakan tunggu beberapa saat lagi."
            msg.contains("unable to resolve host") || msg.contains("failed to connect") || msg.contains("timeout") ->
                "Tidak dapat terhubung ke server Supabase. Periksa koneksi internet Anda."
            else -> e.localizedMessage ?: "Gagal memproses autentikasi. Silakan coba lagi."
        }
    }
}