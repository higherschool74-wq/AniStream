package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.remote.CuratedAnimeFallback
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.UserLibraryRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.AmbientObsidianBackground
import com.example.ui.navigation.DetailRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.WatchlistRoute
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.AniStreamTheme
import com.example.ui.theme.LavenderLight
import com.example.ui.theme.LavenderPrimary
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.AniStreamViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AniStreamTheme {
                AppNavigation()
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AniStreamMainShell(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@Composable
fun AniStreamMainShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: AniStreamViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AniStreamViewModel(
                    catalogRepository = AnimeCatalogRepository(),
                    libraryRepository = UserLibraryRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val homeFeedState by viewModel.homeFeedState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val searchResultsState by viewModel.searchResultsState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val watchProgressState by viewModel.watchProgressState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute<HomeRoute>() || dest.hasRoute<ExploreRoute>() || dest.hasRoute<WatchlistRoute>()
    } ?: true

    val watchlistCount = (watchlistState as? UiState.Success)?.data?.size ?: 0

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        AmbientObsidianBackground {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (isTopLevel && !useRail) {
                        NavigationBar(
                            containerColor = ObsidianSurface.copy(alpha = 0.96f),
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            val homeSelected = currentDestination?.hasRoute<HomeRoute>() == true
                            NavigationBarItem(
                                selected = homeSelected,
                                onClick = { navigateTopLevel(HomeRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (homeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                                        contentDescription = stringResource(R.string.nav_home)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_home)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LavenderPrimary,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_home")
                            )

                            val exploreSelected = currentDestination?.hasRoute<ExploreRoute>() == true
                            NavigationBarItem(
                                selected = exploreSelected,
                                onClick = { navigateTopLevel(ExploreRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (exploreSelected) Icons.Rounded.Explore else Icons.Outlined.Explore,
                                        contentDescription = stringResource(R.string.nav_explore)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_explore)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LavenderPrimary,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_explore")
                            )

                            val watchlistSelected = currentDestination?.hasRoute<WatchlistRoute>() == true
                            NavigationBarItem(
                                selected = watchlistSelected,
                                onClick = { navigateTopLevel(WatchlistRoute) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (watchlistCount > 0) {
                                                Badge(
                                                    containerColor = LavenderPrimary,
                                                    contentColor = ObsidianSurface
                                                ) {
                                                    Text(watchlistCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (watchlistSelected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = stringResource(R.string.nav_watchlist)
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.nav_watchlist)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LavenderPrimary,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_watchlist")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevel && useRail) {
                        NavigationRail(
                            containerColor = ObsidianSurface.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            val homeSelected = currentDestination?.hasRoute<HomeRoute>() == true
                            NavigationRailItem(
                                selected = homeSelected,
                                onClick = { navigateTopLevel(HomeRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (homeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                                        contentDescription = stringResource(R.string.nav_home)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_home)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = LavenderLight,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.18f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_home")
                            )

                            val exploreSelected = currentDestination?.hasRoute<ExploreRoute>() == true
                            NavigationRailItem(
                                selected = exploreSelected,
                                onClick = { navigateTopLevel(ExploreRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (exploreSelected) Icons.Rounded.Explore else Icons.Outlined.Explore,
                                        contentDescription = stringResource(R.string.nav_explore)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_explore)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = LavenderLight,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.18f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_explore")
                            )

                            val watchlistSelected = currentDestination?.hasRoute<WatchlistRoute>() == true
                            NavigationRailItem(
                                selected = watchlistSelected,
                                onClick = { navigateTopLevel(WatchlistRoute) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (watchlistCount > 0) {
                                                Badge(containerColor = LavenderPrimary) {
                                                    Text(watchlistCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (watchlistSelected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = stringResource(R.string.nav_watchlist)
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.nav_watchlist)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = LavenderLight,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = LavenderPrimary.copy(alpha = 0.18f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_watchlist")
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    homeFeedState = homeFeedState,
                                    watchlistState = watchlistState,
                                    watchProgressState = watchProgressState,
                                    userEmail = userEmail,
                                    onAnimeClick = { id -> navController.navigate(DetailRoute(id)) },
                                    onWatchEpisode = { id, ep -> navController.navigate(PlayerRoute(id, ep)) },
                                    onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                                    onRemoveWatchProgress = { viewModel.removeWatchProgress(it) },
                                    onRetry = { viewModel.loadHomeFeed(forceRefresh = true) },
                                    onSignOutClick = {
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    }
                                )
                            }

                            composable<ExploreRoute> {
                                ExploreScreen(
                                    query = searchQuery,
                                    selectedGenre = selectedGenre,
                                    genres = viewModel.availableGenres,
                                    resultsState = searchResultsState,
                                    onQueryChange = { viewModel.updateSearchQuery(it) },
                                    onGenreSelect = { viewModel.selectGenre(it) },
                                    onAnimeClick = { id -> navController.navigate(DetailRoute(id)) }
                                )
                            }

                            composable<WatchlistRoute> {
                                WatchlistScreen(
                                    watchlistState = watchlistState,
                                    onAnimeClick = { id -> navController.navigate(DetailRoute(id)) },
                                    onRemoveClick = { id -> viewModel.removeFromWatchlist(id) },
                                    onExploreClick = { navigateTopLevel(ExploreRoute) }
                                )
                            }

                            composable<DetailRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<DetailRoute>()
                                AnimeDetailScreen(
                                    animeId = route.animeId,
                                    detailState = detailState,
                                    watchlistState = watchlistState,
                                    watchProgressState = watchProgressState,
                                    onLoadDetail = { viewModel.loadAnimeDetail(it) },
                                    onBack = { navController.popBackStack() },
                                    onWatchEpisode = { id, ep -> navController.navigate(PlayerRoute(id, ep)) },
                                    onToggleWatchlist = { viewModel.toggleWatchlist(it) }
                                )
                            }

                            composable<PlayerRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<PlayerRoute>()
                                val series = viewModel.getCachedOrFallbackAnime(route.animeId)
                                    ?: (detailState as? UiState.Success)?.data?.takeIf { it.id == route.animeId }
                                    ?: (watchProgressState as? UiState.Success)?.data
                                        ?.firstOrNull { it.animeId.toInt() == route.animeId }
                                        ?.let { prog ->
                                            CuratedAnimeFallback.catalog.first().copy(
                                                id = prog.animeId.toInt(),
                                                title = prog.title,
                                                coverUrl = prog.coverUrl,
                                                episodes = prog.totalEpisodes.toInt().coerceAtLeast(1)
                                            )
                                        }
                                    ?: CuratedAnimeFallback.catalog.first().copy(id = route.animeId)

                                val savedProgress = (watchProgressState as? UiState.Success)?.data
                                    ?.firstOrNull { it.animeId.toInt() == route.animeId }

                                PlayerScreen(
                                    anime = series,
                                    initialEpisode = route.episodeNumber,
                                    savedProgress = savedProgress,
                                    onSaveProgress = { anime, ep, pos, dur ->
                                        viewModel.saveWatchProgress(anime, ep, pos, dur)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
