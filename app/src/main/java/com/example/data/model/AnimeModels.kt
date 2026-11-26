package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class AnimeSeries(
    val id: Int,
    val title: String,
    val romajiTitle: String,
    val coverUrl: String,
    val bannerUrl: String,
    val description: String,
    val score: Int,
    val episodes: Int,
    val year: Int,
    val status: String,
    val studio: String,
    val genres: List<String>,
    val durationMins: Int,
    val format: String
)

data class HomeFeedData(
    val featured: AnimeSeries,
    val trending: List<AnimeSeries>,
    val newReleases: List<AnimeSeries>,
    val popular: List<AnimeSeries>,
    val topRated: List<AnimeSeries>
)

data class EpisodeStream(
    val episodeNumber: Int,
    val title: String,
    val streamUrl: String,
    val sourceLabel: String
)

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val animeId: Long = 0L,
    val title: String = "",
    val coverUrl: String = "",
    val bannerUrl: String = "",
    val score: Long = 0L,
    val totalEpisodes: Long = 0L,
    val year: Long = 0L,
    val genres: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toAnimeSeries(): AnimeSeries = AnimeSeries(
        id = animeId.toInt(),
        title = title,
        romajiTitle = title,
        coverUrl = coverUrl,
        bannerUrl = bannerUrl.ifBlank { coverUrl },
        description = "",
        score = score.toInt(),
        episodes = totalEpisodes.toInt().coerceAtLeast(1),
        year = year.toInt(),
        status = "",
        studio = "",
        genres = genres,
        durationMins = 24,
        format = "TV"
    )
}

@Keep
@IgnoreExtraProperties
data class WatchProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val animeId: Long = 0L,
    val title: String = "",
    val coverUrl: String = "",
    val episodeNumber: Long = 1L,
    val totalEpisodes: Long = 12L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedEpisodes: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

object OpenStreamCatalog {
    private val openStreams = listOf(
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            "Blender Open Movie • Sintel (1080p)"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            "Blender Open Movie • Tears of Steel (1080p)"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            "Blender Open Movie • Big Buck Bunny (1080p)"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            "Blender Open Movie • Elephants Dream (1080p)"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            "HD Sample Stream • Blazes"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            "HD Sample Stream • Escapes"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            "HD Sample Stream • Adventure"
        ),
        Pair(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
            "HD Sample Stream • Joy"
        )
    )

    fun streamForEpisode(animeId: Int, episodeNumber: Int, customUrl: String? = null): EpisodeStream {
        val trimmedCustom = customUrl?.trim().orEmpty()
        if (trimmedCustom.startsWith("https://") || trimmedCustom.startsWith("http://")) {
            return EpisodeStream(
                episodeNumber = episodeNumber,
                title = "Episode $episodeNumber",
                streamUrl = trimmedCustom,
                sourceLabel = "Custom Stream URL"
            )
        }
        val idx = ((animeId + episodeNumber - 1).coerceAtLeast(0)) % openStreams.size
        val (url, label) = openStreams[idx]
        return EpisodeStream(
            episodeNumber = episodeNumber,
            title = "Episode $episodeNumber",
            streamUrl = url,
            sourceLabel = label
        )
    }
}
