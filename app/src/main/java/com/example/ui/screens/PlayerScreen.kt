package com.example.ui.screens

import android.app.Activity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.AnimeSeries
import com.example.data.model.OpenStreamCatalog
import com.example.data.model.WatchProgress
import com.example.ui.theme.DarkInk
import com.example.ui.theme.LavenderLight
import com.example.ui.theme.LavenderPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    anime: AnimeSeries,
    initialEpisode: Int,
    savedProgress: WatchProgress?,
    onSaveProgress: (AnimeSeries, Int, Long, Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    var currentEpisode by remember(anime.id, initialEpisode) {
        mutableIntStateOf(initialEpisode.coerceIn(1, anime.episodes.coerceAtLeast(1)))
    }
    var customStreamUrl by remember { mutableStateOf<String?>(null) }
    var showCustomUrlDialog by remember { mutableStateOf(false) }
    var draftUrl by remember { mutableStateOf("") }

    val streamInfo = remember(anime.id, currentEpisode, customStreamUrl) {
        OpenStreamCatalog.streamForEpisode(anime.id, currentEpisode, customStreamUrl)
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableIntStateOf(1) }
    val speeds = remember { listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f) }

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionStamp by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val latestSaveCallback by rememberUpdatedState(onSaveProgress)
    val latestAnime by rememberUpdatedState(anime)

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    // Immersive system bars while inside PlayerScreen
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Load MediaItem whenever episode or custom stream changes
    LaunchedEffect(streamInfo.streamUrl) {
        playerError = null
        isBuffering = true
        exoPlayer.setMediaItem(MediaItem.fromUri(streamInfo.streamUrl))
        val resumePos = if (
            savedProgress != null &&
            savedProgress.episodeNumber.toInt() == currentEpisode &&
            savedProgress.durationMs > 0 &&
            savedProgress.positionMs < (savedProgress.durationMs * 0.95).toLong()
        ) {
            savedProgress.positionMs
        } else {
            0L
        }
        if (resumePos > 0L) {
            exoPlayer.seekTo(resumePos)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.currentPosition > 0L) {
                    latestSaveCallback(
                        latestAnime,
                        currentEpisode,
                        exoPlayer.currentPosition,
                        exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    latestSaveCallback(
                        latestAnime,
                        currentEpisode,
                        exoPlayer.duration.coerceAtLeast(0L),
                        exoPlayer.duration.coerceAtLeast(0L)
                    )
                    if (currentEpisode < latestAnime.episodes) {
                        currentEpisode += 1
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = error.localizedMessage ?: "Unable to play video stream"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            latestSaveCallback(
                latestAnime,
                currentEpisode,
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration.coerceAtLeast(0L)
            )
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll playback position and save to Firestore periodically
    LaunchedEffect(exoPlayer, currentEpisode) {
        var tick = 0
        while (true) {
            if (!isSeeking) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                currentPosMs = pos
                durationMs = dur
                seekFraction = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            }
            if (tick % 20 == 0 && exoPlayer.isPlaying && exoPlayer.currentPosition > 2000L) {
                latestSaveCallback(
                    latestAnime,
                    currentEpisode,
                    exoPlayer.currentPosition,
                    exoPlayer.duration.coerceAtLeast(0L)
                )
            }
            tick++
            delay(500L)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(controlsVisible, isPlaying, lastInteractionStamp) {
        if (controlsVisible && isPlaying) {
            delay(3600L)
            controlsVisible = false
        }
    }

    BackHandler {
        latestSaveCallback(
            anime,
            currentEpisode,
            exoPlayer.currentPosition.coerceAtLeast(0L),
            exoPlayer.duration.coerceAtLeast(0L)
        )
        onBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
                lastInteractionStamp = System.currentTimeMillis()
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { viewRef ->
                if (viewRef.player !== exoPlayer) {
                    viewRef.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering) {
            CircularProgressIndicator(
                color = LavenderPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (playerError != null) {
            Surface(
                color = ObsidianSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RoseDanger.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = playerError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RoseDanger
                    )
                    TextButton(onClick = {
                        playerError = null
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }) {
                        Text(stringResource(R.string.action_retry), color = LavenderLight)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Scrim
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            latestSaveCallback(
                                anime,
                                currentEpisode,
                                exoPlayer.currentPosition.coerceAtLeast(0L),
                                exoPlayer.duration.coerceAtLeast(0L)
                            )
                            onBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = anime.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Episode $currentEpisode of ${anime.episodes} • ${streamInfo.sourceLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            draftUrl = customStreamUrl.orEmpty()
                            showCustomUrlDialog = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .testTag("player_custom_stream_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = stringResource(R.string.player_custom_stream),
                            tint = LavenderLight
                        )
                    }
                }

                // Bottom Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Slider(
                        value = seekFraction,
                        onValueChange = { fraction ->
                            isSeeking = true
                            seekFraction = fraction
                            lastInteractionStamp = System.currentTimeMillis()
                        },
                        onValueChangeFinished = {
                            val targetMs = (seekFraction * durationMs).toLong().coerceAtLeast(0L)
                            exoPlayer.seekTo(targetMs)
                            currentPosMs = targetMs
                            isSeeking = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = LavenderPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_seek_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val nextPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(nextPos)
                                lastInteractionStamp = System.currentTimeMillis()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_rewind_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.cd_rewind_10),
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                lastInteractionStamp = System.currentTimeMillis()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LavenderPrimary)
                                .testTag("player_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                tint = DarkInk,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val dur = exoPlayer.duration.coerceAtLeast(0L)
                                val nextPos = if (dur > 0L) {
                                    (exoPlayer.currentPosition + 10_000L).coerceAtMost(dur)
                                } else {
                                    exoPlayer.currentPosition + 10_000L
                                }
                                exoPlayer.seekTo(nextPos)
                                lastInteractionStamp = System.currentTimeMillis()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_forward_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.cd_forward_10),
                                tint = Color.White
                            )
                        }

                        Text(
                            text = "${formatDuration(currentPosMs)} / ${formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                                lastInteractionStamp = System.currentTimeMillis()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_mute),
                                tint = Color.White
                            )
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    speedIndex = (speedIndex + 1) % speeds.size
                                    exoPlayer.setPlaybackSpeed(speeds[speedIndex])
                                    lastInteractionStamp = System.currentTimeMillis()
                                }
                                .testTag("player_speed_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = "${speeds[speedIndex]}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        if (currentEpisode < anime.episodes) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = LavenderPrimary.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(1.dp, LavenderPrimary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable {
                                        latestSaveCallback(
                                            anime,
                                            currentEpisode,
                                            exoPlayer.currentPosition.coerceAtLeast(0L),
                                            exoPlayer.duration.coerceAtLeast(0L)
                                        )
                                        currentEpisode += 1
                                        lastInteractionStamp = System.currentTimeMillis()
                                    }
                                    .testTag("player_next_episode_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_next_episode),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LavenderLight
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = null,
                                        tint = LavenderLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomUrlDialog) {
        AlertDialog(
            onDismissRequest = { showCustomUrlDialog = false },
            containerColor = ObsidianSurface2,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text(stringResource(R.string.player_custom_stream)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter an HTTPS .mp4 or .m3u8 stream URL, or leave blank to use the built-in HD open-license stream.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.player_custom_stream_hint)) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    customStreamUrl = draftUrl.trim().ifBlank { null }
                    showCustomUrlDialog = false
                }) {
                    Text("Apply", color = LavenderPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomUrlDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
