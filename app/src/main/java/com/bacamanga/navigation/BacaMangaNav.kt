package com.bacamanga.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object Splash : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data class Explore(
        val initialCategory: String = "SEMUA",
        val initialSort: String = "POPULAR"
    ) : AppRoute

    @Serializable
    data class Collection(val initialTab: Int = 0) : AppRoute

    @Serializable
    data object Profile : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object Relay : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data object EditProfile : AppRoute

    @Serializable
    data class ComicDetail(val mangaId: String) : AppRoute

    @Serializable
    data class Reader(
        val mangaId: String,
        val chapterId: String,
        val startPage: Int = 0
    ) : AppRoute

    @Serializable
    data class Login(val hasPendingRead: Boolean = false) : AppRoute

    @Serializable
    data class Register(val hasPendingRead: Boolean = false) : AppRoute

    @Serializable
    data class EmailVerification(val email: String) : AppRoute
}