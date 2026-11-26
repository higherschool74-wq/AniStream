package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnimeSeries
import com.example.data.model.HomeFeedData
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.UserLibraryRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class AniStreamViewModel(
    private val catalogRepository: AnimeCatalogRepository,
    private val libraryRepository: UserLibraryRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _homeFeedState = MutableStateFlow<UiState<HomeFeedData>>(UiState.Loading)
    val homeFeedState: StateFlow<UiState<HomeFeedData>> = _homeFeedState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedGenre = MutableStateFlow("All")
    val selectedGenre: StateFlow<String> = _selectedGenre.asStateFlow()

    private val _searchResultsState = MutableStateFlow<UiState<List<AnimeSeries>>>(UiState.Loading)
    val searchResultsState: StateFlow<UiState<List<AnimeSeries>>> = _searchResultsState.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<AnimeSeries>>(UiState.Loading)
    val detailState: StateFlow<UiState<AnimeSeries>> = _detailState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> =
        libraryRepository.observeWatchlist(currentUserId)
            .map<List<WatchlistItem>, UiState<List<WatchlistItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing watchlist", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load watchlist"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val watchProgressState: StateFlow<UiState<List<WatchProgress>>> =
        libraryRepository.observeWatchProgress(currentUserId)
            .map<List<WatchProgress>, UiState<List<WatchProgress>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing watch progress", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load watch history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val availableGenres = listOf(
        "All",
        "Action",
        "Adventure",
        "Comedy",
        "Drama",
        "Fantasy",
        "Sci-Fi",
        "Slice of Life",
        "Mystery",
        "Thriller",
        "Supernatural",
        "Romance"
    )

    private var searchJob: Job? = null

    init {
        loadHomeFeed()
        triggerSearch(immediate = true)
    }

    fun loadHomeFeed(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _homeFeedState.value = UiState.Loading
            try {
                val feed = catalogRepository.getHomeFeed(forceRefresh)
                _homeFeedState.value = UiState.Success(feed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _homeFeedState.value = UiState.Error(e.localizedMessage ?: "Failed to load catalog")
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        triggerSearch(immediate = false)
    }

    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
        triggerSearch(immediate = true)
    }

    private fun triggerSearch(immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(300L)
            _searchResultsState.value = UiState.Loading
            try {
                val results = catalogRepository.searchAnime(_searchQuery.value, _selectedGenre.value)
                _searchResultsState.value = UiState.Success(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _searchResultsState.value = UiState.Error(e.localizedMessage ?: "Search failed")
            }
        }
    }

    fun loadAnimeDetail(animeId: Int) {
        viewModelScope.launch {
            val cached = catalogRepository.getCachedAnime(animeId)
            if (cached != null) {
                _detailState.value = UiState.Success(cached)
            } else {
                _detailState.value = UiState.Loading
            }
            try {
                val fresh = catalogRepository.getAnimeDetail(animeId)
                if (fresh != null) {
                    _detailState.value = UiState.Success(fresh)
                } else if (cached == null) {
                    _detailState.value = UiState.Error("Anime details not found")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached == null) {
                    _detailState.value = UiState.Error(e.localizedMessage ?: "Failed to load details")
                }
            }
        }
    }

    fun getCachedOrFallbackAnime(animeId: Int): AnimeSeries? {
        return catalogRepository.getCachedAnime(animeId)
    }

    fun toggleWatchlist(anime: AnimeSeries) {
        viewModelScope.launch {
            val result = libraryRepository.toggleWatchlist(currentUserId, anime)
            result.onSuccess { added ->
                _actionMessage.value = if (added) {
                    "Added ${anime.title} to My List"
                } else {
                    "Removed ${anime.title} from My List"
                }
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not update My List"
            }
        }
    }

    fun removeFromWatchlist(animeId: Int) {
        viewModelScope.launch {
            libraryRepository.removeFromWatchlist(currentUserId, animeId)
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not remove from My List"
                }
        }
    }

    fun saveWatchProgress(
        anime: AnimeSeries,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long
    ) {
        viewModelScope.launch {
            libraryRepository.saveWatchProgress(
                userId = currentUserId,
                anime = anime,
                episodeNumber = episodeNumber,
                positionMs = positionMs,
                durationMs = durationMs
            )
        }
    }

    fun removeWatchProgress(animeId: Int) {
        viewModelScope.launch {
            libraryRepository.removeWatchProgress(currentUserId, animeId)
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private companion object {
        const val TAG = "AniStreamVM"
    }
}
