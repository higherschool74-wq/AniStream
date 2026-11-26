package com.example.data.remote

import com.example.data.model.AnimeSeries
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GraphQlRequest(
    val query: String,
    val variables: Map<String, Any?> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class AniListPageResponse(
    val data: AniListPageData? = null
)

@JsonClass(generateAdapter = true)
data class AniListPageData(
    val Page: AniListPage? = null
)

@JsonClass(generateAdapter = true)
data class AniListPage(
    val media: List<AniListMedia>? = null
)

@JsonClass(generateAdapter = true)
data class AniListSingleResponse(
    val data: AniListSingleData? = null
)

@JsonClass(generateAdapter = true)
data class AniListSingleData(
    val Media: AniListMedia? = null
)

@JsonClass(generateAdapter = true)
data class AniListMedia(
    val id: Int = 0,
    val title: AniListTitle? = null,
    val coverImage: AniListCoverImage? = null,
    val bannerImage: String? = null,
    val description: String? = null,
    val averageScore: Int? = null,
    val episodes: Int? = null,
    val seasonYear: Int? = null,
    val status: String? = null,
    val duration: Int? = null,
    val format: String? = null,
    val genres: List<String>? = null,
    val studios: AniListStudioConnection? = null
)

@JsonClass(generateAdapter = true)
data class AniListTitle(
    val english: String? = null,
    val romaji: String? = null,
    val native: String? = null
)

@JsonClass(generateAdapter = true)
data class AniListCoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
    val medium: String? = null
)

@JsonClass(generateAdapter = true)
data class AniListStudioConnection(
    val nodes: List<AniListStudio>? = null
)

@JsonClass(generateAdapter = true)
data class AniListStudio(
    val name: String? = null
)

interface AniListGraphQlService {
    @Headers("Content-Type: application/json", "Accept: application/json")
    @POST("/")
    suspend fun queryPage(@Body request: GraphQlRequest): AniListPageResponse

    @Headers("Content-Type: application/json", "Accept: application/json")
    @POST("/")
    suspend fun querySingle(@Body request: GraphQlRequest): AniListSingleResponse

    companion object {
        private const val BASE_URL = "https://graphql.anilist.co/"

        fun create(): AniListGraphQlService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            val client = OkHttpClient.Builder()
                .addInterceptor(logging)
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AniListGraphQlService::class.java)
        }
    }
}

fun AniListMedia.toDomain(): AnimeSeries {
    val cleanTitle = title?.english?.takeIf { it.isNotBlank() }
        ?: title?.romaji?.takeIf { it.isNotBlank() }
        ?: title?.native?.takeIf { it.isNotBlank() }
        ?: "Untitled Anime"
    val romaji = title?.romaji?.takeIf { it.isNotBlank() } ?: cleanTitle
    val cover = coverImage?.extraLarge ?: coverImage?.large ?: coverImage?.medium ?: ""
    val banner = bannerImage?.takeIf { it.isNotBlank() } ?: cover
    val cleanDesc = stripHtmlTags(description.orEmpty()).ifBlank {
        "An acclaimed animated series with rich worldbuilding, unforgettable characters, and kinetic cinematography."
    }
    val studioName = studios?.nodes?.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: "Animation Studio"
    val normalizedStatus = when (status) {
        "RELEASING" -> "Airing"
        "FINISHED" -> "Completed"
        "NOT_YET_RELEASED" -> "Upcoming"
        "CANCELLED" -> "Cancelled"
        else -> status?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Series"
    }
    return AnimeSeries(
        id = id,
        title = cleanTitle,
        romajiTitle = romaji,
        coverUrl = cover,
        bannerUrl = banner,
        description = cleanDesc,
        score = averageScore ?: 80,
        episodes = (episodes ?: 12).coerceAtLeast(1),
        year = seasonYear ?: 2024,
        status = normalizedStatus,
        studio = studioName,
        genres = genres?.take(6).orEmpty(),
        durationMins = duration ?: 24,
        format = format ?: "TV"
    )
}

private fun stripHtmlTags(raw: String): String {
    return raw
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#039;", "'")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
