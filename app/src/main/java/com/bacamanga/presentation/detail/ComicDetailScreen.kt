package com.bacamanga.presentation.detail

import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ChapterReadStatus
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.ReadingProgress
import com.bacamanga.presentation.components.CategoryBadge
import com.bacamanga.presentation.components.ComicCoverImage
import com.bacamanga.presentation.components.ErrorStateView
import com.bacamanga.presentation.components.StatusPill
import com.bacamanga.ui.theme.BrandAmberAccent
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandRoseError
import com.bacamanga.ui.theme.BrandVioletPrimary
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComicDetailScreen(
    viewModel: ComicDetailViewModel,
    onBackClick: () -> Unit,
    onReadChapter: (mangaId: String, mangaTitle: String, chapterId: String, startPage: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val chapterProgressMap by viewModel.chapterProgressMap.collectAsStateWithLifecycle()
    val latestProgress by viewModel.latestProgress.collectAsStateWithLifecycle()
    val continueTarget by viewModel.continueTarget.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var isDescriptionExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }
            }
            uiState.errorMessage != null && uiState.detail == null -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorStateView(
                            message = uiState.errorMessage ?: "Gagal memuat detail komik.",
                            onRetry = { viewModel.loadDetail() }
                        )
                    }
                }
            }
            uiState.detail != null -> {
                val detail = uiState.detail!!
                val chapters = uiState.chapters
                val progress = latestProgress
                val target = continueTarget

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    // Hero cover header
                    item(key = "hero_header", contentType = "hero_header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                        ) {
                            ComicCoverImage(
                                url = detail.coverUrl,
                                contentDescription = detail.title,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                                MaterialTheme.colorScheme.background
                                            )
                                        )
                                    )
                            )

                            // Top Action Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.45f)
                                ) {
                                    IconButton(
                                        onClick = onBackClick,
                                        modifier = Modifier.testTag("detail_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Kembali",
                                            tint = Color.White
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.45f)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Baca ${detail.title} bahasa Indonesia di BacaManga! https://mangadex.org/title/${detail.id}"
                                                    )
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(shareIntent, "Bagikan Komik")
                                                )
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = "Bagikan",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.45f)
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.toggleFavorite() },
                                            modifier = Modifier.testTag("detail_favorite_icon_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Favorit",
                                                tint = if (isFavorite) BrandRoseError else Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Metadata & Buttons
                    item(key = "metadata", contentType = "metadata") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (detail.category != ComicCategory.OTHER && detail.category != ComicCategory.SEMUA) {
                                    CategoryBadge(category = detail.category)
                                }
                                StatusPill(status = detail.status)
                                detail.genres.take(4).forEach { genre ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (detail.rating != null && detail.rating > 0.0) {
                                    val ratingText = remember(detail.rating) {
                                        String.format(Locale.US, "%.1f", detail.rating)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = BrandAmberAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = ratingText,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                                if (detail.followsCount != null) {
                                    val formatted = remember(detail.followsCount) {
                                        NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))
                                            .format(detail.followsCount)
                                    }
                                    Text(
                                        text = "$formatted Pengikut",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${chapters.size} Chapter ID",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Expandable Description
                            Text(
                                text = detail.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable {
                                    isDescriptionExpanded = !isDescriptionExpanded
                                }
                            )
                            if (detail.description.length > 120) {
                                Text(
                                    text = if (isDescriptionExpanded) "Tampilkan lebih sedikit" else "Baca selengkapnya",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        isDescriptionExpanded = !isDescriptionExpanded
                                    }
                                )
                            }

                            // Smart Continue Reading Card & Button (Kondisi A / B / C / D)
                            val hasIndonesianChapters = chapters.isNotEmpty()
                            if (target is ContinueTarget.UpToDate) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandEmeraldStatus.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DoneAll,
                                            contentDescription = null,
                                            tint = BrandEmeraldStatus,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Anda telah mencapai chapter terbaru yang tersedia (Ch. ${target.lastChapterNumber}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            } else if (progress != null && !progress.isCompleted) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Terakhir: Chapter ${progress.chapterNumber}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = "Hal. ${progress.lastReadPage + 1}/${progress.totalPages} (${progress.progressPercentage.toInt()}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (progress.progressPercentage / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50))
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    when (target) {
                                        is ContinueTarget.ResumeChapter -> {
                                            onReadChapter(
                                                detail.id,
                                                detail.title,
                                                target.chapterId,
                                                target.startPage
                                            )
                                        }
                                        is ContinueTarget.NextChapter -> {
                                            onReadChapter(
                                                detail.id,
                                                detail.title,
                                                target.chapterId,
                                                0
                                            )
                                        }
                                        is ContinueTarget.StartFromFirst -> {
                                            onReadChapter(
                                                detail.id,
                                                detail.title,
                                                target.chapterId,
                                                0
                                            )
                                        }
                                        is ContinueTarget.UpToDate -> {
                                            onShowMessage(
                                                "Anda telah mencapai chapter terbaru yang tersedia (Chapter ${target.lastChapterNumber})."
                                            )
                                        }
                                        null -> Unit
                                    }
                                },
                                enabled = hasIndonesianChapters && target != null,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (target is ContinueTarget.UpToDate) {
                                        BrandEmeraldStatus
                                    } else {
                                        BrandVioletPrimary
                                    },
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("detail_start_read_button")
                            ) {
                                Icon(
                                    imageVector = if (target is ContinueTarget.UpToDate) {
                                        Icons.Rounded.DoneAll
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val buttonLabel = when {
                                    !hasIndonesianChapters -> "Chapter Indonesia Belum Tersedia"
                                    target is ContinueTarget.ResumeChapter ->
                                        "Lanjutkan Membaca • Ch. ${target.chapterNumber} (Hal. ${target.startPage + 1})"
                                    target is ContinueTarget.NextChapter ->
                                        "Lanjutkan ke Ch. ${target.chapterNumber}"
                                    target is ContinueTarget.StartFromFirst ->
                                        "Mulai Baca (Ch. ${target.chapterNumber})"
                                    target is ContinueTarget.UpToDate ->
                                        "Sudah di Chapter Terbaru"
                                    else -> "Mulai Baca"
                                }
                                Text(
                                    text = buttonLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { viewModel.toggleFavorite() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isFavorite) "Tersimpan di Favorit" else "Tambahkan ke Favorit",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    // Tabs: Daftar Chapter | Info
                    item(key = "tabs", contentType = "tabs") {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            TabRow(selectedTabIndex = selectedTab) {
                                Tab(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    text = { Text("Daftar Chapter") }
                                )
                                Tab(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    text = { Text("Info") }
                                )
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        item(key = "chapter_sort_bar", contentType = "chapter_sort_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Terjemahan Bahasa Indonesia (${chapters.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { viewModel.toggleChapterSort() },
                                    modifier = Modifier.testTag("chapter_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapVert,
                                        contentDescription = "Urutkan chapter",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (uiState.isAscendingSort) "Terlama" else "Terbaru")
                                }
                            }
                        }

                        if (uiState.isChaptersLoading) {
                            item(key = "chapters_loading", contentType = "chapters_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else if (chapters.isEmpty()) {
                            item(key = "no_indonesian_chapters", contentType = "no_chapters") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = "Chapter bahasa Indonesia belum tersedia",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "BacaManga hanya menampilkan chapter berbahasa Indonesia resmi dari MangaDex.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = chapters,
                                key = { it.id },
                                contentType = { "chapter_row" }
                            ) { chapter ->
                                val chapterProgress = chapterProgressMap[chapter.id]
                                val isLatest = latestProgress?.chapterId == chapter.id
                                ChapterRowItem(
                                    chapter = chapter,
                                    progress = chapterProgress,
                                    isLastRead = isLatest,
                                    onClick = {
                                        val startPage = if (chapterProgress != null && !chapterProgress.isCompleted) {
                                            chapterProgress.lastReadPage
                                        } else {
                                            0
                                        }
                                        onReadChapter(detail.id, detail.title, chapter.id, startPage)
                                    }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            }
                        }
                    } else {
                        item(key = "comic_info_tab", contentType = "comic_info") {
                            ComicInfoSection(detail = detail)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterRowItem(
    chapter: ChapterItem,
    progress: ReadingProgress?,
    isLastRead: Boolean,
    onClick: () -> Unit
) {
    val readStatus = progress?.readStatus ?: ChapterReadStatus.UNREAD
    val rowBg = when (readStatus) {
        ChapterReadStatus.COMPLETED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ChapterReadStatus.READING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        ChapterReadStatus.UNREAD -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("chapter_item_${chapter.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Distinct icon per status: Completed (check), Reading (book/page), Unread (circle)
        when (readStatus) {
            ChapterReadStatus.COMPLETED -> {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selesai dibaca",
                    tint = BrandEmeraldStatus,
                    modifier = Modifier.size(22.dp)
                )
            }
            ChapterReadStatus.READING -> {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = "Sedang dibaca",
                    tint = BrandVioletPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            ChapterReadStatus.UNREAD -> {
                Icon(
                    imageVector = Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = "Belum dibaca",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = chapter.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = when (readStatus) {
                        ChapterReadStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                        ChapterReadStatus.READING -> MaterialTheme.colorScheme.primary
                        ChapterReadStatus.UNREAD -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isLastRead && readStatus == ChapterReadStatus.READING) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Terakhir",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            val meta = remember(chapter.publishedAt, chapter.scanlationGroup) {
                buildString {
                    if (chapter.publishedAt.isNotBlank()) append(chapter.publishedAt)
                    if (!chapter.scanlationGroup.isNullOrBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(chapter.scanlationGroup)
                    }
                }
            }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right-aligned live status chip
        when (readStatus) {
            ChapterReadStatus.COMPLETED -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BrandEmeraldStatus.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Selesai",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandEmeraldStatus,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            ChapterReadStatus.READING -> {
                val p = progress!!
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Hal. ${p.lastReadPage + 1}/${p.totalPages}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            ChapterReadStatus.UNREAD -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "Belum",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComicInfoSection(detail: ComicDetail) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        InfoRow(label = "Author", value = detail.author)
        InfoRow(label = "Artist", value = detail.artist)
        InfoRow(label = "Tipe Komik", value = detail.category.label)
        InfoRow(label = "Status Publikasi", value = detail.status.label)
        InfoRow(label = "Rating Konten", value = detail.contentRating)
        if (detail.year != null) {
            InfoRow(label = "Tahun Rilis", value = detail.year.toString())
        }
        if (detail.altTitles.isNotEmpty()) {
            InfoRow(label = "Judul Alternatif", value = detail.altTitles.joinToString("\n"))
        }
        if (detail.genres.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Genre & Tema",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    detail.genres.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Text(
                text = "Sumber data: MangaDex API (https://api.mangadex.org). Kredit terjemahan tetap dimiliki oleh grup penerjemah masing-masing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
