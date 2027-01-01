package com.example

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.example.audio.AudioRouteSafety
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.ui.StudioRoute
import com.example.ui.StudioViewModel
import com.example.ui.screens.AiEnhanceScreen
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.EffectsStudioScreen
import com.example.ui.screens.ExportBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MixStudioScreen
import com.example.ui.screens.MyRecordingsScreen
import com.example.ui.screens.RecorderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VocalPresetsScreen
import com.example.ui.theme.DawThemeStore
import com.example.ui.theme.KobirStudioTheme
import com.example.ui.theme.LocalDawTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or AI operations
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        hideSystemBars()
        setContent {
            val themeMode by DawThemeStore.mode.collectAsStateWithLifecycle()
            KobirStudioTheme(themeMode = themeMode) {
                KobirStudioApp()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun hideSystemBars() {
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }
}

private data class NavTab(
    val route: StudioRoute,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val compactTabs = listOf(
    NavTab(StudioRoute.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(StudioRoute.RECORDER, Icons.Rounded.Mic, Icons.Outlined.Mic),
    NavTab(StudioRoute.PRESETS, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavTab(StudioRoute.AI_ENHANCE, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(StudioRoute.RECORDINGS, Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen)
)

private val railTabs = listOf(
    NavTab(StudioRoute.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(StudioRoute.RECORDER, Icons.Rounded.Mic, Icons.Outlined.Mic),
    NavTab(StudioRoute.PRESETS, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavTab(StudioRoute.EFFECTS, Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
    NavTab(StudioRoute.MIX, Icons.Rounded.Tune, Icons.Outlined.Tune),
    NavTab(StudioRoute.AI_ENHANCE, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(StudioRoute.EDITOR, Icons.Rounded.ContentCut, Icons.Outlined.ContentCut),
    NavTab(StudioRoute.RECORDINGS, Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen),
    NavTab(StudioRoute.SETTINGS, Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun KobirStudioApp(
    viewModel: StudioViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudioRoute.HOME.route

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val exportTarget by viewModel.exportTarget.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val lastExportResult by viewModel.lastExportResult.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // App opens and stays Landscape by default; ONLY Record screen switches to Portrait.
    LaunchedEffect(currentRoute) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val targetOrientation = if (currentRoute == StudioRoute.RECORDER.route) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
        }
    }

    val dawPlaying by viewModel.daw.engine.isPlaying.collectAsStateWithLifecycle()
    val playerPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()
    val anyAudioPlaying = dawPlaying || playerPlaying

    val audioRouteSafety = remember(context, viewModel) {
        AudioRouteSafety(context) { reason ->
            if (viewModel.daw.engine.isPlaying.value) {
                viewModel.daw.engine.pause()
                viewModel.showMessage(reason)
            }
            if (viewModel.player.isPlaying.value) {
                viewModel.player.pause()
                viewModel.showMessage(reason)
            }
        }
    }

    DisposableEffect(audioRouteSafety) {
        audioRouteSafety.register()
        onDispose {
            audioRouteSafety.unregister()
        }
    }

    LaunchedEffect(anyAudioPlaying) {
        if (anyAudioPlaying) {
            audioRouteSafety.requestFocus()
        } else {
            audioRouteSafety.abandonFocus()
        }
    }

    LaunchedEffect(statusToast) {
        val msg = statusToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    fun navigateTo(route: StudioRoute) {
        navController.navigate(route.route) {
            popUpTo(StudioRoute.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val theme = LocalDawTheme.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(theme.bgCharcoal, theme.bgVoid))
            )
    ) {
        val isExpanded = maxWidth >= 700.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = theme.panelDark,
                        contentColor = theme.textBright,
                        actionColor = theme.accent
                    )
                }
            },
            bottomBar = {
                val hideChrome = currentRoute == StudioRoute.EDITOR.route || currentRoute == StudioRoute.HOME.route
                if (!isExpanded && !hideChrome) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = 1.dp,
                            color = theme.border
                        )
                        NavigationBar(
                            containerColor = theme.navBarBg,
                            contentColor = theme.textBright
                        ) {
                        compactTabs.forEach { tab ->
                            val selected = currentRoute == tab.route.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.route.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (tab.route == StudioRoute.AI_ENHANCE) "AI" else tab.route.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = theme.accent,
                                    selectedTextColor = theme.accent,
                                    unselectedIconColor = theme.textDim,
                                    unselectedTextColor = theme.textDim,
                                    indicatorColor = theme.accentDim
                                )
                            )
                        }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val hideChrome = currentRoute == StudioRoute.EDITOR.route || currentRoute == StudioRoute.HOME.route
                if (isExpanded && !hideChrome) {
                    NavigationRail(
                        containerColor = theme.panelDark,
                        contentColor = theme.textBright
                    ) {
                        railTabs.forEach { tab ->
                            val selected = currentRoute == tab.route.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.route.label
                                    )
                                },
                                label = { Text(tab.route.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = theme.accent,
                                    selectedTextColor = theme.accent,
                                    unselectedIconColor = theme.textDim,
                                    unselectedTextColor = theme.textDim,
                                    indicatorColor = theme.accentDim
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val fullBleed = currentRoute == StudioRoute.EDITOR.route || currentRoute == StudioRoute.HOME.route
                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute.HOME.route,
                        modifier = if (fullBleed) Modifier.fillMaxSize() else Modifier.widthIn(max = 760.dp)
                    ) {
                        composable(StudioRoute.HOME.route) {
                            HomeScreen(
                                settings = settings,
                                recentRecordings = recordings,
                                onNavigate = ::navigateTo,
                                onPlayRecent = { viewModel.playRecordingQuick(it) },
                                onOpenSettings = { navigateTo(StudioRoute.SETTINGS) }
                            )
                        }
                        composable(StudioRoute.RECORDER.route) {
                            RecorderScreen(
                                viewModel = viewModel,
                                onNavigate = ::navigateTo
                            )
                        }
                        composable(StudioRoute.PRESETS.route) {
                            VocalPresetsScreen(viewModel = viewModel)
                        }
                        composable(StudioRoute.EFFECTS.route) {
                            EffectsStudioScreen(viewModel = viewModel)
                        }
                        composable(StudioRoute.MIX.route) {
                            MixStudioScreen(viewModel = viewModel)
                        }
                        composable(StudioRoute.AI_ENHANCE.route) {
                            AiEnhanceScreen(viewModel = viewModel)
                        }
                        composable(StudioRoute.EDITOR.route) {
                            AudioEditorScreen(
                                viewModel = viewModel,
                                onExitDaw = { navigateTo(StudioRoute.HOME) }
                            )
                        }
                        composable(StudioRoute.RECORDINGS.route) {
                            MyRecordingsScreen(
                                viewModel = viewModel,
                                onNavigate = ::navigateTo
                            )
                        }
                        composable(StudioRoute.SETTINGS.route) {
                            SettingsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    if (exportTarget != null) {
        ExportBottomSheet(
            entity = exportTarget!!,
            defaults = settings,
            isExporting = isExporting,
            lastResult = lastExportResult,
            onDismiss = { viewModel.dismissExportSheet() },
            onExport = { exportCfg, share -> viewModel.performExport(exportCfg, share) }
        )
    }
}
