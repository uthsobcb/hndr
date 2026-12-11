package dev.uthsob.hndr.app.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.uthsob.hndr.core.designsystem.AppSnackbarHost
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.uthsob.hndr.feature.activity.ActivityScreen
import dev.uthsob.hndr.feature.collections.CollectionScreen
import dev.uthsob.hndr.feature.discover.DiscoverScreen
import dev.uthsob.hndr.feature.library.DismissedScreen
import dev.uthsob.hndr.feature.library.LibraryScreen
import dev.uthsob.hndr.feature.onboarding.OnboardingScreen
import dev.uthsob.hndr.feature.reader.ReaderScreen
import dev.uthsob.hndr.feature.settings.SettingsScreen
import dev.uthsob.hndr.feature.story.StoryScreen
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable data object OnboardingRoute
@Serializable data object DiscoverRoute
@Serializable data object LibraryRoute
@Serializable data object ActivityRoute
@Serializable data object SettingsRoute
@Serializable data object DismissedRoute
@Serializable data class StoryRoute(val id: Long)
@Serializable data class ReaderRoute(val id: Long)
@Serializable data class CollectionRoute(val id: Long)

private data class Tab(val route: Any, val type: KClass<*>, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(DiscoverRoute, DiscoverRoute::class, "Discover", Icons.Outlined.Style, Icons.Filled.Style),
    Tab(LibraryRoute, LibraryRoute::class, "Library", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    Tab(ActivityRoute, ActivityRoute::class, "Activity", Icons.Outlined.Insights, Icons.Filled.Insights),
    Tab(SettingsRoute, SettingsRoute::class, "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
fun HackerDeckNavHost(showOnboarding: Boolean, navController: NavHostController = rememberNavController()) {
    val snackbar = remember { SnackbarHostState() }
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val showBar = tabs.any { tab -> destination?.hierarchy?.any { it.hasRoute(tab.type) } == true }

    Scaffold(
        // Discover keeps its Skip/Undo/Save buttons at the bottom; lift toasts above them.
        snackbarHost = { AppSnackbarHost(snackbar, Modifier.padding(bottom = if (destination?.hasRoute(DiscoverRoute::class) == true) 88.dp else 0.dp)) },
        bottomBar = { if (showBar) AppBottomNavigation(navController, destination) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        NavHost(
            navController,
            startDestination = if (showOnboarding) OnboardingRoute else DiscoverRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn() + slideInHorizontally { it / 12 } },
            exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() },
            popExitTransition = { fadeOut() + slideOutHorizontally { it / 12 } },
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(onDone = {
                    navController.navigate(DiscoverRoute) { popUpTo(OnboardingRoute) { inclusive = true } }
                })
            }
            composable<DiscoverRoute> {
                DiscoverScreen(
                    snackbar = snackbar,
                    onOpenStory = { navController.navigate(StoryRoute(it)) },
                    onOpenLibrary = { navController.navigateTab(LibraryRoute) },
                    onOpenDismissed = { navController.navigate(DismissedRoute) },
                )
            }
            composable<LibraryRoute> {
                LibraryScreen(
                    snackbar = snackbar,
                    onOpenStory = { navController.navigate(StoryRoute(it)) },
                    onOpenCollection = { navController.navigate(CollectionRoute(it)) },
                )
            }
            composable<ActivityRoute> { ActivityScreen(onOpenStory = { navController.navigate(StoryRoute(it)) }) }
            composable<SettingsRoute> {
                SettingsScreen(snackbar = snackbar, onShowOnboarding = { navController.navigate(OnboardingRoute) })
            }
            composable<StoryRoute> {
                StoryScreen(
                    snackbar = snackbar,
                    onBack = { navController.popBackStack() },
                    onOpenReader = { navController.navigate(ReaderRoute(it)) },
                )
            }
            composable<ReaderRoute> { ReaderScreen(onBack = { navController.popBackStack() }) }
            composable<CollectionRoute> {
                CollectionScreen(snackbar = snackbar, onBack = { navController.popBackStack() }, onOpenStory = { navController.navigate(StoryRoute(it)) })
            }
            composable<DismissedRoute> {
                DismissedScreen(onBack = { navController.popBackStack() }, onOpenStory = { navController.navigate(StoryRoute(it)) })
            }
        }
    }
}

private fun NavHostController.navigateTab(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun AppBottomNavigation(navController: NavHostController, destination: androidx.navigation.NavDestination?) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            val selected = destination?.hierarchy?.any { it.hasRoute(tab.type) } == true
            NavigationBarItem(
                selected = selected,
                onClick = { navController.navigateTab(tab.route) },
                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}
