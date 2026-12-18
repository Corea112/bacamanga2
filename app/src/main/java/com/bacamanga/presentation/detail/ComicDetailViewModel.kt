package com.bacamanga.presentation.detail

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
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.ReadingProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ComicDetailUiState(
    val isLoading: Boolean = true,
    val detail: ComicDetail? = null,
    val chapters: List<ChapterItem> = emptyList(),
    val isAscendingSort: Boolean = false,
    val isChaptersLoading: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ComicDetailViewModel(
    private val mangaId: String,
    private val authRepository: AuthRepository,
    private val mangaRepository: MangaRepository,
    private val collectionRepository: CollectionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComicDetailUiState())
    val uiState: StateFlow<ComicDetailUiState> = _uiState.asStateFlow()

    private val userIdFlow = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.profile?.id.orEmpty() }
        .distinctUntilChanged()

    val isFavorite: StateFlow<Boolean> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeIsFavorite(uid, mangaId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val chapterProgressMap: StateFlow<Map<String, ReadingProgress>> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeProgressMapForManga(uid, mangaId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val latestProgress: StateFlow<ReadingProgress?> = userIdFlow
        .flatMapLatest { uid -> collectionRepository.observeLatestProgressForManga(uid, mangaId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val continueTarget: StateFlow<ContinueTarget?> = combine(
        _uiState,
        latestProgress
    ) { state, latest ->
        ContinueReadingResolver.resolve(
            mangaId = mangaId,
            chapters = state.chapters,
            latestProgress = latest
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        loadDetail()
    }

    fun loadDetail() {
        viewModelScope.launch {
            android.util.Log.d("BacaMangaDetail", "loadDetail: mangaId=$mangaId")
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = mangaRepository.getMangaDetailAndChapters(mangaId, _uiState.value.isAscendingSort)) {
                is AppResult.Success -> {
                    android.util.Log.d(
                        "BacaMangaDetail",
                        "loadDetail success: mangaId=$mangaId, indonesianChapters=${res.data.chapters.size}"
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = res.data.detail,
                            chapters = res.data.chapters,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Error -> {
                    android.util.Log.e(
                        "BacaMangaDetail",
                        "loadDetail error: mangaId=$mangaId, msg=${res.message}"
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = res.message
                        )
                    }
                }
                AppResult.Loading -> Unit
            }
        }
    }

    fun toggleChapterSort() {
        val nextAscending = !_uiState.value.isAscendingSort
        _uiState.update { it.copy(isAscendingSort = nextAscending, isChaptersLoading = true) }
        viewModelScope.launch {
            when (val res = mangaRepository.getIndonesianChaptersOnly(mangaId, nextAscending)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            chapters = res.data,
                            isChaptersLoading = false
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isChaptersLoading = false) }
                }
                AppResult.Loading -> Unit
            }
        }
    }

    fun toggleFavorite() {
        val detail = _uiState.value.detail ?: return
        val uid = (authRepository.authState.value as? AuthState.Authenticated)?.profile?.id.orEmpty()
        val latestCh = _uiState.value.chapters.maxByOrNull {
            it.chapterNumber.toDoubleOrNull() ?: 0.0
        }?.chapterNumber
        viewModelScope.launch {
            collectionRepository.toggleFavorite(uid, detail, latestCh, isFavorite.value)
        }
    }

    class Factory(
        private val mangaId: String,
        private val authRepository: AuthRepository,
        private val mangaRepository: MangaRepository,
        private val collectionRepository: CollectionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ComicDetailViewModel(mangaId, authRepository, mangaRepository, collectionRepository) as T
        }
    }
}
