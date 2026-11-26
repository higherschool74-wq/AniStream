package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object ExploreRoute

@Serializable
data object WatchlistRoute

@Serializable
data class DetailRoute(val animeId: Int)

@Serializable
data class PlayerRoute(val animeId: Int, val episodeNumber: Int)
