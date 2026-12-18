package com.bacamanga.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.ReadingProgress
import com.bacamanga.domain.model.SortOption
import com.bacamanga.presentation.components.BacaMangaWordmark
import com.bacamanga.presentation.components.CategoryBadge
import com.bacamanga.presentation.components.ComicCoverImage
import com.bacamanga.presentation.components.ComicPosterCard
import com.bacamanga.presentation.components.ErrorStateView
import com.bacamanga.presentation.components.ShimmerBox
import com.bacamanga.presentation.components.StatusPill
import com.bacamanga.presentation.components.formatRelativeTimeId
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandVioletBright
import com.bacamanga.ui.theme.BrandVioletPrimary

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    authState: AuthState,
    onComicClick: (String) -> Unit,
    onReadChapter: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenHistory: () -> Unit,
    onSeeAllCategory: (ComicCategory, SortOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val continueReadingList by viewModel.continueReadingList.collectAsStateWithLifecycle()
    val progressByMangaId by viewModel.progressByMangaId.collectAsStateWithLifecycle()

    ReportDrawnWhen {
        !uiState.isLoading && (
            uiState.popularComics.isNotEmpty() ||
                uiState.latestComics.isNotEmpty() ||
                uiState.errorMessage != null
            )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HomeTopBar(
            authState = authState,
            onSearchClick = onOpenSearch,
            onProfileClick = onOpenProfile,
            onRefreshClick = { viewModel.loadHomeData(forceRefresh = true) }
        )

        when {
            uiState.isLoading && uiState.popularComics.isEmpty() && uiState.latestComics.isEmpty() -> {
                HomeLoadingSkeleton()
            }
            uiState.errorMessage != null && uiState.popularComics.isEmpty() && uiState.latestComics.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStateView(
                        message = uiState.errorMessage ?: "Gagal memuat data.",
                        onRetry = { viewModel.loadHomeData() }
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (uiState.featuredComics.isNotEmpty()) {
                        item(key = "hero", contentType = "hero") {
                            HeroBannerPager(
                                comics = uiState.featuredComics,
                                progressByMangaId = progressByMangaId,
                                onComicClick = onComicClick
                            )
                        }
                    }

                    // Dedicated LANJUTKAN MEMBACA section (strictly local Room per-account history)
                    if (continueReadingList.isNotEmpty()) {
                        item(key = "continue_reading_section", contentType = "continue_section") {
                            ContinueReadingSection(
                                items = continueReadingList,
                                resolvingMangaId = uiState.resolvingContinueMangaId,
                                onCardClick = onComicClick,
                                onContinueClick = { progress ->
                                    viewModel.onContinueReading(
                                        mangaId = progress.mangaId,
                                        mangaTitle = progress.mangaTitle,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = onOpenHistory
                            )
                        }
                    }

                    if (uiState.popularComics.isNotEmpty()) {
                        item(key = "popular", contentType = "carousel_section") {
                            ComicCarouselSection(
                                title = "Populer",
                                comics = uiState.popularComics,
                                progressByMangaId = progressByMangaId,
                                onComicClick = onComicClick,
                                onContinueClick = { comic, progress ->
                                    viewModel.onContinueReading(
                                        mangaId = comic.id,
                                        mangaTitle = comic.title,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = {
                                    onSeeAllCategory(ComicCategory.SEMUA, SortOption.POPULAR)
                                }
                            )
                        }
                    }

                    if (uiState.latestComics.isNotEmpty()) {
                        item(key = "latest", contentType = "latest_section") {
                            LatestUpdatesCarouselSection(
                                title = "Update Terbaru",
                                comics = uiState.latestComics,
                                progressByMangaId = progressByMangaId,
                                resolvingMangaId = uiState.resolvingContinueMangaId,
                                onComicClick = onComicClick,
                                onReadChapter = onReadChapter,
                                onContinueClick = { comic, progress ->
                                    viewModel.onContinueReading(
                                        mangaId = comic.id,
                                        mangaTitle = comic.title,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = {
                                    onSeeAllCategory(ComicCategory.SEMUA, SortOption.LATEST)
                                }
                            )
                        }
                    }

                    if (uiState.mangaList.isNotEmpty()) {
                        item(key = "manga", contentType = "carousel_section") {
                            ComicCarouselSection(
                                title = "Manga",
                                comics = uiState.mangaList,
                                progressByMangaId = progressByMangaId,
                                onComicClick = onComicClick,
                                onContinueClick = { comic, progress ->
                                    viewModel.onContinueReading(
                                        mangaId = comic.id,
                                        mangaTitle = comic.title,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = {
                                    onSeeAllCategory(ComicCategory.MANGA, SortOption.POPULAR)
                                }
                            )
                        }
                    }

                    if (uiState.manhwaList.isNotEmpty()) {
                        item(key = "manhwa", contentType = "carousel_section") {
                            ComicCarouselSection(
                                title = "Manhwa",
                                comics = uiState.manhwaList,
                                progressByMangaId = progressByMangaId,
                                onComicClick = onComicClick,
                                onContinueClick = { comic, progress ->
                                    viewModel.onContinueReading(
                                        mangaId = comic.id,
                                        mangaTitle = comic.title,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = {
                                    onSeeAllCategory(ComicCategory.MANHWA, SortOption.POPULAR)
                                }
                            )
                        }
                    }

                    if (uiState.manhuaList.isNotEmpty()) {
                        item(key = "manhua", contentType = "carousel_section") {
                            ComicCarouselSection(
                                title = "Manhua",
                                comics = uiState.manhuaList,
                                progressByMangaId = progressByMangaId,
                                onComicClick = onComicClick,
                                onContinueClick = { comic, progress ->
                                    viewModel.onContinueReading(
                                        mangaId = comic.id,
                                        mangaTitle = comic.title,
                                        progress = progress,
                                        onOpenReader = onReadChapter,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                onSeeAllClick = {
                                    onSeeAllCategory(ComicCategory.MANHUA, SortOption.POPULAR)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingSection(
    items: List<ReadingProgress>,
    resolvingMangaId: String?,
    onCardClick: (String) -> Unit,
    onContinueClick: (ReadingProgress) -> Unit,
    onSeeAllClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lanjutkan Membaca",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
                onClick = onSeeAllClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Riwayat",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag("home_continue_reading_list")
        ) {
            items(
                items = items,
                key = { "continue_${it.userId}_${it.mangaId}" },
                contentType = { "continue_card" }
            ) { progress ->
                val isResolving = resolvingMangaId == progress.mangaId
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .width(284.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onCardClick(progress.mangaId) }
                        .testTag("continue_card_${progress.mangaId}")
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
                                .width(78.dp)
                                .height(112.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            ComicCoverImage(
                                url = progress.coverUrl,
                                contentDescription = progress.mangaTitle,
                                modifier = Modifier.fillMaxSize()
                            )
                            CategoryBadge(
                                category = progress.category,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = progress.mangaTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Ch. ${progress.chapterNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (progress.isCompleted) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selesai",
                                        tint = BrandEmeraldStatus,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Selesai",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandEmeraldStatus
                                    )
                                }
                            }

                            val pct = progress.progressPercentage.toInt().coerceIn(0, 100)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Hal. ${progress.lastReadPage + 1}/${progress.totalPages.coerceAtLeast(1)} ($pct%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val relativeTime = remember(progress.lastReadAt) {
                                    formatRelativeTimeId(progress.lastReadAt)
                                }
                                Text(
                                    text = relativeTime,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            LinearProgressIndicator(
                                progress = { (progress.progressPercentage / 100f).coerceIn(0f, 1f) },
                                color = if (progress.isCompleted) BrandEmeraldStatus else BrandVioletPrimary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                            )

                            Button(
                                onClick = { onContinueClick(progress) },
                                enabled = !isResolving,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandVioletPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("continue_button_${progress.mangaId}")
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
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Lanjutkan Membaca",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    authState: AuthState,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        BacaMangaWordmark()

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onRefreshClick,
                modifier = Modifier.testTag("home_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Muat ulang",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Cari komik",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            val initial = (authState as? AuthState.Authenticated)
                ?.profile?.username?.firstOrNull()?.uppercaseChar()
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onProfileClick)
                    .testTag("home_profile_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (initial != null) {
                        Text(
                            text = initial.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Profil pengguna",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBannerPager(
    comics: List<ComicSummary>,
    progressByMangaId: Map<String, ReadingProgress>,
    onComicClick: (String) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { comics.size })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp
        ) { page ->
            val comic = comics[page]
            val progress = progressByMangaId[comic.id]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onComicClick(comic.id) }
                    .testTag("hero_banner_${comic.id}")
            ) {
                ComicCoverImage(
                    url = comic.coverUrl,
                    contentDescription = comic.title,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.10f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color(0xFF0E0C1A).copy(alpha = 0.92f)
                                )
                            )
                        )
                )

                if (comic.category != ComicCategory.SEMUA && comic.category != ComicCategory.OTHER) {
                    CategoryBadge(
                        category = comic.category,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = comic.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            progress != null && !progress.isCompleted ->
                                "Terakhir dibaca: Ch. ${progress.chapterNumber} (Hal. ${progress.lastReadPage + 1})"
                            progress != null && progress.isCompleted ->
                                "Selesai Ch. ${progress.chapterNumber} • Lanjut ke chapter berikutnya"
                            !comic.latestChapter.isNullOrBlank() ->
                                "Chapter ${comic.latestChapter} berbahasa Indonesia tersedia!"
                            else -> "Terjemahan bahasa Indonesia sudah hadir!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onComicClick(comic.id) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandVioletPrimary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("hero_read_button_${comic.id}")
                    ) {
                        Text(
                            text = if (progress != null) "Lanjutkan Membaca" else "Baca Sekarang",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        HeroPagerIndicators(
            pageCount = comics.size,
            currentPageProvider = { pagerState.currentPage }
        )
    }
}

@Composable
private fun HeroPagerIndicators(
    pageCount: Int,
    currentPageProvider: () -> Int
) {
    val activePage = currentPageProvider()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val selected = activePage == index
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(6.dp)
                    .width(if (selected) 18.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    )
            )
        }
    }
}

@Composable
private fun ComicCarouselSection(
    title: String,
    comics: List<ComicSummary>,
    progressByMangaId: Map<String, ReadingProgress>,
    onComicClick: (String) -> Unit,
    onContinueClick: (ComicSummary, ReadingProgress) -> Unit,
    onSeeAllClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
                onClick = onSeeAllClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Lihat Semua",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = comics,
                key = { "${title}_${it.id}" },
                contentType = { "poster_card" }
            ) { comic ->
                val progress = progressByMangaId[comic.id]
                ComicPosterCard(
                    comic = comic,
                    readingProgress = progress,
                    onClick = { onComicClick(comic.id) },
                    onContinueClick = progress?.let { p -> { onContinueClick(comic, p) } }
                )
            }
        }
    }
}

@Composable
private fun LatestUpdatesCarouselSection(
    title: String,
    comics: List<ComicSummary>,
    progressByMangaId: Map<String, ReadingProgress>,
    resolvingMangaId: String?,
    onComicClick: (String) -> Unit,
    onReadChapter: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onContinueClick: (ComicSummary, ReadingProgress) -> Unit,
    onSeeAllClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
                onClick = onSeeAllClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Lihat Semua",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = comics,
                key = { "latest_${it.id}_${it.latestChapterInfo?.chapterId}" },
                contentType = { "latest_card" }
            ) { comic ->
                val chInfo = comic.latestChapterInfo
                val progress = progressByMangaId[comic.id]
                val isResolving = resolvingMangaId == comic.id
                Column(
                    modifier = Modifier
                        .width(136.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onComicClick(comic.id) }
                        .padding(bottom = 8.dp)
                        .testTag("latest_card_${comic.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.70f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        ComicCoverImage(
                            url = comic.coverUrl,
                            contentDescription = comic.title,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (comic.category != ComicCategory.SEMUA && comic.category != ComicCategory.OTHER) {
                            CategoryBadge(
                                category = comic.category,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            )
                        }
                        StatusPill(
                            status = comic.status,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        )
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { (progress.progressPercentage / 100f).coerceIn(0f, 1f) },
                                color = if (progress.isCompleted) BrandEmeraldStatus else BrandVioletBright,
                                trackColor = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .align(Alignment.BottomCenter)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = comic.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (chInfo != null) {
                            Text(
                                text = "Ch. ${chInfo.chapterNumber}" +
                                    (chInfo.chapterTitle?.let { " • $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (progress != null) {
                                    if (progress.isCompleted) {
                                        "✓ Selesai Ch. ${progress.chapterNumber}"
                                    } else {
                                        "Lanjut Ch. ${progress.chapterNumber} • Hal. ${progress.lastReadPage + 1}"
                                    }
                                } else {
                                    chInfo.publishedAt.ifBlank { "Bahasa ID" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (progress != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (comic.hasValidIndonesianChapter && chInfo != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    if (progress != null) {
                                        onContinueClick(comic, progress)
                                    } else {
                                        onReadChapter(comic.id, comic.title, chInfo.chapterId, 0)
                                    }
                                },
                                enabled = !isResolving,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandVioletPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("latest_read_button_${comic.id}")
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
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (progress != null) "Lanjutkan" else "Baca",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeLoadingSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(140.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(124.dp)
                                .height(182.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
            }
        }
    }
}
