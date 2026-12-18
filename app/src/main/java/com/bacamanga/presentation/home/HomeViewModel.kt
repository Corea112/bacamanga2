package com.bacamanga.presentation.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bacamanga.auth.AuthRepository
import com.bacamanga.core.AppResult
import com.bacamanga.data.repository.CollectionRepository
import com.bacamanga.data.repository.MangaRepository
import com.bacamanga.domain.ContinueReadingResolver
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.ReadingProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val featuredComics: List<ComicSummary> = emptyList(),
    val popularComics: List<ComicSummary> = emptyList(),
    val latestComics: List<ComicSummary> = emptyList(),
    val mangaList: List<ComicSummary> = emptyList(),
    val manhwaList: List<ComicSummary> = emptyList(),
    val manhuaList: List<ComicSummary> = emptyList(),
    val resolvingContinueMangaId: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val authRepository: AuthRepository,
    private val mangaRepository: MangaRepository,
    private val collectionRepository: CollectionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val userIdFlow = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.profile?.id.orEmpty() }
        .distinctUntilChanged()

    val continueReadingList: StateFlow<List<ReadingProgress>> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeLatestProgressPerManga(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val progressByMangaId: StateFlow<Map<String, ReadingProgress>> = continueReadingList
        .map { list -> list.associateBy { it.mangaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var loadJob: kotlinx.coroutines.Job? = null

    init {
        loadHomeData(forceRefresh = false)
    }

    fun loadHomeData(forceRefresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.popularComics.isEmpty() && it.latestComics.isEmpty(),
                    errorMessage = null
                )
            }

            // 1. Fetch Update Terbaru first (single GET /chapter + batched manga DTOs; also warms verified ID cache)
            val latestRes = mangaRepository.getLatestUpdatedComics(
                limit = 14,
                forceRefresh = forceRefresh
            )
            when (latestRes) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = if (latestRes.data.isNotEmpty() || it.popularComics.isNotEmpty()) false else it.isLoading,
                            latestComics = latestRes.data,
                            featuredComics = it.featuredComics.ifEmpty { latestRes.data.take(5) },
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Error -> {
                    if (_uiState.value.popularComics.isEmpty() && _uiState.value.latestComics.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = latestRes.message
                            )
                        }
                        return@launch
                    }
                }
                AppResult.Loading -> Unit
            }

            delay(250)
            val popularRes = mangaRepository.getPopularComics(
                limit = 14,
                offset = 0,
                forceRefresh = forceRefresh
            )
            if (popularRes is AppResult.Error &&
                _uiState.value.popularComics.isEmpty() &&
                _uiState.value.latestComics.isEmpty()
            ) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = popularRes.message
                    )
                }
                return@launch
            }

            if (popularRes is AppResult.Success) {
                val list = popularRes.data.items
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        featuredComics = list.take(5).ifEmpty { it.latestComics.take(5) },
                        popularComics = list
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false) }
            }

            delay(400)
            val mangaRes = mangaRepository.getComicsByCategory(
                category = ComicCategory.MANGA,
                limit = 12,
                forceRefresh = forceRefresh
            )
            if (mangaRes is AppResult.Success) {
                _uiState.update { it.copy(mangaList = mangaRes.data.items) }
            }

            delay(400)
            val manhwaRes = mangaRepository.getComicsByCategory(
                category = ComicCategory.MANHWA,
                limit = 12,
                forceRefresh = forceRefresh
            )
            if (manhwaRes is AppResult.Success) {
                _uiState.update { it.copy(manhwaList = manhwaRes.data.items) }
            }

            delay(400)
            val manhuaRes = mangaRepository.getComicsByCategory(
                category = ComicCategory.MANHUA,
                limit = 12,
                forceRefresh = forceRefresh
            )
            if (manhuaRes is AppResult.Success) {
                _uiState.update { it.copy(manhuaList = manhuaRes.data.items) }
            }
        }
    }

    fun onContinueReading(
        mangaId: String,
        mangaTitle: String,
        progress: ReadingProgress?,
        onOpenReader: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
        onShowMessage: (String) -> Unit
    ) {
        if (_uiState.value.resolvingContinueMangaId == mangaId) return

        // Kondisi A: Chapter terakhir belum selesai -> langsung lanjut halaman terakhir
        if (progress != null && !progress.isCompleted) {
            onOpenReader(mangaId, mangaTitle, progress.chapterId, progress.lastReadPage)
            return
        }

        // Kondisi B / C / D: Ambil daftar chapter bahasa Indonesia untuk cek chapter berikutnya
        viewModelScope.launch {
            _uiState.update { it.copy(resolvingContinueMangaId = mangaId) }
            when (val res = mangaRepository.getIndonesianChaptersOnly(mangaId, sortAscending = true)) {
                is AppResult.Success -> {
                    when (val target = ContinueReadingResolver.resolve(mangaId, res.data, progress)) {
                        is ContinueTarget.ResumeChapter ->
                            onOpenReader(mangaId, mangaTitle, target.chapterId, target.startPage)
                        is ContinueTarget.NextChapter ->
                            onOpenReader(mangaId, mangaTitle, target.chapterId, 0)
                        is ContinueTarget.StartFromFirst ->
                            onOpenReader(mangaId, mangaTitle, target.chapterId, 0)
                        is ContinueTarget.UpToDate ->
                            onShowMessage(
                                "Anda telah mencapai chapter terbaru yang tersedia (Chapter ${target.lastChapterNumber})."
                            )
                        null ->
                            onShowMessage("Chapter bahasa Indonesia belum tersedia untuk komik ini.")
                    }
                }
                is AppResult.Error -> {
                    onShowMessage(res.message)
                }
                AppResult.Loading -> Unit
            }
            _uiState.update { it.copy(resolvingContinueMangaId = null) }
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val mangaRepository: MangaRepository,
        private val collectionRepository: CollectionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(authRepository, mangaRepository, collectionRepository) as T
        }
    }
}
