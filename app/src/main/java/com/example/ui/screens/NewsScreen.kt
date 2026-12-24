package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.R
import com.example.core.LauncherStrings
import com.example.database.CachedNewsEntity
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.DarkGlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LauncherBackdrop
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassElevated
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LauncherUiState

@Composable
fun NewsScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
    onSelectCategory: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var selectedArticle by remember { mutableStateOf<CachedNewsEntity?>(null) }

    val categories = listOf(
        "all" to strings.catAll,
        "update" to strings.catUpdate,
        "event" to strings.catEvent,
        "contest" to strings.catContest,
        "maintenance" to strings.catMaintenance,
        "announcement" to strings.catAnnouncement,
    )

    val filtered = remember(state.newsItems, state.selectedNewsCategory) {
        if (state.selectedNewsCategory == "all") {
            state.newsItems
        } else {
            state.newsItems.filter { it.category.equals(state.selectedNewsCategory, ignoreCase = true) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_skyline,
            remoteUrl = state.branding?.homeBgUrl,
            dimAlpha = 0.62f,
            showParticles = false,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backToHome,
                        onClick = onBack,
                        testTag = "news_back_button",
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.newsTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                }

                if (state.isRefreshingNews) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = BrandOrangeMid,
                        strokeWidth = 2.4.dp,
                    )
                } else {
                    CircleGlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = strings.newsRefresh,
                        onClick = onRefresh,
                        testTag = "news_refresh_button",
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(categories, key = { it.first }) { (key, label) ->
                    val selected = state.selectedNewsCategory == key
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCategory(key) },
                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandOrangeMid,
                            selectedLabelColor = Color.Black,
                            containerColor = LauncherGlassElevated,
                            labelColor = TextSecondary,
                        ),
                        border = BorderStroke(1.dp, if (selected) BrandOrangeMid else LauncherGlassBorder),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "featured_banner") {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_news_banner)
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        AsyncImage(
                            model = R.drawable.img_news_banner,
                            contentDescription = strings.newsTitle,
                            placeholder = previewPainter,
                            error = previewPainter ?: painterResource(R.drawable.img_news_banner),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.78f),
                                    ),
                                )
                                .padding(16.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Column {
                                Text(
                                    text = state.branding?.serverName ?: "ميامي ار بي",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = strings.newsTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandOrangeMid,
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_news") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(40.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.newsEmpty,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        NewsItemCard(
                            item = item,
                            strings = strings,
                            onClick = { selectedArticle = item },
                        )
                    }
                }
            }
        }
    }

    selectedArticle?.let { article ->
        Dialog(onDismissRequest = { selectedArticle = null }) {
            GlassCard(cornerRadius = 24.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (strings.isArabic) article.titleAr else article.titleEn,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = article.publishedAt,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (strings.isArabic) article.bodyAr else article.bodyEn,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    DarkGlassButton(
                        text = strings.close,
                        onClick = { selectedArticle = null },
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewsItemCard(
    item: CachedNewsEntity,
    strings: LauncherStrings,
    onClick: () -> Unit,
) {
    val badgeColor = when (item.category.lowercase()) {
        "update" -> BrandOrangeMid
        "event" -> AccentEmerald
        "maintenance" -> StatusOfflineRed
        "contest" -> StatusWarningAmber
        else -> TextSecondary
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = LauncherGlassElevated,
        border = BorderStroke(1.dp, LauncherGlassBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = BrandOrangeMid,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = item.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                        )
                    }
                }
                Text(
                    text = item.publishedAt,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (strings.isArabic) item.titleAr else item.titleEn,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (strings.isArabic) item.bodyAr else item.bodyEn,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = if (strings.isArabic) item.titleAr else item.titleEn,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }
    }
}
