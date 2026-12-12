package com.playfinder.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.playfinder.app.ui.ActivitiesScreen
import com.playfinder.app.ui.AlertsScreen
import com.playfinder.app.ui.DeepLinkContract
import com.playfinder.app.ui.DeepLinkParser
import com.playfinder.app.ui.DeepLinkTarget
import com.playfinder.app.ui.HomeScreen
import com.playfinder.app.ui.SettingsScreen
import com.playfinder.app.ui.theme.PlayFinderTheme
import dagger.hilt.android.AndroidEntryPoint

private object Routes {
    const val HOME = DeepLinkContract.TAB_HOME
    const val ACTIVITIES = DeepLinkContract.TAB_ACTIVITIES
    const val ALERTS = DeepLinkContract.TAB_ALERTS
    const val SETTINGS = DeepLinkContract.TAB_SETTINGS
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.HOME, "設施餘額", Icons.Filled.Home),
    Tab(Routes.ACTIVITIES, "活動/波局", Icons.Filled.DateRange),
    Tab(Routes.ALERTS, "放場通知", Icons.Filled.Notifications),
    Tab(Routes.SETTINGS, "帳戶", Icons.Filled.Settings)
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Notification deep link waiting to be applied by the shell. Held in
    // Compose state so onNewIntent (singleTop) can deliver a fresh target
    // to the already-running UI.
    private var deepLinkTarget by mutableStateOf<DeepLinkTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        deepLinkTarget = parseDeepLink(intent)
        setContent {
            PlayFinderTheme {
                AppShell(
                    deepLinkTarget = deepLinkTarget,
                    onDeepLinkConsumed = { deepLinkTarget = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDeepLink(intent)?.let { deepLinkTarget = it }
    }

    private fun parseDeepLink(intent: Intent?): DeepLinkTarget? {
        val extras = intent?.extras ?: return null
        return DeepLinkParser.parse(
            mapOf(
                DeepLinkContract.EXTRA_TAB to extras.getString(DeepLinkContract.EXTRA_TAB),
                DeepLinkContract.EXTRA_VENUE to extras.getString(DeepLinkContract.EXTRA_VENUE),
                DeepLinkContract.EXTRA_SPORT to extras.getString(DeepLinkContract.EXTRA_SPORT)
            )
        )
    }
}

@Composable
fun AppShell(
    deepLinkTarget: DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val nav = rememberNavController()

    LaunchedEffect(deepLinkTarget) {
        val target = deepLinkTarget ?: return@LaunchedEffect
        nav.navigate(target.tab) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        // Home consumes venue/sport itself; other tabs have nothing to apply.
        if (target.tab != Routes.HOME || (target.venue == null && target.sport == null)) {
            onDeepLinkConsumed()
        }
    }
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Insets are handled by each screen's TopAppBar and the NavigationBar,
        // so the shell must not add another layer of system-bar padding.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                TABS.forEach { tab ->
                    NavigationBarItem(
                        selected = current?.hierarchy?.any { it.route == tab.route } == true,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { pad ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(pad)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    deepLinkVenue = deepLinkTarget?.takeIf { it.tab == Routes.HOME }?.venue,
                    deepLinkSport = deepLinkTarget?.takeIf { it.tab == Routes.HOME }?.sport,
                    onDeepLinkConsumed = onDeepLinkConsumed
                )
            }
            composable(Routes.ACTIVITIES) { ActivitiesScreen() }
            composable(Routes.ALERTS) { AlertsScreen() }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}
