package com.bacamanga.reader

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bacamanga.auth.AuthRepository
import com.bacamanga.core.AppResult
import com.bacamanga.data.local.UserPreferencesRepository
import com.bacamanga.data.repository.CollectionRepository
import com.bacamanga.data.repository.MangaRepository
import com.bacamanga.domain.ContinueReadingResolver
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ImageQuality
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "BacaMangaReader"

@Immutable
data class ReaderUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val comicTitle: String = "",
    val comicDetail: ComicDetail? = null,
    val chaptersAscending: List<ChapterItem> = emptyList(),
    val currentChapter: ChapterItem? = null,
    val previousChapter: ChapterItem? = null,
    val nextChapter: ChapterItem? = null,
    val imageUrls: List<String> = emptyList(),
    val currentPageIndex: Int = 0,
    val initialScrollPage: Int = 0,
    val isCurrentChapterCompleted: Boolean = false,
    val quality: ImageQuality = ImageQuality.DATA_SAVER,
    val scrollTriggerId: Int = 0
)

@OptIn(FlowPreview::class)
class ReaderViewModel(
    private val mangaId: String,
    initialChapterId: String,
    initialStartPage: Int,
    private val authRepository: AuthRepository,
    private val mangaRepository: MangaRepository,
    private val collectionRepository: CollectionRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ReaderUiState(initialScrollPage = initialStartPage, currentPageIndex = initialStartPage)
    )
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var activeChapterId: String = initialChapterId
    private val scrollSaveFlow = MutableStateFlow<Pair<Int, Int>?>(null)

    init {
        viewModelScope.launch {
            scrollSaveFlow
                .filterNotNull()
                .debounce(700L)
                .collectLatest { (page, total) ->
                    persistProgress(page, total)
                }
        }

        // If auth settles shortly after Reader opens, ensure initial progress row is created
        viewModelScope.launch {
            authRepository.authState.collectLatest { state ->
                if (state is AuthState.Authenticated) {
                    val cur = _uiState.value
                    if (cur.imageUrls.isNotEmpty() && cur.comicDetail != null && cur.currentChapter != null) {
                        persistProgress(cur.currentPageIndex, cur.imageUrls.size)
                    }
                }
            }
        }

        viewModelScope.launch {
            val savedQuality = preferencesRepository.imageQuality.first()
            _uiState.update { it.copy(quality = savedQuality) }
            openChapterDirectly(chapterId = initialChapterId, startPage = initialStartPage)
        }
    }

    private fun currentUserId(): String =
        (authRepository.authState.value as? AuthState.Authenticated)?.profile?.id.orEmpty()

    /**
     * Opens the selected chapterId directly via GET /at-home/server/{chapterId}
     * without waiting for a chapter search or full feed reload.
     */
    private suspend fun openChapterDirectly(chapterId: String, startPage: Int) {
        activeChapterId = chapterId
        Log.d(TAG, "openChapterDirectly: mangaId=$mangaId, chapterId=$chapterId, startPage=$startPage")
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                isCurrentChapterCompleted = false
            )
        }

        val pagesDeferred = viewModelScope.async {
            mangaRepository.getChapterPages(chapterId, _uiState.value.quality)
        }
        val chapterInfoDeferred = viewModelScope.async {
            mangaRepository.getChapterInfo(chapterId)
        }
        val bundleDeferred = viewModelScope.async {
            mangaRepository.getMangaDetailAndChapters(mangaId, sortAscending = true)
        }

        // Render chapter pages as soon as At-Home responds
        val pagesRes = pagesDeferred.await()
        val quickChapterInfo = chapterInfoDeferred.await()

        when (pagesRes) {
            is AppResult.Success -> {
                val urls = pagesRes.data.imageUrls
                val clampedPage = startPage.coerceIn(0, (urls.size - 1).coerceAtLeast(0))
                val isCompletedNow = urls.isNotEmpty() && clampedPage >= urls.size - 1
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        currentChapter = it.currentChapter ?: quickChapterInfo,
                        imageUrls = urls,
                        currentPageIndex = clampedPage,
                        initialScrollPage = clampedPage,
                        isCurrentChapterCompleted = isCompletedNow,
                        scrollTriggerId = it.scrollTriggerId + 1
                    )
                }
            }
            is AppResult.Error -> {
                Log.e(TAG, "Failed loading At-Home pages for chapterId=$chapterId: ${pagesRes.message}")
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        currentChapter = it.currentChapter ?: quickChapterInfo,
                        errorMessage = pagesRes.message
                    )
                }
            }
            AppResult.Loading -> Unit
        }

        // Attach comic detail & adjacent chapters in verified ascending order
        val bundleRes = bundleDeferred.await()
        if (bundleRes is AppResult.Success) {
            val detail = bundleRes.data.detail
            val chapters = ContinueReadingResolver.sortChaptersAscending(bundleRes.data.chapters)
            val idx = chapters.indexOfFirst { it.id == chapterId }
            val currentCh = chapters.getOrNull(idx) ?: quickChapterInfo
            val (prevCh, nextCh) = resolveAdjacentChapters(chapters, idx, currentCh)

            _uiState.update {
                it.copy(
                    comicTitle = detail.title,
                    comicDetail = detail,
                    chaptersAscending = chapters,
                    currentChapter = currentCh,
                    previousChapter = prevCh,
                    nextChapter = nextCh
                )
            }
            val currentState = _uiState.value
            if (currentState.imageUrls.isNotEmpty()) {
                // Auto-track opening of chapter (Sedang Dibaca, or Selesai Dibaca if 1-page / already at end)
                persistProgress(currentState.currentPageIndex, currentState.imageUrls.size)
            }
        }
    }

    fun loadChapterPages(chapterId: String, startPage: Int = 0) {
        // Save progress of chapter currently being left before switching
        flushProgressOnExit()
        scrollSaveFlow.value = null

        activeChapterId = chapterId
        Log.d(TAG, "loadChapterPages: mangaId=$mangaId, chapterId=$chapterId, startPage=$startPage")
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    isCurrentChapterCompleted = false
                )
            }

            val chapters = _uiState.value.chaptersAscending
            val idx = chapters.indexOfFirst { it.id == chapterId }
            val currentCh = chapters.getOrNull(idx) ?: mangaRepository.getChapterInfo(chapterId)
            val (prevCh, nextCh) = resolveAdjacentChapters(chapters, idx, currentCh)

            val quality = _uiState.value.quality
            when (val pagesRes = mangaRepository.getChapterPages(chapterId, quality)) {
                is AppResult.Success -> {
                    val urls = pagesRes.data.imageUrls
                    val clampedPage = startPage.coerceIn(0, (urls.size - 1).coerceAtLeast(0))
                    val isCompletedNow = urls.isNotEmpty() && clampedPage >= urls.size - 1
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            currentChapter = currentCh,
                            previousChapter = prevCh,
                            nextChapter = nextCh,
                            imageUrls = urls,
                            currentPageIndex = clampedPage,
                            initialScrollPage = clampedPage,
                            isCurrentChapterCompleted = isCompletedNow,
                            scrollTriggerId = it.scrollTriggerId + 1
                        )
                    }
                    persistProgress(clampedPage, urls.size)
                }
                is AppResult.Error -> {
                    Log.e(TAG, "loadChapterPages failed for chapterId=$chapterId: ${pagesRes.message}")
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            currentChapter = currentCh,
                            previousChapter = prevCh,
                            nextChapter = nextCh,
                            errorMessage = pagesRes.message
                        )
                    }
                }
                AppResult.Loading -> Unit
            }
        }
    }

    private fun resolveAdjacentChapters(
        chaptersAscending: List<ChapterItem>,
        idx: Int,
        currentCh: ChapterItem?
    ): Pair<ChapterItem?, ChapterItem?> {
        if (idx !in chaptersAscending.indices) return null to null
        val curNum = currentCh?.chapterNumber?.toDoubleOrNull()
        val prev = if (curNum != null) {
            chaptersAscending.lastOrNull {
                val n = it.chapterNumber.toDoubleOrNull()
                n != null && n < curNum
            }
        } else {
            chaptersAscending.getOrNull(idx - 1)
        }
        val next = if (curNum != null) {
            chaptersAscending.firstOrNull {
                val n = it.chapterNumber.toDoubleOrNull()
                n != null && n > curNum
            }
        } else {
            chaptersAscending.getOrNull(idx + 1)
        }
        return prev to next
    }

    fun retryLoad() {
        viewModelScope.launch {
            if (_uiState.value.comicDetail == null) {
                openChapterDirectly(activeChapterId, _uiState.value.currentPageIndex)
            } else {
                loadChapterPages(activeChapterId, _uiState.value.currentPageIndex)
            }
        }
    }

    fun onPageVisible(pageIndex: Int, reachedChapterEnd: Boolean = false) {
        val state = _uiState.value
        val total = state.imageUrls.size
        if (total == 0) return

        val effectiveIndex = if (reachedChapterEnd) {
            total - 1
        } else {
            pageIndex.coerceIn(0, total - 1)
        }

        val reachedLast = effectiveIndex >= total - 1
        val pageChanged = effectiveIndex != state.currentPageIndex
        val completionChanged = reachedLast && !state.isCurrentChapterCompleted

        if (!pageChanged && !completionChanged) return

        _uiState.update {
            it.copy(
                currentPageIndex = effectiveIndex,
                isCurrentChapterCompleted = it.isCurrentChapterCompleted || reachedLast
            )
        }

        if (reachedLast) {
            // Mark completed immediately without waiting for scroll debounce
            scrollSaveFlow.value = null
            persistProgressAsync(effectiveIndex, total)
        } else {
            // Debounced background save keeps scrolling silky smooth
            scrollSaveFlow.value = effectiveIndex to total
        }
    }

    fun flushProgressOnExit() {
        val state = _uiState.value
        if (state.imageUrls.isEmpty()) return
        persistProgressAsync(state.currentPageIndex, state.imageUrls.size)
    }

    fun setQuality(newQuality: ImageQuality) {
        if (_uiState.value.quality == newQuality) return
        val currentPage = _uiState.value.currentPageIndex
        _uiState.update { it.copy(quality = newQuality) }
        viewModelScope.launch {
            preferencesRepository.setImageQuality(newQuality)
            loadChapterPages(activeChapterId, startPage = currentPage)
        }
    }

    private suspend fun persistProgress(pageIndex: Int, totalPages: Int) {
        val userId = currentUserId()
        val state = _uiState.value
        val detail = state.comicDetail ?: return
        val chapter = state.currentChapter ?: return
        if (userId.isBlank() || totalPages <= 0) return

        collectionRepository.saveReadingProgress(
            userId = userId,
            mangaId = detail.id,
            mangaTitle = detail.title,
            coverUrl = detail.coverUrl,
            category = detail.category,
            status = detail.status,
            chapterId = chapter.id,
            chapterNumber = chapter.chapterNumber.ifBlank { "1" },
            chapterTitle = chapter.title,
            scanlationGroup = chapter.scanlationGroup,
            lastReadPage = pageIndex,
            totalPages = totalPages
        )
    }

    private fun persistProgressAsync(pageIndex: Int, totalPages: Int) {
        val userId = currentUserId()
        val state = _uiState.value
        val detail = state.comicDetail ?: return
        val chapter = state.currentChapter ?: return
        if (userId.isBlank() || totalPages <= 0) return

        collectionRepository.saveReadingProgressAsync(
            userId = userId,
            mangaId = detail.id,
            mangaTitle = detail.title,
            coverUrl = detail.coverUrl,
            category = detail.category,
            status = detail.status,
            chapterId = chapter.id,
            chapterNumber = chapter.chapterNumber.ifBlank { "1" },
            chapterTitle = chapter.title,
            scanlationGroup = chapter.scanlationGroup,
            lastReadPage = pageIndex,
            totalPages = totalPages
        )
    }

    override fun onCleared() {
        flushProgressOnExit()
        super.onCleared()
    }

    class Factory(
        private val mangaId: String,
        private val chapterId: String,
        private val startPage: Int,
        private val authRepository: AuthRepository,
        private val mangaRepository: MangaRepository,
        private val collectionRepository: CollectionRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                mangaId = mangaId,
                initialChapterId = chapterId,
                initialStartPage = startPage,
                authRepository = authRepository,
                mangaRepository = mangaRepository,
                collectionRepository = collectionRepository,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
