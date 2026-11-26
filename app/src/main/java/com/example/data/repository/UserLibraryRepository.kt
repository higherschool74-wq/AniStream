package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AnimeSeries
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserLibraryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/watchlist"
        emitAll(
            db.collection("users").document(userId).collection("watchlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWatchProgress(userId: String): Flow<List<WatchProgress>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/watchProgress"
        emitAll(
            db.collection("users").document(userId).collection("watchProgress")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun toggleWatchlist(userId: String, anime: AnimeSeries): Result<Boolean> {
        var docPath = "users/$userId/watchlist/${anime.id}"
        return try {
            val uid = requireUserId(userId)
            val docId = anime.id.toString()
            require(anime.id > 0) { "Invalid anime ID" }
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            docPath = docRef.path

            val existingDoc = docRef.get().await()
            if (existingDoc.exists()) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val safeTitle = anime.title.trim().take(200).ifBlank { "Untitled Anime" }
                val safeGenres = anime.genres.take(10).map { it.take(60) }
                val payload = mapOf(
                    "userId" to uid,
                    "animeId" to anime.id.toLong(),
                    "title" to safeTitle,
                    "coverUrl" to anime.coverUrl.take(600),
                    "bannerUrl" to anime.bannerUrl.take(600),
                    "score" to anime.score.coerceIn(0, 100).toLong(),
                    "totalEpisodes" to anime.episodes.coerceIn(0, 5000).toLong(),
                    "year" to anime.year.coerceIn(0, 2100).toLong(),
                    "genres" to safeGenres,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(userId: String, animeId: Int): Result<Unit> {
        var docPath = "users/$userId/watchlist/$animeId"
        return try {
            val uid = requireUserId(userId)
            require(animeId > 0) { "Invalid anime ID" }
            val docRef = db.collection("users").document(uid).collection("watchlist").document(animeId.toString())
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWatchProgress(
        userId: String,
        anime: AnimeSeries,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        var docPath = "users/$userId/watchProgress/${anime.id}"
        return try {
            val uid = requireUserId(userId)
            require(anime.id > 0) { "Invalid anime ID" }
            val safeEpisode = episodeNumber.coerceIn(1, 5000)
            val safeTotal = anime.episodes.coerceIn(0, 5000)
            val safePos = positionMs.coerceIn(0L, 86_400_000L)
            val safeDur = durationMs.coerceIn(0L, 86_400_000L)
            val safeTitle = anime.title.trim().take(200).ifBlank { "Untitled Anime" }
            val safeCover = anime.coverUrl.take(600)

            val docRef = db.collection("users").document(uid)
                .collection("watchProgress").document(anime.id.toString())
            docPath = docRef.path

            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existingWatched = snapshot.toObject(
                    WatchProgress::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.watchedEpisodes.orEmpty()
                val updatedWatched = (existingWatched + safeEpisode.toLong())
                    .distinct()
                    .sorted()
                    .takeLast(500)

                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "coverUrl" to safeCover,
                        "episodeNumber" to safeEpisode.toLong(),
                        "totalEpisodes" to safeTotal.toLong(),
                        "positionMs" to safePos,
                        "durationMs" to safeDur,
                        "watchedEpisodes" to updatedWatched,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "animeId" to anime.id.toLong(),
                        "title" to safeTitle,
                        "coverUrl" to safeCover,
                        "episodeNumber" to safeEpisode.toLong(),
                        "totalEpisodes" to safeTotal.toLong(),
                        "positionMs" to safePos,
                        "durationMs" to safeDur,
                        "watchedEpisodes" to listOf(safeEpisode.toLong()),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeWatchProgress(userId: String, animeId: Int): Result<Unit> {
        var docPath = "users/$userId/watchProgress/$animeId"
        return try {
            val uid = requireUserId(userId)
            require(animeId > 0) { "Invalid anime ID" }
            val docRef = db.collection("users").document(uid)
                .collection("watchProgress").document(animeId.toString())
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
