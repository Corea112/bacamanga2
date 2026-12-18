package com.bacamanga.reader

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Precision
import coil.size.Size
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ImageQuality
import com.bacamanga.presentation.components.ErrorStateView
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandVioletBright
import com.bacamanga.ui.theme.BrandVioletPrimary
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    authState: AuthState,
    onBackClick: () -> Unit,
    onOpenChapterList: () -> Unit,
    onUnauthorized: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Hard auth gate inside ReaderScreen itself
    LaunchedEffect(authState) {
        if (authState is AuthState.Unauthenticated) {
            onUnauthorized()
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current

    var showControls by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    // Manage Android system bars fullscreen mode cleanly
    DisposableEffect(isFullscreen) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (isFullscreen) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    // Persist reading progress reliably whenever reader pauses, stops, or exits
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushProgressOnExit()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.flushProgressOnExit()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Jump to restored initial page when chapter loads
    LaunchedEffect(uiState.scrollTriggerId) {
        if (uiState.imageUrls.isNotEmpty() && uiState.initialScrollPage in uiState.imageUrls.indices) {
            listState.scrollToItem(uiState.initialScrollPage)
        }
    }

    // Reader canvas stays neutral dark so comic artwork is crisp and NEVER tinted/inverted
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0F))
    ) {
        val targetDecodeWidthPx = remember(constraints.maxWidth) {
            constraints.maxWidth.coerceIn(720, 1440)
        }

        // Notify ViewModel cleanly via snapshotFlow without forcing extra screen recompositions
        LaunchedEffect(listState, uiState.imageUrls) {
            val urls = uiState.imageUrls
            if (urls.isEmpty()) return@LaunchedEffect
            snapshotFlow {
                val total = urls.size
                val firstIdx = listState.firstVisibleItemIndex
                val lastVisibleIdx = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: firstIdx
                val reachedEnd = total == 1 ||
                    firstIdx >= total - 1 ||
                    (!listState.canScrollForward &&
                        (firstIdx > 0 || listState.firstVisibleItemScrollOffset > 0) &&
                        lastVisibleIdx >= total - 1)
                firstIdx to reachedEnd
            }
                .distinctUntilChanged()
                .collectLatest { (firstVisibleIndex, reachedChapterEnd) ->
                    viewModel.onPageVisible(firstVisibleIndex, reachedChapterEnd)
                }
        }

        // Preload next 4 pages once per URL using identical size & color config as ReaderPageImage
        val preloadedUrls = remember(uiState.currentChapter?.id, uiState.quality, targetDecodeWidthPx) {
            HashSet<String>()
        }
        LaunchedEffect(listState, uiState.imageUrls, targetDecodeWidthPx) {
            val urls = uiState.imageUrls
            if (urls.isEmpty()) return@LaunchedEffect
            val imageLoader = Coil.imageLoader(context)
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { firstIdx ->
                    for (offset in 1..4) {
                        val targetIndex = firstIdx + offset
                        if (targetIndex in urls.indices) {
                            val pageUrl = urls[targetIndex]
                            if (preloadedUrls.add(pageUrl)) {
                                val req = ImageRequest.Builder(context)
                                    .data(pageUrl)
                                    .size(Size(targetDecodeWidthPx, Dimension.Undefined))
                                    .precision(Precision.INEXACT)
                                    .allowRgb565(false)
                                    .crossfade(false)
                                    .build()
                                imageLoader.enqueue(req)
                            }
                        }
                    }
                }
        }

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = BrandVioletBright)
                        Text(
                            text = "Memuat halaman chapter...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
            uiState.errorMessage != null && uiState.imageUrls.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStateView(
                        message = uiState.errorMessage ?: "Gagal memuat halaman.",
                        onRetry = { viewModel.retryLoad() }
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showControls = !showControls
                        }
                        .testTag("reader_pages_list"),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(
                        items = uiState.imageUrls,
                        key = { index, url -> "${uiState.currentChapter?.id}_${index}_$url" },
                        contentType = { _, _ -> "comic_page" }
                    ) { index, url ->
                        ReaderPageImage(
                            url = url,
                            pageNumber = index + 1,
                            targetWidthPx = targetDecodeWidthPx
                        )
                    }

                    // Footer next/prev chapter card at end of chapter
                    item(key = "chapter_end_footer", contentType = "chapter_end_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val chLabel = uiState.currentChapter?.chapterNumber?.let {
                                if (it.isBlank()) "Oneshot" else "Chapter $it"
                            } ?: "Chapter"
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = BrandEmeraldStatus.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "✓ Selesai Dibaca",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandEmeraldStatus,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "Akhir dari $chLabel",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            uiState.currentChapter?.scanlationGroup?.let { group ->
                                Text(
                                    text = "Diterjemahkan oleh $group",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        uiState.previousChapter?.let {
                                            viewModel.loadChapterPages(it.id, 0)
                                        }
                                    },
                                    enabled = uiState.previousChapter != null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Sebelumnya", color = Color.White)
                                }
                                Button(
                                    onClick = {
                                        uiState.nextChapter?.let {
                                            viewModel.loadChapterPages(it.id, 0)
                                        } ?: onOpenChapterList()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (uiState.nextChapter != null) "Chapter Berikutnya"
                                        else "Daftar Chapter"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Overlay Controls
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xE611111B),
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            viewModel.flushProgressOnExit()
                            onBackClick()
                        },
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val chText = uiState.currentChapter?.chapterNumber?.let {
                            if (it.isBlank()) "Oneshot" else "Chapter $it"
                        } ?: "Memuat..."
                        Text(
                            text = chText,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildString {
                            if (uiState.comicTitle.isNotBlank()) append(uiState.comicTitle)
                            val group = uiState.currentChapter?.scanlationGroup
                            if (!group.isNullOrBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(group)
                            }
                        }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenChapterList,
                        modifier = Modifier.testTag("reader_chapter_list_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.List,
                            contentDescription = "Daftar Chapter",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { showQualitySheet = true },
                        modifier = Modifier.testTag("reader_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Pengaturan kualitas",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier.testTag("reader_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = "Layar penuh",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Overlay Controls
        AnimatedVisibility(
            visible = showControls && uiState.imageUrls.isNotEmpty(),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color(0xEB11111B),
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val total = uiState.imageUrls.size
                    val current = (uiState.currentPageIndex + 1).coerceIn(1, total)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "$current / $total",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (uiState.isCurrentChapterCompleted) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = BrandEmeraldStatus.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = "✓ Selesai",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandEmeraldStatus,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.clickable { showQualitySheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = null,
                                    tint = BrandVioletBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = uiState.quality.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (total > 1) {
                        Slider(
                            value = uiState.currentPageIndex.toFloat(),
                            onValueChange = { target ->
                                val pageIdx = target.toInt().coerceIn(0, total - 1)
                                coroutineScope.launch {
                                    listState.scrollToItem(pageIdx)
                                }
                            },
                            valueRange = 0f..(total - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = BrandVioletBright,
                                activeTrackColor = BrandVioletPrimary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.previousChapter != null) {
                                Color.White.copy(alpha = 0.14f)
                            } else Color.White.copy(alpha = 0.05f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = uiState.previousChapter != null) {
                                    uiState.previousChapter?.let {
                                        viewModel.loadChapterPages(it.id, 0)
                                    }
                                }
                                .testTag("reader_prev_chapter")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = if (uiState.previousChapter != null) Color.White else Color.Gray
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Sebelumnya",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uiState.previousChapter != null) Color.White else Color.Gray
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.nextChapter != null) {
                                BrandVioletPrimary
                            } else Color.White.copy(alpha = 0.05f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = uiState.nextChapter != null) {
                                    uiState.nextChapter?.let {
                                        viewModel.loadChapterPages(it.id, 0)
                                    }
                                }
                                .testTag("reader_next_chapter")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Berikutnya",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uiState.nextChapter != null) Color.White else Color.Gray
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = if (uiState.nextChapter != null) Color.White else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(onDismissRequest = { showQualitySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Kualitas Gambar Reader",
                    style = MaterialTheme.typography.titleLarge
                )
                ImageQuality.entries.forEach { quality ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setQuality(quality)
                                showQualitySheet = false
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = uiState.quality == quality,
                            onClick = {
                                viewModel.setQuality(quality)
                                showQualitySheet = false
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = quality.label,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = quality.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderPageImage(
    url: String,
    pageNumber: Int,
    targetWidthPx: Int
) {
    var retryToken by remember(url) { mutableIntStateOf(0) }
    val context = LocalContext.current

    val request = remember(url, retryToken, targetWidthPx, context) {
        ImageRequest.Builder(context)
            .data(url)
            .size(Size(targetWidthPx, Dimension.Undefined))
            .precision(Precision.INEXACT)
            .allowRgb565(false)
            .setParameter("retry_token", retryToken, memoryCacheKey = null)
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        contentScale = ContentScale.FillWidth
    )
    val state = painter.state

    // Strictly NO colorFilter / tint; full width, preserve aspect ratio, zero cropping
    Box(modifier = Modifier.fillMaxWidth()) {
        Image(
            painter = painter,
            contentDescription = "Halaman komik $pageNumber",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth()
        )
        when (state) {
            is AsyncImagePainter.State.Loading,
            is AsyncImagePainter.State.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .background(Color(0xFF14141E)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = BrandVioletBright,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "Memuat halaman $pageNumber...",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
            }
            is AsyncImagePainter.State.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(Color(0xFF1A1A26)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Halaman $pageNumber gagal dimuat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Button(
                            onClick = { retryToken++ },
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Muat Ulang")
                        }
                    }
                }
            }
            is AsyncImagePainter.State.Success -> Unit
        }
    }
}
