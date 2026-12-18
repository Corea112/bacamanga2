package com.bacamanga.presentation.collection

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bacamanga.domain.model.FavoriteComic
import com.bacamanga.domain.model.ReadingProgress
import com.bacamanga.presentation.components.CategoryBadge
import com.bacamanga.presentation.components.ComicCoverImage
import com.bacamanga.presentation.components.formatRelativeTimeId
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandVioletPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel,
    initialTab: Int = 0,
    onComicClick: (String) -> Unit,
    onResumeReading: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val readingProgress by viewModel.readingProgress.collectAsStateWithLifecycle()
    val readingHistory by viewModel.readingHistory.collectAsStateWithLifecycle()
    val resolvingMangaId by viewModel.resolvingContinueMangaId.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Koleksi",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (selectedTab == 2 && readingHistory.isNotEmpty() && isLoggedIn) {
                TextButton(onClick = { viewModel.clearHistory() }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bersihkan")
                }
            }
        }

        // Segmented pill tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf("Favorit", "Sedang Dibaca", "Riwayat")
            tabs.forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable { selectedTab = index }
                        .testTag("collection_tab_$index")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (selectedTab) {
            0 -> FavoritesGrid(
                items = favorites,
                onComicClick = onComicClick
            )
            1 -> CurrentlyReadingGrid(
                isLoggedIn = isLoggedIn,
                items = readingProgress,
                resolvingMangaId = resolvingMangaId,
                onComicClick = onComicClick,
                onContinueClick = { progress ->
                    viewModel.onContinueReading(
                        progress = progress,
                        onOpenReader = onResumeReading,
                        onShowMessage = onShowMessage
                    )
                }
            )
            else -> HistoryList(
                isLoggedIn = isLoggedIn,
                items = readingHistory,
                onComicClick = onComicClick,
                onResumeChapter = { entry ->
                    val startPage = if (entry.isCompleted) 0 else entry.lastReadPage
                    onResumeReading(entry.mangaId, entry.mangaTitle, entry.chapterId, startPage)
                }
            )
        }
    }
}

@Composable
private fun LocalHistoryNoticeBanner() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Riwayat membaca tersimpan lokal di perangkat untuk akun ini (tidak disinkronkan ke cloud). Menghapus data aplikasi atau uninstall akan menghapus riwayat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FavoritesGrid(
    items: List<FavoriteComic>,
    onComicClick: (String) -> Unit
) {
    if (items.isEmpty()) {
        EmptyCollectionView(
            icon = Icons.Rounded.Favorite,
            title = "Belum ada komik favorit",
            subtitle = "Tambahkan Manga, Manhwa, atau Manhua ke favorit dari halaman detail komik."
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(
            items = items,
            key = { it.mangaId },
            contentType = { "favorite_card" }
        ) { fav ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onComicClick(fav.mangaId) }
                    .testTag("favorite_item_${fav.mangaId}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.68f)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    ComicCoverImage(
                        url = fav.coverUrl,
                        contentDescription = fav.title,
                        modifier = Modifier.fillMaxSize()
                    )
                    CategoryBadge(
                        category = fav.category,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = fav.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!fav.latestChapter.isNullOrBlank()) {
                    Text(
                        text = "Ch. ${fav.latestChapter}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentlyReadingGrid(
    isLoggedIn: Boolean,
    items: List<ReadingProgress>,
    resolvingMangaId: String?,
    onComicClick: (String) -> Unit,
    onContinueClick: (ReadingProgress) -> Unit
) {
    if (!isLoggedIn) {
        EmptyCollectionView(
            icon = Icons.Rounded.AutoStories,
            title = "Masuk untuk melihat progres bacaan",
            subtitle = "Riwayat membaca dipisahkan per akun dan disimpan secara lokal di perangkat ini."
        )
        return
    }
    if (items.isEmpty()) {
        EmptyCollectionView(
            icon = Icons.Rounded.AutoStories,
            title = "Belum ada komik yang sedang dibaca",
            subtitle = "Progres membaca Anda akan tersimpan otomatis di perangkat ini."
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(
            key = "local_notice_reading",
            contentType = "local_notice",
            span = { GridItemSpan(maxLineSpan) }
        ) {
            LocalHistoryNoticeBanner()
        }
        items(
            items = items,
            key = { it.mangaId },
            contentType = { "reading_card" }
        ) { progress ->
            val isResolving = resolvingMangaId == progress.mangaId
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onComicClick(progress.mangaId) }
                    .testTag("progress_item_${progress.mangaId}")
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.70f)
                            .clip(RoundedCornerShape(10.dp))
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
                                .padding(6.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (progress.isCompleted) {
                                BrandEmeraldStatus.copy(alpha = 0.92f)
                            } else {
                                BrandVioletPrimary.copy(alpha = 0.92f)
                            },
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = if (progress.isCompleted) "✓ Selesai" else "Dibaca",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = progress.mangaTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val pct = progress.progressPercentage.toInt().coerceIn(0, 100)
                    Text(
                        text = "Ch. ${progress.chapterNumber} • Hal. ${progress.lastReadPage + 1}/${progress.totalPages.coerceAtLeast(1)} ($pct%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val relativeTime = remember(progress.lastReadAt) {
                        formatRelativeTimeId(progress.lastReadAt)
                    }
                    Text(
                        text = relativeTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LinearProgressIndicator(
                        progress = { (progress.progressPercentage / 100f).coerceIn(0f, 1f) },
                        color = if (progress.isCompleted) BrandEmeraldStatus else BrandVioletPrimary,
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
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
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
                                style = MaterialTheme.typography.labelSmall,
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

@Composable
private fun HistoryList(
    isLoggedIn: Boolean,
    items: List<ReadingProgress>,
    onComicClick: (String) -> Unit,
    onResumeChapter: (ReadingProgress) -> Unit
) {
    if (!isLoggedIn) {
        EmptyCollectionView(
            icon = Icons.Rounded.History,
            title = "Masuk untuk melihat riwayat",
            subtitle = "Setiap akun memiliki riwayat membaca lokal terpisah di perangkat ini."
        )
        return
    }
    if (items.isEmpty()) {
        EmptyCollectionView(
            icon = Icons.Rounded.History,
            title = "Riwayat membaca masih kosong",
            subtitle = "Chapter yang Anda baca akan tersimpan otomatis secara lokal di perangkat ini."
        )
        return
    }
    val formatter = remember {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "local_notice_history", contentType = "local_notice") {
            LocalHistoryNoticeBanner()
        }
        items(
            items = items,
            key = { "${it.userId}_${it.chapterId}" },
            contentType = { "history_item" }
        ) { entry ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onResumeChapter(entry) }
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
                            .width(56.dp)
                            .height(80.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onComicClick(entry.mangaId) }
                    ) {
                        ComicCoverImage(
                            url = entry.coverUrl,
                            contentDescription = entry.mangaTitle,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.mangaTitle,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            if (entry.isCompleted) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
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
                            } else {
                                Text(
                                    text = "Sedang Dibaca",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandVioletPrimary
                                )
                            }
                        }

                        Text(
                            text = "Chapter ${entry.chapterNumber}" +
                                (entry.chapterTitle?.let { " — $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!entry.scanlationGroup.isNullOrBlank()) {
                            Text(
                                text = entry.scanlationGroup,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val pct = entry.progressPercentage.toInt().coerceIn(0, 100)
                        val formattedDate = remember(entry.lastReadAt) {
                            formatter.format(Date(entry.lastReadAt))
                        }
                        Text(
                            text = "Hal. ${entry.lastReadPage + 1}/${entry.totalPages.coerceAtLeast(1)} ($pct%) • $formattedDate",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCollectionView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
