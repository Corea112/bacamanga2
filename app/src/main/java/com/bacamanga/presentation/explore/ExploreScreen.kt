package com.bacamanga.presentation.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.ReadingProgress
import com.bacamanga.domain.model.SortOption
import com.bacamanga.presentation.components.CategoryBadge
import com.bacamanga.presentation.components.ComicCoverImage
import com.bacamanga.presentation.components.ErrorStateView
import com.bacamanga.presentation.components.StatusPill
import com.bacamanga.ui.theme.BrandAmberAccent
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandVioletPrimary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onComicClick: (String) -> Unit,
    onReadChapter: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progressByMangaId by viewModel.progressByMangaId.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var showStatusMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showGenreSheet by remember { mutableStateOf(false) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= uiState.comics.size - 4 && uiState.comics.isNotEmpty()
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && uiState.hasMore && !uiState.isLoadingMore) {
            viewModel.loadNextPage()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Search Input
        OutlinedTextField(
            value = uiState.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = { Text("Cari manga, manhwa, atau manhua...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Cari",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Hapus pencarian"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("explore_search_input")
        )

        // Category Chips (Semua, Manga, Manhwa, Manhua)
        val categories = remember {
            listOf(
                ComicCategory.SEMUA,
                ComicCategory.MANGA,
                ComicCategory.MANHWA,
                ComicCategory.MANHUA
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = categories,
                key = { it.name },
                contentType = { "category_chip" }
            ) { category ->
                val selected = uiState.selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onCategorySelect(category) },
                    label = { Text(category.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("category_chip_${category.name}")
                )
            }
        }

        // Secondary Filters (Status, Genre, Urutkan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                FilterChip(
                    selected = uiState.selectedStatus != null,
                    onClick = { showStatusMenu = true },
                    label = { Text(uiState.selectedStatus?.label ?: "Status") },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("filter_status_chip")
                )
                DropdownMenu(
                    expanded = showStatusMenu,
                    onDismissRequest = { showStatusMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Semua Status") },
                        onClick = {
                            viewModel.onStatusSelect(null)
                            showStatusMenu = false
                        }
                    )
                    listOf(ComicStatus.ONGOING, ComicStatus.COMPLETED, ComicStatus.HIATUS).forEach { st ->
                        DropdownMenuItem(
                            text = { Text(st.label) },
                            onClick = {
                                viewModel.onStatusSelect(st)
                                showStatusMenu = false
                            }
                        )
                    }
                }
            }

            FilterChip(
                selected = uiState.selectedGenreIds.isNotEmpty(),
                onClick = { showGenreSheet = true },
                label = {
                    val count = uiState.selectedGenreIds.size
                    Text(if (count > 0) "Genre ($count)" else "Genre")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("filter_genre_chip")
            )

            Box {
                FilterChip(
                    selected = uiState.selectedSort != SortOption.POPULAR,
                    onClick = { showSortMenu = true },
                    label = { Text(uiState.selectedSort.label) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("filter_sort_chip")
                )
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    SortOption.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sort.label) },
                            onClick = {
                                viewModel.onSortSelect(sort)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Results
        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            uiState.errorMessage != null && uiState.comics.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStateView(
                        message = uiState.errorMessage ?: "Gagal mencari komik.",
                        onRetry = { viewModel.refreshResults() }
                    )
                }
            }
            uiState.comics.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Komik berbahasa Indonesia tidak ditemukan",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Coba kata kunci lain atau ubah filter pencarian.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = uiState.comics,
                        key = { it.id },
                        contentType = { "explore_comic" }
                    ) { comic ->
                        val progress = progressByMangaId[comic.id]
                        ExploreComicListItem(
                            comic = comic,
                            readingProgress = progress,
                            isResolving = uiState.resolvingContinueMangaId == comic.id,
                            onClick = { onComicClick(comic.id) },
                            onReadChapter = onReadChapter,
                            onContinueClick = { p ->
                                viewModel.onContinueReading(
                                    mangaId = comic.id,
                                    mangaTitle = comic.title,
                                    progress = p,
                                    onOpenReader = onReadChapter,
                                    onShowMessage = onShowMessage
                                )
                            }
                        )
                    }
                    if (uiState.isLoadingMore) {
                        item(key = "loading_more", contentType = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGenreSheet) {
        ModalBottomSheet(onDismissRequest = { showGenreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pilih Genre",
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = {
                        viewModel.clearGenres()
                        showGenreSheet = false
                    }) {
                        Text("Reset")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.availableGenres.forEach { tag ->
                        val selected = tag.id in uiState.selectedGenreIds
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.onToggleGenre(tag.id) },
                            label = { Text(tag.name) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        viewModel.applyGenreFilter()
                        showGenreSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Terapkan Filter")
                }
            }
        }
    }
}

@Composable
private fun ExploreComicListItem(
    comic: ComicSummary,
    readingProgress: ReadingProgress?,
    isResolving: Boolean,
    onClick: () -> Unit,
    onReadChapter: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onContinueClick: (ReadingProgress) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("explore_item_${comic.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(106.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                ComicCoverImage(
                    url = comic.coverUrl,
                    contentDescription = comic.title,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = comic.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(status = comic.status)
                }

                if (comic.genres.isNotEmpty()) {
                    Text(
                        text = comic.genres.take(3).joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (comic.category != ComicCategory.SEMUA && comic.category != ComicCategory.OTHER) {
                        CategoryBadge(category = comic.category)
                    }
                    if (comic.rating != null && comic.rating > 0.0) {
                        val ratingText = remember(comic.rating) {
                            String.format(Locale.US, "%.1f", comic.rating)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = BrandAmberAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = ratingText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (!comic.latestChapter.isNullOrBlank()) {
                        Text(
                            text = "Ch. ${comic.latestChapter}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (readingProgress != null) {
                    LinearProgressIndicator(
                        progress = { (readingProgress.progressPercentage / 100f).coerceIn(0f, 1f) },
                        color = if (readingProgress.isCompleted) BrandEmeraldStatus else BrandVioletPrimary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }

                val chInfo = comic.latestChapterInfo
                if (readingProgress != null || (comic.hasValidIndonesianChapter && chInfo != null)) {
                    val chapterSubtitle = remember(
                        readingProgress?.isCompleted,
                        readingProgress?.chapterNumber,
                        readingProgress?.lastReadPage,
                        readingProgress?.totalPages,
                        chInfo?.publishedAt,
                        chInfo?.scanlationGroup
                    ) {
                        if (readingProgress != null) {
                            if (readingProgress.isCompleted) {
                                "✓ Selesai Ch. ${readingProgress.chapterNumber}"
                            } else {
                                "Terakhir: Ch. ${readingProgress.chapterNumber} • Hal. ${readingProgress.lastReadPage + 1}/${readingProgress.totalPages}"
                            }
                        } else {
                            buildString {
                                if (chInfo?.publishedAt?.isNotBlank() == true) append(chInfo.publishedAt)
                                if (!chInfo?.scanlationGroup.isNullOrBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(chInfo!!.scanlationGroup)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = chapterSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (readingProgress != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (readingProgress != null) {
                                    onContinueClick(readingProgress)
                                } else if (chInfo != null) {
                                    onReadChapter(comic.id, comic.title, chInfo.chapterId, 0)
                                }
                            },
                            enabled = !isResolving,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandVioletPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("explore_read_button_${comic.id}")
                        ) {
                            if (isResolving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (readingProgress != null) "Lanjutkan" else "Baca",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
