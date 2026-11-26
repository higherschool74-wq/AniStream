package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnimeSeries
import com.example.data.model.HomeFeedData
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.ui.components.AniStreamTopBrandBar
import com.example.ui.components.AnimeCarouselRow
import com.example.ui.components.FeaturedHeroBanner
import com.example.ui.components.ShimmerHomeSkeleton
import com.example.ui.theme.DarkInk
import com.example.ui.theme.LavenderPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.UiState

@Composable
fun HomeScreen(
    homeFeedState: UiState<HomeFeedData>,
    watchlistState: UiState<List<WatchlistItem>>,
    watchProgressState: UiState<List<WatchProgress>>,
    userEmail: String?,
    onAnimeClick: (Int) -> Unit,
    onWatchEpisode: (Int, Int) -> Unit,
    onToggleWatchlist: (AnimeSeries) -> Unit,
    onRemoveWatchProgress: (Int) -> Unit,
    onRetry: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val watchlistIds = when (watchlistState) {
        is UiState.Success -> watchlistState.data.map { it.animeId.toInt() }.toSet()
        else -> emptySet()
    }
    val progressList = when (watchProgressState) {
        is UiState.Success -> watchProgressState.data
        else -> emptyList()
    }
    val progressByAnimeId = progressList.associate { it.animeId.toInt() to it }

    Box(modifier = modifier.fillMaxSize()) {
        when (homeFeedState) {
            is UiState.Loading -> {
                ShimmerHomeSkeleton()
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
                        text = homeFeedState.message,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Check your connection and try again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)
                    )
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LavenderPrimary,
                            contentColor = DarkInk
                        )
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }

            is UiState.Success -> {
                val feed = homeFeedState.data
                val featured = feed.featured
                val featuredProgress = progressByAnimeId[featured.id]

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    item(key = "hero") {
                        FeaturedHeroBanner(
                            anime = featured,
                            inWatchlist = watchlistIds.contains(featured.id),
                            resumeEpisode = featuredProgress?.episodeNumber?.toInt(),
                            onWatchClick = {
                                onWatchEpisode(
                                    featured.id,
                                    featuredProgress?.episodeNumber?.toInt() ?: 1
                                )
                            },
                            onToggleWatchlist = { onToggleWatchlist(featured) },
                            onDetailsClick = { onAnimeClick(featured.id) }
                        )
                    }

                    if (progressList.isNotEmpty()) {
                        item(key = "continue_watching") {
                            val continueItems = progressList.map { prog ->
                                AnimeSeries(
                                    id = prog.animeId.toInt(),
                                    title = prog.title,
                                    romajiTitle = prog.title,
                                    coverUrl = prog.coverUrl,
                                    bannerUrl = prog.coverUrl,
                                    description = "",
                                    score = 0,
                                    episodes = prog.totalEpisodes.toInt().coerceAtLeast(1),
                                    year = 0,
                                    status = "",
                                    studio = "",
                                    genres = emptyList(),
                                    durationMins = 24,
                                    format = "TV"
                                )
                            }
                            AnimeCarouselRow(
                                title = stringResource(R.string.section_continue_watching),
                                items = continueItems,
                                progressByAnimeId = progressList.associate {
                                    it.animeId.toInt() to it.progressFraction
                                },
                                episodeBadgeByAnimeId = progressList.associate {
                                    it.animeId.toInt() to "Ep ${it.episodeNumber}"
                                },
                                onAnimeClick = { anime ->
                                    val ep = progressByAnimeId[anime.id]?.episodeNumber?.toInt() ?: 1
                                    onWatchEpisode(anime.id, ep)
                                },
                                onRemoveClick = { anime -> onRemoveWatchProgress(anime.id) }
                            )
                        }
                    }

                    item(key = "trending") {
                        AnimeCarouselRow(
                            title = stringResource(R.string.section_trending),
                            items = feed.trending,
                            progressByAnimeId = progressList.associate {
                                it.animeId.toInt() to it.progressFraction
                            },
                            onAnimeClick = { onAnimeClick(it.id) }
                        )
                    }

                    item(key = "new_releases") {
                        AnimeCarouselRow(
                            title = stringResource(R.string.section_new_releases),
                            items = feed.newReleases,
                            onAnimeClick = { onAnimeClick(it.id) }
                        )
                    }

                    item(key = "popular") {
                        AnimeCarouselRow(
                            title = stringResource(R.string.section_popular),
                            items = feed.popular,
                            onAnimeClick = { onAnimeClick(it.id) }
                        )
                    }

                    item(key = "top_rated") {
                        AnimeCarouselRow(
                            title = stringResource(R.string.section_top_rated),
                            items = feed.topRated,
                            onAnimeClick = { onAnimeClick(it.id) }
                        )
                    }
                }
            }
        }

        AniStreamTopBrandBar(
            userEmail = userEmail,
            onSignOutClick = onSignOutClick,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
