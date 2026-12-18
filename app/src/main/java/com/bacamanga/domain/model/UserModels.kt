package com.bacamanga.domain.model

data class UserProfile(
    val id: String,
    val username: String,
    val email: String,
    val phone: String,
    val createdAt: String? = null
)

sealed class AuthState {
    data object Loading : AuthState()
    data object Unauthenticated : AuthState()
    data class Authenticated(val profile: UserProfile) : AuthState()
}

data class PendingReadTarget(
    val mangaId: String,
    val mangaTitle: String,
    val chapterId: String,
    val startPage: Int = 0
)
