package io.github.sadashi.narou.reader.navigation

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.sadashi.narou.reader.feature.bookmark.BookmarkRoute
import io.github.sadashi.narou.reader.feature.detail.DetailRoute
import io.github.sadashi.narou.reader.feature.episode.EpisodeRoute
import io.github.sadashi.narou.reader.feature.search.SearchRoute
import io.github.sadashi.narou.reader.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

@Serializable
sealed interface NarouRoute {
    @Serializable
    data object Search : NarouRoute

    @Serializable
    data object Bookmark : NarouRoute

    @Serializable
    data object Settings : NarouRoute

    @Serializable
    data class Detail(val ncode: String) : NarouRoute

    @Serializable
    data class Episode(
        val ncode: String,
        val episodeNumber: Int,
        val totalEpisodes: Int,
        val novelType: String,
        val restoreBookmark: Boolean = false,
    ) : NarouRoute
}

private enum class TopLevelDestination(
    val route: NarouRoute,
    val label: String,
    val icon: ImageVector,
) {
    BOOKMARK(NarouRoute.Bookmark, "Bookmark", Icons.Default.Bookmark),
    SEARCH(NarouRoute.Search, "Search", Icons.Default.Search),
    SETTINGS(NarouRoute.Settings, "Settings", Icons.Default.Settings),
}

@Composable
fun NarouNavHost(
    appVersion: String,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val showBottomBar = TopLevelDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
        ),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.hasRoute(destination.route::class)
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = NarouRoute.Bookmark,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<NarouRoute.Bookmark> {
                BookmarkRoute(
                    onNovelClick = { ncode ->
                        navController.navigate(NarouRoute.Detail(ncode))
                    },
                )
            }

            composable<NarouRoute.Search> {
                SearchRoute(
                    onNovelClick = { ncode ->
                        navController.navigate(NarouRoute.Detail(ncode))
                    },
                )
            }

            composable<NarouRoute.Settings> {
                SettingsRoute(appVersion = appVersion)
            }

            composable<NarouRoute.Detail> {
                DetailRoute(
                    onBackClick = { navController.popBackStack() },
                    onEpisodeClick = { ncode, episodeNumber, totalEpisodes, novelType ->
                        navController.navigate(
                            NarouRoute.Episode(
                                ncode = ncode,
                                episodeNumber = episodeNumber,
                                totalEpisodes = totalEpisodes,
                                novelType = novelType.name,
                                restoreBookmark = false,
                            ),
                        )
                    },
                    onContinueReadingClick = { ncode, episodeNumber, totalEpisodes, novelType ->
                        navController.navigate(
                            NarouRoute.Episode(
                                ncode = ncode,
                                episodeNumber = episodeNumber,
                                totalEpisodes = totalEpisodes,
                                novelType = novelType.name,
                                restoreBookmark = true,
                            ),
                        )
                    },
                )
            }

            composable<NarouRoute.Episode> {
                EpisodeRoute(
                    onBackClick = { navController.popBackStack() },
                )
            }
        }
    }
}
