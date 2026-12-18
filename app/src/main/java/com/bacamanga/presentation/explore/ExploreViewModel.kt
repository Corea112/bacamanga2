package com.bacamanga.presentation.explore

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
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.GenreTag
import com.bacamanga.domain.model.ReadingProgress
import com.bacamanga.domain.model.SortOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ExploreUiState(
    val query: String = "",
    val selectedCategory: ComicCategory = ComicCategory.SEMUA,
    val selectedStatus: ComicStatus? = null,
    val selectedGenreIds: Set<String> = emptySet(),
    val selectedSort: SortOption = SortOption.POPULAR,
    val availableGenres: List<GenreTag> = emptyList(),
    val comics: List<ComicSummary> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val resolvingContinueMangaId: String? = null
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ExploreViewModel(
    private val authRepository: AuthRepository,
    private val mangaRepository: MangaRepository,
    private val collectionRepository: CollectionRepository,
    initialCategory: ComicCategory = ComicCategory.SEMUA,
    initialSort: SortOption = SortOption.POPULAR
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ExploreUiState(
            selectedCategory = initialCategory,
            selectedSort = initialSort
        )
    )
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val progressByMangaId: StateFlow<Map<String, ReadingProgress>> = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.profile?.id.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { uid -> collectionRepository.observeLatestProgressPerManga(uid) }
        .map { list -> list.associateBy { it.mangaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val searchQueryFlow = MutableStateFlow("")
    private var currentOffset = 0
    private val pageSize = 16
    private var searchJob: Job? = null

    init {
        loadGenres()
        refreshResults()
        viewModelScope.launch {
            searchQueryFlow
                .drop(1)
                .debounce(500)
                .distinctUntilChanged()
                .collectLatest {
                    refreshResults()
                }
        }
    }

    fun applyInitialFilter(category: ComicCategory, sort: SortOption) {
        if (_uiState.value.selectedCategory != category || _uiState.value.selectedSort != sort) {
            _uiState.update {
                it.copy(
                    selectedCategory = category,
                    selectedSort = sort
                )
            }
            refreshResults()
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        searchQueryFlow.value = newQuery
    }

    fun onCategorySelect(category: ComicCategory) {
        if (_uiState.value.selectedCategory == category) return
        _uiState.update { it.copy(selectedCategory = category) }
        refreshResults()
    }

    fun onStatusSelect(status: ComicStatus?) {
        if (_uiState.value.selectedStatus == status) return
        _uiState.update { it.copy(selectedStatus = status) }
        refreshResults()
    }

    fun onSortSelect(sort: SortOption) {
        if (_uiState.value.selectedSort == sort) return
        _uiState.update { it.copy(selectedSort = sort) }
        refreshResults()
    }

    fun onToggleGenre(genreId: String) {
        _uiState.update { state ->
            val updated = state.selectedGenreIds.toMutableSet()
            if (!updated.add(genreId)) {
                updated.remove(genreId)
            }
            state.copy(selectedGenreIds = updated)
        }
    }

    fun clearGenres() {
        _uiState.update { it.copy(selectedGenreIds = emptySet()) }
        refreshResults()
    }

    fun applyGenreFilter() {
        refreshResults()
    }

    fun refreshResults() {
        searchJob?.cancel()
        currentOffset = 0
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val state = _uiState.value
            val result = mangaRepository.searchComics(
                query = state.query,
                category = state.selectedCategory,
                status = state.selectedStatus,
                genreIds = state.selectedGenreIds.toList(),
                sortOption = state.selectedSort,
                limit = pageSize,
                offset = 0
            )
            when (result) {
                is AppResult.Success -> {
                    currentOffset = result.data.nextOffset
                    _uiState.update {
                        it.copy(
                            comics = result.data.items,
                            hasMore = result.data.hasMore,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message
                        )
                    }
                }
                AppResult.Loading -> Unit
            }
        }
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = mangaRepository.searchComics(
                query = state.query,
                category = state.selectedCategory,
                status = state.selectedStatus,
                genreIds = state.selectedGenreIds.toList(),
                sortOption = state.selectedSort,
                limit = pageSize,
                offset = currentOffset
            )
            when (result) {
                is AppResult.Success -> {
                    currentOffset = result.data.nextOffset
                    _uiState.update { current ->
                        val merged = (current.comics + result.data.items).distinctBy { it.id }
                        current.copy(
                            comics = merged,
                            hasMore = result.data.hasMore,
                            isLoadingMore = false
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
                AppResult.Loading -> Unit
            }
        }
    }

    fun onContinueReading(
        mangaId: String,
        mangaTitle: String,
        progress: ReadingProgress,
        onOpenReader: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
        onShowMessage: (String) -> Unit
    ) {
        if (_uiState.value.resolvingContinueMangaId == mangaId) return

        if (!progress.isCompleted) {
            onOpenReader(mangaId, mangaTitle, progress.chapterId, progress.lastReadPage)
            return
        }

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
                is AppResult.Error -> onShowMessage(res.message)
                AppResult.Loading -> Unit
            }
            _uiState.update { it.copy(resolvingContinueMangaId = null) }
        }
    }

    private fun loadGenres() {
        viewModelScope.launch {
            val res = mangaRepository.getGenres()
            if (res is AppResult.Success) {
                _uiState.update { it.copy(availableGenres = res.data) }
            }
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val mangaRepository: MangaRepository,
        private val collectionRepository: CollectionRepository,
        private val initialCategory: ComicCategory,
        private val initialSort: SortOption
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExploreViewModel(
                authRepository = authRepository,
                mangaRepository = mangaRepository,
                collectionRepository = collectionRepository,
                initialCategory = initialCategory,
                initialSort = initialSort
            ) as T
        }
    }
}
