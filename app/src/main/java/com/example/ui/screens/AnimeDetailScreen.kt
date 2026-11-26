package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AnimeSeries
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DarkInk
import com.example.ui.theme.LavenderLight
import com.example.ui.theme.LavenderPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianBorderStrong
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.ObsidianSurface3
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextSubtle
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailScreen(
    animeId: Int,
    detailState: UiState<AnimeSeries>,
    watchlistState: UiState<List<WatchlistItem>>,
    watchProgressState: UiState<List<WatchProgress>>,
    onLoadDetail: (Int) -> Unit,
    onBack: () -> Unit,
    onWatchEpisode: (Int, Int) -> Unit,
    onToggleWatchlist: (AnimeSeries) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(animeId) {
        onLoadDetail(animeId)
    }

    val inWatchlist = when (watchlistState) {
        is UiState.Success -> watchlistState.data.any { it.animeId.toInt() == animeId }
        else -> false
    }
    val progress = when (watchProgressState) {
        is UiState.Success -> watchProgressState.data.firstOrNull { it.animeId.toInt() == animeId }
        else -> null
    }
    val watchedSet = progress?.watchedEpisodes?.map { it.toInt() }?.toSet().orEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        when (detailState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LavenderPrimary)
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = detailState.message,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = { onLoadDetail(animeId) }) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }

            is UiState.Success -> {
                val anime = detailState.data
                val resumeEpisode = progress?.episodeNumber?.toInt() ?: 1
                val episodeCount = anime.episodes.coerceAtLeast(1).coerceAtMost(200)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 44.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                        ) {
                            AsyncImage(
                                model = anime.bannerUrl.ifBlank { anime.coverUrl },
                                contentDescription = anime.title,
                                placeholder = painterResource(id = R.drawable.img_auth_hero_banner),
                                error = painterResource(id = R.drawable.img_auth_hero_banner),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to ObsidianBg.copy(alpha = 0.35f),
                                            0.55f to ObsidianBg.copy(alpha = 0.78f),
                                            1.0f to ObsidianBg
                                        )
                                    )
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(126.dp)
                                    .aspectRatio(2f / 2.9f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ObsidianSurface2)
                                    .border(1.dp, ObsidianBorderStrong, RoundedCornerShape(16.dp))
                            ) {
                                AsyncImage(
                                    model = anime.coverUrl,
                                    contentDescription = anime.title,
                                    placeholder = painterResource(id = R.drawable.img_auth_hero_banner),
                                    error = painterResource(id = R.drawable.img_auth_hero_banner),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = anime.title,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = TextPrimary
                                )
                                if (anime.romajiTitle != anime.title && anime.romajiTitle.isNotBlank()) {
                                    Text(
                                        text = anime.romajiTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${anime.score}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AmberGold
                                    )
                                    Text("•", color = TextSubtle)
                                    Text(
                                        text = "${anime.episodes} Ep",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    anime.genres.forEach { genre ->
                                        Surface(
                                            color = Color.White.copy(alpha = 0.07f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, ObsidianBorder)
                                        ) {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { onWatchEpisode(anime.id, resumeEpisode) },
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LavenderPrimary,
                                    contentColor = DarkInk
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("detail_watch_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (progress != null) {
                                        stringResource(R.string.action_continue_ep, resumeEpisode)
                                    } else {
                                        "Watch Ep 1"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = { onToggleWatchlist(anime) },
                                shape = RoundedCornerShape(13.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (inWatchlist) LavenderPrimary.copy(alpha = 0.6f) else ObsidianBorderStrong
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (inWatchlist) LavenderPrimary.copy(alpha = 0.18f) else ObsidianSurface2,
                                    contentColor = if (inWatchlist) LavenderLight else TextPrimary
                                ),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("detail_watchlist_button")
                            ) {
                                Icon(
                                    imageVector = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (inWatchlist) {
                                        stringResource(R.string.action_in_my_list)
                                    } else {
                                        stringResource(R.string.action_my_list)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            text = anime.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }

                    item {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DetailMetaItem(stringResource(R.string.detail_label_studio), anime.studio)
                            DetailMetaItem(stringResource(R.string.detail_label_year), anime.year.toString())
                            DetailMetaItem(stringResource(R.string.detail_label_status), anime.status)
                            DetailMetaItem(stringResource(R.string.detail_label_duration), "${anime.durationMins} min")
                        }
                    }

                    item {
                        SectionHeader(
                            title = "${stringResource(R.string.detail_episodes_title)} (${anime.episodes})",
                            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                        )
                    }

                    val rows = (1..episodeCount).chunked(3)
                    items(rows.size) { rowIdx ->
                        val rowEpisodes = rows[rowIdx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowEpisodes.forEach { epNum ->
                                val isWatched = watchedSet.contains(epNum)
                                val isCurrent = progress?.episodeNumber?.toInt() == epNum
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                isCurrent -> LavenderPrimary.copy(alpha = 0.2f)
                                                isWatched -> LavenderPrimary.copy(alpha = 0.11f)
                                                else -> ObsidianSurface2
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (isCurrent || isWatched) LavenderPrimary.copy(alpha = 0.42f) else ObsidianBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onWatchEpisode(anime.id, epNum) }
                                        .testTag("episode_button_$epNum"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isWatched) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = LavenderLight,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = "EP $epNum",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isCurrent || isWatched) LavenderLight else TextSecondary
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowEpisodes.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianBg.copy(alpha = 0.72f))
                .border(1.dp, ObsidianBorderStrong, RoundedCornerShape(12.dp))
                .testTag("detail_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = TextPrimary
            )
        }
    }
}

@Composable
private fun DetailMetaItem(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextSubtle
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
    }
}
