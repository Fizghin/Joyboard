package com.joyboard.notchisland

import android.Manifest
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.joyboard.notchisland.ui.MainViewModel
import com.joyboard.notchisland.ui.screens.AboutScreen
import com.joyboard.notchisland.ui.screens.AppearanceScreen
import com.joyboard.notchisland.ui.screens.BlockedAppsScreen
import com.joyboard.notchisland.ui.screens.FeaturesScreen
import com.joyboard.notchisland.ui.screens.GesturesScreen
import com.joyboard.notchisland.ui.screens.HomeScreen
import com.joyboard.notchisland.ui.components.UpdateDialog
import com.joyboard.notchisland.ui.theme.NotchIslandTheme
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TouchApp
import com.joyboard.notchisland.ui.theme.AppSurfaces
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestPostNotifications()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val status by viewModel.status.collectAsStateWithLifecycle()
            NotchIslandTheme(themeMode = settings.themeMode) {
                NotchIslandApp(viewModel, status) { viewModel.clearStatus() }
                UpdateDialog(
                    state = updateState,
                    onInstall = { viewModel.installUpdate() },
                    onDismiss = { viewModel.dismissUpdate() },
                    onSkip = { viewModel.skipUpdate() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        viewModel.refreshWeatherArea()
        viewModel.ensureServiceRunning()
        viewModel.maybeCheckForUpdates()
    }

    private fun requestPostNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private data class Tab(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
    /** The filled version, shown while the tab is selected. */
    val selectedIcon: ImageVector,
)

private val tabs = listOf(
    Tab("home", R.string.island, Icons.Outlined.Home, Icons.Filled.Home),
    Tab("features", R.string.activities, Icons.Outlined.Bolt, Icons.Filled.Bolt),
    Tab("appearance", R.string.look, Icons.Outlined.Palette, Icons.Filled.Palette),
    Tab("gestures", R.string.gestures, Icons.Outlined.TouchApp, Icons.Filled.TouchApp),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotchIslandApp(
    viewModel: MainViewModel,
    status: String?,
    onStatusShown: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(status) {
        val message = status ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onStatusShown()
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isSubScreen = currentRoute == "blocked" || currentRoute == "about"
    // A big title that folds into the bar as the page scrolls, like the system's own settings.
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppSurfaces.page,
                    scrolledContainerColor = AppSurfaces.card,
                ),
                title = {
                    Text(
                        when (currentRoute) {
                            "features" -> stringResource(R.string.live_activities)
                            "appearance" -> stringResource(R.string.appearance)
                            "gestures" -> stringResource(R.string.gestures)
                            "blocked" -> stringResource(R.string.per_app_rules)
                            "about" -> stringResource(R.string.about)
                            else -> stringResource(R.string.app_name)
                        }
                    )
                },
                navigationIcon = {
                    if (isSubScreen) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (!isSubScreen) {
                        IconButton(onClick = { context.startActivity(Intent(context, VoiceActivity::class.java)) }) {
                            Icon(Icons.Outlined.Bolt, contentDescription = "Notch Voice")
                        }
                        IconButton(onClick = { navController.navigate("about") }) {
                            Icon(Icons.Default.Info, contentDescription = stringResource(R.string.about))
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!isSubScreen) {
                NavigationBar(containerColor = AppSurfaces.card, tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        val selected = backStackEntry?.destination?.hierarchy
                            ?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    if (selected) tab.selectedIcon else tab.icon,
                                    contentDescription = stringResource(tab.label)
                                )
                            },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        },
        containerColor = AppSurfaces.page
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Screens slide a little and fade, forwards and back, rather than cutting.
            NavHost(
                navController = navController,
                startDestination = "home",
                enterTransition = {
                    fadeIn(tween(220, delayMillis = 40)) + slideInHorizontally(tween(280)) { it / 12 }
                },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = {
                    fadeIn(tween(220, delayMillis = 40)) + slideInHorizontally(tween(280)) { -it / 12 }
                },
                popExitTransition = {
                    fadeOut(tween(140)) + slideOutHorizontally(tween(280)) { it / 12 }
                },
            ) {
                composable("home") {
                    HomeScreen(viewModel) { navController.navigate("appearance") }
                }
                composable("features") {
                    FeaturesScreen(viewModel) { navController.navigate("blocked") }
                }
                composable("appearance") { AppearanceScreen(viewModel) }
                composable("gestures") { GesturesScreen(viewModel) }
                composable("blocked") { BlockedAppsScreen(viewModel) }
                composable("about") { AboutScreen(viewModel) }
            }
        }
    }
}
