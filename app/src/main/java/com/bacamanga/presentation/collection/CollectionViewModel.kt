package com.bacamanga.presentation.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bacamanga.auth.AuthRepository
import com.bacamanga.core.AppResult
import com.bacamanga.data.repository.CollectionRepository
import com.bacamanga.data.repository.MangaRepository
import com.bacamanga.domain.ContinueReadingResolver
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.FavoriteComic
import com.bacamanga.domain.model.ReadingProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionViewModel(
    private val authRepository: AuthRepository,
    private val mangaRepository: MangaRepository,
    private val collectionRepository: CollectionRepository
) : ViewModel() {

    private val userIdFlow = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.profile?.id.orEmpty() }
        .distinctUntilChanged()

    val isLoggedIn: StateFlow<Boolean> = authRepository.authState
        .map { it is AuthState.Authenticated }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val favorites: StateFlow<List<FavoriteComic>> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeFavorites(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingProgress: StateFlow<List<ReadingProgress>> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeLatestProgressPerManga(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingHistory: StateFlow<List<ReadingProgress>> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeAllHistoryForUser(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _resolvingContinueMangaId = MutableStateFlow<String?>(null)
    val resolvingContinueMangaId: StateFlow<String?> = _resolvingContinueMangaId.asStateFlow()

    fun removeFavorite(mangaId: String) {
        val uid = (authRepository.authState.value as? AuthState.Authenticated)?.profile?.id.orEmpty()
        viewModelScope.launch {
            collectionRepository.removeFavorite(uid, mangaId)
        }
    }

    fun clearHistory() {
        val uid = (authRepository.authState.value as? AuthState.Authenticated)?.profile?.id.orEmpty()
        if (uid.isBlank()) return
        viewModelScope.launch {
            collectionRepository.clearHistory(uid)
        }
    }

    fun onContinueReading(
        progress: ReadingProgress,
        onOpenReader: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
        onShowMessage: (String) -> Unit
    ) {
        if (_resolvingContinueMangaId.value == progress.mangaId) return

        // Kondisi A: Chapter terakhir belum selesai -> lanjut dari halaman terakhir
        if (!progress.isCompleted) {
            onOpenReader(progress.mangaId, progress.mangaTitle, progress.chapterId, progress.lastReadPage)
            return
        }

        // Kondisi B / D: Cari chapter berikutnya di daftar chapter bahasa Indonesia
        viewModelScope.launch {
            _resolvingContinueMangaId.value = progress.mangaId
            when (val res = mangaRepository.getIndonesianChaptersOnly(progress.mangaId, sortAscending = true)) {
                is AppResult.Success -> {
                    when (val target = ContinueReadingResolver.resolve(progress.mangaId, res.data, progress)) {
                        is ContinueTarget.ResumeChapter ->
                            onOpenReader(progress.mangaId, progress.mangaTitle, target.chapterId, target.startPage)
                        is ContinueTarget.NextChapter ->
                            onOpenReader(progress.mangaId, progress.mangaTitle, target.chapterId, 0)
                        is ContinueTarget.StartFromFirst ->
                            onOpenReader(progress.mangaId, progress.mangaTitle, target.chapterId, 0)
                        is ContinueTarget.UpToDate ->
                            onShowMessage(
                                "Anda telah mencapai chapter terbaru yang tersedia (Chapter ${target.lastChapterNumber})."
                            )
                        null ->
                            onShowMessage("Chapter bahasa Indonesia belum tersedia untuk komik ini.")
                    }
                }
                is AppResult.Error -> onShowMessage(res.message)
                AppResult.Loading -> Unit
            }
            _resolvingContinueMangaId.value = null
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val mangaRepository: MangaRepository,
        private val collectionRepository: CollectionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollectionViewModel(authRepository, mangaRepository, collectionRepository) as T
        }
    }
}
