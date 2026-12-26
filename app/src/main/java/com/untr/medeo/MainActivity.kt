package com.untr.medeo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.untr.medeo.data.local.AppThemeMode
import com.untr.medeo.player.PlayerScreen
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.adaptive.rememberMedeoWindowClass
import com.untr.medeo.ui.adaptive.requestInteractiveRefreshRate
import com.untr.medeo.ui.components.MedeoButton as Button
import com.untr.medeo.ui.components.MedeoDialog
import com.untr.medeo.ui.components.MessageState
import com.untr.medeo.ui.detail.DetailScreen
import com.untr.medeo.ui.favorites.FavoritesScreen
import com.untr.medeo.ui.home.HomeScreen
import com.untr.medeo.ui.nav.Routes
import com.untr.medeo.ui.search.SearchScreen
import com.untr.medeo.ui.settings.AboutScreen
import com.untr.medeo.ui.settings.RuleRepositoryScreen
import com.untr.medeo.ui.settings.RulesScreen
import com.untr.medeo.ui.settings.SettingsCategory
import com.untr.medeo.ui.settings.SettingsOptionsScreen
import com.untr.medeo.ui.settings.SettingsScreen
import com.untr.medeo.ui.startup.StartupViewModel
import com.untr.medeo.ui.theme.MedeoTheme
import dagger.hilt.android.AndroidEntryPoint
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface

private const val SETTINGS_REFRESH_HINT_MS = 750L
private const val PAGE_SLIDE_MS = 170

private fun String?.isSettingsRoute(): Boolean =
    this == Routes.SETTINGS || this?.startsWith("${Routes.SETTINGS}/") == true

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideBetweenPages(): Boolean {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return from != Routes.PLAYER_PATTERN && to != Routes.PLAYER_PATTERN &&
        !(TopLevelDestination.entries.any { it.route == from } && TopLevelDestination.entries.any { it.route == to })
}

private fun NavGraphBuilder.medeoPage(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable () -> Unit
) {
    composable(route, arguments = arguments) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

private fun NavGraphBuilder.medeoTopLevelPage(
    destination: TopLevelDestination,
    windowClass: MedeoWindowClass,
    onDestinationClick: (TopLevelDestination) -> Unit,
    content: @Composable () -> Unit
) = medeoPage(destination.route) {
    if (windowClass.usesWideLayout) {
        Row(Modifier.fillMaxSize()) {
            MedeoNavigationRail(destination.route, onDestinationClick)
            Box(Modifier.weight(1f).fillMaxSize()) { content() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            MedeoBottomBar(destination.route, onDestinationClick)
        }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MedeoThemedRoot(window)
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MedeoThemedRoot(
    window: android.view.Window,
    startupViewModel: StartupViewModel = hiltViewModel()
) {
    val startupState = startupViewModel.uiState
    val dark = startupState.themeMode == AppThemeMode.NIGHT
    androidx.compose.runtime.LaunchedEffect(dark) {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MedeoTheme(darkTheme = dark) {
        MedeoAppRoot(startupViewModel = startupViewModel)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MedeoAppRoot(
    modifier: Modifier = Modifier,
    startupViewModel: StartupViewModel
) {
    val navController = rememberNavController()
    val view = LocalView.current
    DisposableEffect(navController, view) {
        var previousRoute: String? = null
        var restoreRefreshRate: (() -> Unit)? = null
        val resetRefreshRate = Runnable {
            restoreRefreshRate?.invoke()
            restoreRefreshRate = null
        }
        val destinationChanged = NavController.OnDestinationChangedListener { _, destination, _ ->
            val route = destination.route
            val settingsTransition = previousRoute != null && route != previousRoute &&
                (route.isSettingsRoute() || previousRoute.isSettingsRoute())
            previousRoute = route
            if (settingsTransition) {
                if (restoreRefreshRate == null) restoreRefreshRate = view.requestInteractiveRefreshRate()
                view.removeCallbacks(resetRefreshRate)
                view.postDelayed(resetRefreshRate, SETTINGS_REFRESH_HINT_MS)
            } else {
                view.removeCallbacks(resetRefreshRate)
                resetRefreshRate.run()
            }
        }
        navController.addOnDestinationChangedListener(destinationChanged)
        onDispose {
            navController.removeOnDestinationChangedListener(destinationChanged)
            view.removeCallbacks(resetRefreshRate)
            resetRefreshRate.run()
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val openDestination: (TopLevelDestination) -> Unit = { destination ->
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        navController.navigate(destination.route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val startupState = startupViewModel.uiState
    val windowClass = rememberMedeoWindowClass()
    val inPlayer = navController.currentBackStackEntryAsState().value?.destination?.route == Routes.PLAYER_PATTERN

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            enterTransition = {
                if (slideBetweenPages()) slideIntoContainer(SlideDirection.Start, tween(PAGE_SLIDE_MS, easing = LinearEasing))
                else EnterTransition.None
            },
            exitTransition = {
                if (slideBetweenPages()) ExitTransition.KeepUntilTransitionsFinished else ExitTransition.None
            },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = {
                if (slideBetweenPages()) slideOutOfContainer(SlideDirection.End, tween(PAGE_SLIDE_MS, easing = LinearEasing))
                else ExitTransition.None
            },
            // 视频延伸到屏幕边缘，由播放器单独为控件避让系统栏和开孔。
            modifier = (if (inPlayer) Modifier else Modifier.padding(innerPadding))
                .fillMaxSize()
                .clipToBounds()
                .background(MaterialTheme.colorScheme.background)
        ) {
            medeoTopLevelPage(TopLevelDestination.Home, windowClass, openDestination) {
                HomeScreen(
                    windowClass = windowClass,
                    onOpenSearch = { query -> navController.navigate(Routes.search(query)) },
                    onOpenHistory = { navController.navigate(Routes.HISTORY) },
                    onContinueRecent = { item -> navController.navigate(Routes.resumePlayer(item.sourceId, item.vodId)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenDetail = { item ->
                        navController.navigate(Routes.detail(item.sourceId, item.vodId))
                    }
                )
            }
            medeoPage(
                route = Routes.SEARCH_PATTERN,
                arguments = listOf(
                    navArgument("query") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) {
                SearchScreen(
                    windowClass = windowClass,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenDetail = { item ->
                        navController.navigate(Routes.detail(item.sourceId, item.vodId))
                    }
                )
            }
            medeoTopLevelPage(TopLevelDestination.Favorites, windowClass, openDestination) {
                FavoritesScreen(
                    windowClass = windowClass,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenDetail = { item ->
                        navController.navigate(Routes.detail(item.sourceId, item.vodId))
                    },
                    onContinueRecent = { item ->
                        navController.navigate(Routes.resumePlayer(item.sourceId, item.vodId))
                    }
                )
            }
            medeoPage(Routes.HISTORY) {
                FavoritesScreen(
                    windowClass = windowClass,
                    initiallyShowHistory = true,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenDetail = { item -> navController.navigate(Routes.detail(item.sourceId, item.vodId)) },
                    onContinueRecent = { item -> navController.navigate(Routes.resumePlayer(item.sourceId, item.vodId)) }
                )
            }
            medeoTopLevelPage(TopLevelDestination.Settings, windowClass, openDestination) {
                SettingsScreen(
                    windowClass = windowClass,
                    onOpenHistory = { navController.navigate(Routes.HISTORY) },
                    onOpenRules = { navController.navigate(Routes.RULES) { launchSingleTop = true } },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenCategory = { navController.navigate(it.route) }
                )
            }
            SettingsCategory.entries.forEach { category ->
                medeoPage(category.route) {
                    SettingsOptionsScreen(category, windowClass, onBack = { navController.popBackStack() })
                }
            }
            medeoPage(Routes.RULES) {
                RulesScreen(
                    windowClass = windowClass,
                    onBack = { navController.popBackStack() },
                    onOpenRepository = {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        navController.navigate(Routes.RULE_REPOSITORY) { launchSingleTop = true }
                    }
                )
            }
            medeoPage(Routes.RULE_REPOSITORY) {
                RuleRepositoryScreen(windowClass, onBack = { navController.popBackStack() })
            }
            medeoPage(Routes.ABOUT) {
                AboutScreen(windowClass, onBack = { navController.popBackStack() })
            }
            medeoPage(Routes.DETAIL_PATTERN) {
                DetailScreen(
                    windowClass = windowClass,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onPlay = { sourceId, vodId, playSourceIndex, episodeIndex ->
                        navController.navigate(
                            Routes.player(sourceId, vodId, playSourceIndex, episodeIndex)
                        )
                    }
                )
            }
            medeoPage(Routes.PLAYER_PATTERN) {
                PlayerScreen(
                    windowClass = windowClass,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }

    if (!startupState.loading && !startupState.disclaimerAccepted) {
        DisclaimerDialog(onAccept = startupViewModel::acceptDisclaimer)
    }
}

@Composable
private fun MedeoNavigationRail(
    currentRoute: String?,
    onDestinationClick: (TopLevelDestination) -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.width(92.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopLevelDestination.entries.forEach { destination ->
                DestinationTab(destination, currentRoute, onDestinationClick, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DisclaimerDialog(onAccept: () -> Unit) {
    MedeoDialog(
        onDismissRequest = {},
        title = {
            Text(
                text = "免责声明",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.free_app_notice),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text("本应用仅用于技术学习、个人研究和网络访问能力验证。")
                Text("应用不内置、不存储、不上传影视内容；搜索与播放结果来自用户自行启用的数据源。")
                Text("请确认你拥有合法授权后再访问相关内容，并遵守所在地法律法规和版权要求。")
                Text("继续使用即表示你已了解上述风险；不同意请停止使用并卸载本应用。")
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text("我已了解并继续")
            }
        }
    )
}

@Composable
private fun MedeoBottomBar(
    currentRoute: String?,
    onDestinationClick: (TopLevelDestination) -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            TopLevelDestination.entries.forEach { destination ->
                DestinationTab(destination, currentRoute, onDestinationClick, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DestinationTab(
    destination: TopLevelDestination,
    currentRoute: String?,
    onDestinationClick: (TopLevelDestination) -> Unit,
    modifier: Modifier
) {
    val selected = currentRoute == destination.route
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab) { onDestinationClick(destination) }
            .heightIn(min = 64.dp).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(destination.iconRes), destination.label, Modifier.size(25.dp), tint = tint)
        Text(destination.label, style = MaterialTheme.typography.labelMedium,
            color = tint, modifier = Modifier.padding(top = 3.dp))
    }
}

private enum class TopLevelDestination(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int
) {
    Home(Routes.HOME, "推荐", R.drawable.ic_nav_home),
    Favorites(Routes.FAVORITES, "收藏", R.drawable.ic_nav_favorite),
    Settings(Routes.SETTINGS, "设置", R.drawable.ic_nav_settings)
}

@Preview(showBackground = true)
@Composable
private fun MedeoAppRootPreview() {
    MedeoTheme {
        MessageState("Medeo")
    }
}
