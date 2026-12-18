package com.bacamanga.presentation.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.ui.theme.BrandAmberAccent
import com.bacamanga.ui.theme.BrandCyanAccent
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandVioletBright
import com.bacamanga.ui.theme.BrandVioletDeep
import com.bacamanga.ui.theme.BrandVioletPrimary

@Composable
fun BacaMangaWordmark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(BrandVioletPrimary, BrandVioletDeep)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = "Logo BacaManga",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append("Baca")
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append("Manga")
                }
            },
            style = MaterialTheme.typography.titleLarge
        )
    }
}

@Composable
fun ComicCoverImage(
    url: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val placeholderPainter = remember(surfaceVariant) { ColorPainter(surfaceVariant) }
    var hasError by remember(url) { mutableStateOf(false) }

    val request = remember(url, context) {
        ImageRequest.Builder(context)
            .data(url)
            .precision(Precision.INEXACT)
            .allowRgb565(false)
            .crossfade(false)
            .build()
    }

    // Strictly NO colorFilter or tint so cover art never shifts colors across themes
    Box(
        modifier = modifier.background(surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            placeholder = placeholderPainter,
            error = placeholderPainter,
            fallback = placeholderPainter,
            onError = { hasError = true },
            onSuccess = { if (hasError) hasError = false }
        )
        if (hasError || url.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Rounded.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun ComicPosterCard(
    comic: ComicSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    readingProgress: com.bacamanga.domain.model.ReadingProgress? = null,
    onContinueClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .width(124.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("comic_card_${comic.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            ComicCoverImage(
                url = comic.coverUrl,
                contentDescription = comic.title,
                modifier = Modifier.fillMaxSize()
            )
            // Category badge top-left
            if (comic.category != ComicCategory.SEMUA && comic.category != ComicCategory.OTHER) {
                CategoryBadge(
                    category = comic.category,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }
            // Status dot/pill bottom-left
            if (comic.status == ComicStatus.ONGOING || comic.status == ComicStatus.COMPLETED) {
                StatusPill(
                    status = comic.status,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                )
            }
            // Subtle progress bar at bottom edge when user has reading progress
            if (readingProgress != null) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (readingProgress.progressPercentage / 100f).coerceIn(0f, 1f) },
                    color = if (readingProgress.isCompleted) BrandEmeraldStatus else BrandVioletBright,
                    trackColor = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = comic.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val subtitle = remember(comic.latestChapter, comic.status) {
            if (!comic.latestChapter.isNullOrBlank()) {
                "Ch. ${comic.latestChapter}"
            } else {
                comic.status.label
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (readingProgress != null && onContinueClick != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (readingProgress.isCompleted) {
                    BrandEmeraldStatus.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onContinueClick)
                    .testTag("card_continue_${comic.id}")
            ) {
                Text(
                    text = if (readingProgress.isCompleted) {
                        "✓ Lanjut Ch. ${readingProgress.chapterNumber}"
                    } else {
                        "Lanjut Ch. ${readingProgress.chapterNumber}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (readingProgress.isCompleted) {
                        BrandEmeraldStatus
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

fun formatRelativeTimeId(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return ""
    val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1 -> "Baru saja"
        minutes < 60 -> "$minutes mnt lalu"
        hours < 24 -> "$hours jam lalu"
        days == 1L -> "Kemarin"
        days < 7L -> "$days hari lalu"
        else -> java.text.SimpleDateFormat(
            "dd MMM yyyy",
            java.util.Locale.forLanguageTag("id-ID")
        ).format(java.util.Date(timestampMs))
    }
}

@Composable
fun CategoryBadge(
    category: ComicCategory,
    modifier: Modifier = Modifier
) {
    val bgColor = when (category) {
        ComicCategory.MANHWA -> BrandVioletPrimary.copy(alpha = 0.90f)
        ComicCategory.MANGA -> BrandIndigoColor().copy(alpha = 0.90f)
        ComicCategory.MANHUA -> BrandAmberAccent.copy(alpha = 0.90f)
        else -> Color.Black.copy(alpha = 0.72f)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun BrandIndigoColor(): Color = BrandCyanAccent

@Composable
fun StatusPill(
    status: ComicStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (status) {
        ComicStatus.ONGOING -> BrandVioletBright.copy(alpha = 0.90f) to Color.White
        ComicStatus.COMPLETED -> BrandEmeraldStatus.copy(alpha = 0.90f) to Color.White
        ComicStatus.HIATUS -> BrandAmberAccent.copy(alpha = 0.90f) to Color.White
        else -> Color.Black.copy(alpha = 0.70f) to Color.White
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val highlightColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    Box(
        modifier = modifier.drawWithCache {
            val colors = listOf(baseColor, highlightColor, baseColor)
            onDrawBehind {
                val offset = translate
                drawRect(
                    brush = Brush.linearGradient(
                        colors = colors,
                        start = Offset(offset - 300f, 0f),
                        end = Offset(offset, 300f)
                    )
                )
            }
        }
    )
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                modifier = Modifier.testTag("retry_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Coba Lagi")
            }
        }
    }
}
