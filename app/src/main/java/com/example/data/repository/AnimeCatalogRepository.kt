package com.example.data.repository

import com.example.data.model.AnimeSeries
import com.example.data.model.HomeFeedData
import com.example.data.remote.AniListGraphQlService
import com.example.data.remote.CuratedAnimeFallback
import com.example.data.remote.GraphQlRequest
import com.example.data.remote.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

class AnimeCatalogRepository(
    private val api: AniListGraphQlService = AniListGraphQlService.create()
) {
    private val animeCache = ConcurrentHashMap<Int, AnimeSeries>().apply {
        CuratedAnimeFallback.catalog.forEach { put(it.id, it) }
    }
    private var cachedHomeFeed: HomeFeedData? = null

    suspend fun getHomeFeed(forceRefresh: Boolean = false): HomeFeedData {
        if (!forceRefresh) {
            cachedHomeFeed?.let { return it }
        }
        return try {
            coroutineScope {
                val trendingDeferred = async { fetchPage(TRENDING_QUERY, mapOf("perPage" to 16)) }
                val newReleasesDeferred = async { fetchPage(RELEASING_QUERY, mapOf("perPage" to 16)) }
                val popularDeferred = async { fetchPage(POPULAR_QUERY, mapOf("perPage" to 16)) }
                val topRatedDeferred = async { fetchPage(TOP_RATED_QUERY, mapOf("perPage" to 16)) }

                val trending = trendingDeferred.await()
                val newReleases = newReleasesDeferred.await()
                val popular = popularDeferred.await()
                val topRated = topRatedDeferred.await()

                val all = (trending + newReleases + popular + topRated)
                if (all.isEmpty()) {
                    return@coroutineScope CuratedAnimeFallback.homeFeed()
                }
                all.forEach { animeCache[it.id] = it }

                val featured = trending.firstOrNull { it.bannerUrl != it.coverUrl && it.bannerUrl.isNotBlank() }
                    ?: trending.firstOrNull()
                    ?: CuratedAnimeFallback.catalog.first()

                HomeFeedData(
                    featured = featured,
                    trending = trending.ifEmpty { CuratedAnimeFallback.catalog },
                    newReleases = newReleases.ifEmpty { CuratedAnimeFallback.catalog },
                    popular = popular.ifEmpty { CuratedAnimeFallback.catalog },
                    topRated = topRated.ifEmpty { CuratedAnimeFallback.catalog }
                ).also { cachedHomeFeed = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cachedHomeFeed ?: CuratedAnimeFallback.homeFeed()
        }
    }

    suspend fun searchAnime(query: String, genre: String?): List<AnimeSeries> {
        val trimmed = query.trim()
        val activeGenre = genre?.takeIf { it.isNotBlank() && it != "All" }
        return try {
            val variables = buildMap<String, Any?> {
                put("perPage", 30)
                if (trimmed.isNotEmpty()) put("search", trimmed)
                if (activeGenre != null) put("genre", activeGenre)
            }
            val results = fetchPage(SEARCH_QUERY, variables)
            results.forEach { animeCache[it.id] = it }
            if (results.isEmpty() && trimmed.isEmpty() && activeGenre == null) {
                CuratedAnimeFallback.catalog
            } else {
                results
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            filterLocalCache(trimmed, activeGenre)
        }
    }

    suspend fun getAnimeDetail(animeId: Int): AnimeSeries? {
        val cached = animeCache[animeId]
        return try {
            val response = api.querySingle(
                GraphQlRequest(
                    query = DETAIL_QUERY,
                    variables = mapOf("id" to animeId)
                )
            )
            val media = response.data?.Media?.toDomain()
            if (media != null) {
                animeCache[media.id] = media
                media
            } else {
                cached ?: CuratedAnimeFallback.catalog.find { it.id == animeId }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cached ?: CuratedAnimeFallback.catalog.find { it.id == animeId }
        }
    }

    fun getCachedAnime(animeId: Int): AnimeSeries? {
        return animeCache[animeId] ?: CuratedAnimeFallback.catalog.find { it.id == animeId }
    }

    private suspend fun fetchPage(query: String, variables: Map<String, Any?>): List<AnimeSeries> {
        val response = api.queryPage(GraphQlRequest(query = query, variables = variables))
        return response.data?.Page?.media
            ?.filter { it.id > 0 }
            ?.map { it.toDomain() }
            .orEmpty()
    }

    private fun filterLocalCache(query: String, genre: String?): List<AnimeSeries> {
        val pool = animeCache.values.distinctBy { it.id }
        return pool.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.romajiTitle.contains(query, ignoreCase = true) ||
                item.studio.contains(query, ignoreCase = true)
            val matchesGenre = genre == null ||
                item.genres.any { it.equals(genre, ignoreCase = true) }
            matchesQuery && matchesGenre
        }
    }

    private companion object {
        const val MEDIA_FIELDS = """
            id
            title { english romaji native }
            coverImage { extraLarge large medium }
            bannerImage
            description(asHtml: false)
            averageScore
            episodes
            seasonYear
            status
            duration
            format
            genres
            studios(isMain: true) { nodes { name } }
        """

        val TRENDING_QUERY = """
            query (${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val RELEASING_QUERY = """
            query (${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, status: RELEASING, sort: POPULARITY_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val POPULAR_QUERY = """
            query (${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, sort: POPULARITY_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val TOP_RATED_QUERY = """
            query (${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, sort: SCORE_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val SEARCH_QUERY = """
            query (${'$'}perPage: Int, ${'$'}search: String, ${'$'}genre: String) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, search: ${'$'}search, genre: ${'$'}genre, sort: POPULARITY_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val DETAIL_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME) {
                $MEDIA_FIELDS
              }
            }
        """.trimIndent()
    }
}
