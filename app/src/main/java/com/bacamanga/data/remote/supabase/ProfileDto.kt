package com.bacamanga.data.remote.supabase

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    val id: String,
    val username: String,
    val email: String,
    val phone: String,
    // Kolom plaintext di tabel profiles. Ikut kebaca supaya decode tetap aman.
    val password: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

// Sengaja TANPA password: biar edit username/HP nggak nimpa kolom password.
@Serializable
data class ProfileUpdateDto(
    val username: String,
    val phone: String
)

@Serializable
data class PasswordUpdateDto(
    val password: String
)