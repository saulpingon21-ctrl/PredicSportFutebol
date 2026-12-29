package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.BottomNavDestination
import com.example.ui.PredicSportViewModel
import com.example.ui.screens.AnalysisSummaryScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MatchDetailScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.PredicSportTheme
import com.example.ui.theme.TextSecondary

private const val ROUTE_DETAIL = "detail/{fixtureId}"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_SOURCES = "sources"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PredicSportTheme {
                PredicSportApp()
            }
        }
    }
}

@Composable
fun PredicSportApp(
    viewModel: PredicSportViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showBottomBar = currentRoute in BottomNavDestination.entries.map { it.route }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgMain),
        containerColor = BgMain,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = BgCardDark,
                    contentColor = TextSecondary
                ) {
                    BottomNavDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        val icon = when (dest) {
                            BottomNavDestination.PREDICTIONS ->
                                if (selected) Icons.Rounded.SportsSoccer else Icons.Outlined.SportsSoccer
                            BottomNavDestination.ANALYSIS ->
                                if (selected) Icons.Rounded.AutoGraph else Icons.Outlined.AutoGraph
                            BottomNavDestination.FAVORITES ->
                                if (selected) Icons.Rounded.Star else Icons.Outlined.StarOutline
                            BottomNavDestination.RESULTS ->
                                if (selected) Icons.Rounded.EmojiEvents else Icons.Outlined.EmojiEvents
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = dest.label) },
                            label = {
                                Text(
                                    text = dest.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentCyan,
                                selectedTextColor = AccentCyan,
                                indicatorColor = AccentCyan.copy(alpha = 0.16f),
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("bottom_nav_${dest.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = BottomNavDestination.PREDICTIONS.route
            ) {
                composable(BottomNavDestination.PREDICTIONS.route) {
                    HomeScreen(
                        uiState = uiState,
                        onSelectLeague = viewModel::selectLeagueFilter,
                        onSelectMarket = viewModel::selectMarketFilter,
                        onToggleFavoriteLeague = viewModel::toggleFavoriteLeague,
                        onToggleFavoriteFixture = viewModel::toggleFavoriteFixture,
                        onOpenDetail = { fixture ->
                            viewModel.openMatchDetail(fixture)
                            navController.navigate("detail/${fixture.id}")
                        },
                        onRefresh = { viewModel.refreshAllData(forceRefresh = true) },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        onOpenSources = { navController.navigate(ROUTE_SOURCES) }
                    )
                }

                composable(BottomNavDestination.ANALYSIS.route) {
                    AnalysisSummaryScreen(
                        uiState = uiState,
                        onOpenDetail = { fixture ->
                            viewModel.openMatchDetail(fixture)
                            navController.navigate("detail/${fixture.id}")
                        },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(BottomNavDestination.FAVORITES.route) {
                    FavoritesScreen(
                        uiState = uiState,
                        onToggleFavoriteFixture = viewModel::toggleFavoriteFixture,
                        onOpenDetail = { fixture ->
                            viewModel.openMatchDetail(fixture)
                            navController.navigate("detail/${fixture.id}")
                        },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(BottomNavDestination.RESULTS.route) {
                    ResultsScreen(
                        uiState = uiState,
                        onRefreshResults = { viewModel.refreshAllData(forceRefresh = true) },
                        onOpenDetail = { fixture ->
                            viewModel.openMatchDetail(fixture)
                            navController.navigate("detail/${fixture.id}")
                        },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(
                    route = ROUTE_DETAIL,
                    arguments = listOf(navArgument("fixtureId") { type = NavType.IntType })
                ) { backStack ->
                    val fixtureId = backStack.arguments?.getInt("fixtureId") ?: -1
                    LaunchedEffect(fixtureId) {
                        if (uiState.selectedDetail?.fixture?.id != fixtureId) {
                            viewModel.getFixtureById(fixtureId)?.let { viewModel.openMatchDetail(it) }
                        }
                    }
                    MatchDetailScreen(
                        bundle = uiState.selectedDetail,
                        onBack = { navController.popBackStack() },
                        onRefresh = {
                            uiState.selectedDetail?.fixture?.let {
                                viewModel.openMatchDetail(it, forceRefresh = true)
                            }
                        },
                        onConsultCorners = viewModel::consultRealCornersForSelected,
                        onGenerateAi = viewModel::generateAiAnalysisForSelected
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        currentSettings = uiState.settings,
                        feedbackBanner = uiState.feedbackBanner,
                        onBack = {
                            viewModel.consumeFeedbackBanner()
                            navController.popBackStack()
                        },
                        onSave = viewModel::saveSettings,
                        onClearCache = viewModel::clearCache,
                        onRetry = {
                            viewModel.consumeFeedbackBanner()
                            viewModel.refreshAllData(forceRefresh = true)
                            navController.popBackStack()
                        },
                        onOpenSources = { navController.navigate(ROUTE_SOURCES) },
                        isTestingAi = uiState.isTestingAi,
                        aiTestStatus = uiState.aiTestStatus,
                        aiTestSuccess = uiState.aiTestSuccess,
                        onTestAiConnection = viewModel::testAiConnection
                    )
                }

                composable(ROUTE_SOURCES) {
                    SourcesScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onRefresh = { viewModel.refreshAllData(forceRefresh = true) },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        onImportOpenPlay = viewModel::importOpenPlayLocalFile
                    )
                }
            }
        }
    }
}
