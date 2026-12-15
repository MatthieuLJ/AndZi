package com.matthieu.zi_app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.matthieu.zi_app.AndZiApplication
import com.matthieu.zi_app.ui.analytics.AnalyticsScreen
import com.matthieu.zi_app.ui.analytics.AnalyticsViewModel
import com.matthieu.zi_app.ui.badges.BadgesScreen
import com.matthieu.zi_app.ui.badges.BadgesViewModel
import com.matthieu.zi_app.ui.dictionary.DictionaryScreen
import com.matthieu.zi_app.ui.home.HomeScreen
import com.matthieu.zi_app.ui.home.HomeViewModel
import com.matthieu.zi_app.ui.podcast.catalog.PodcastCatalogScreen
import com.matthieu.zi_app.ui.podcast.catalog.PodcastCatalogViewModel
import com.matthieu.zi_app.ui.podcast.components.PodcastMiniPlayer
import com.matthieu.zi_app.ui.podcast.player.PodcastAudioPlayer
import com.matthieu.zi_app.ui.podcast.player.PodcastPlayerScreen
import com.matthieu.zi_app.ui.podcast.player.PodcastPlayerViewModel
import com.matthieu.zi_app.ui.settings.SettingsScreen
import com.matthieu.zi_app.ui.study.StudyScreen
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

@Composable
fun MainAppScaffold(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.Home.route,
    startTest: Boolean = false,
    onTestStarted: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(startTest) {
        if (startTest) {
            navController.currentBackStackEntryFlow.filterNotNull().first()
            if (navController.currentDestination?.route != Screen.Study.route) {
                navController.navigate(Screen.Study.route) {
                    launchSingleTop = true
                }
            }
            onTestStarted()
        }
    }

    val context = LocalContext.current
    val app = context.applicationContext as AndZiApplication
    val appContainer = app.appContainer

    val audioStoriesEnabled by appContainer.userPreferences.audioStoriesEnabled.collectAsStateWithLifecycle()
    val bottomNavItems = remember(audioStoriesEnabled) {
        if (audioStoriesEnabled) {
            listOf(Screen.Home, Screen.Dictionary, Screen.PodcastCatalog, Screen.Settings)
        } else {
            listOf(Screen.Home, Screen.Dictionary, Screen.Settings)
        }
    }

    val isBottomBarVisible = currentRoute?.let { route ->
        bottomNavItems.any { route.startsWith(it.route.substringBefore("?")) }
    } ?: false

    Scaffold(
        bottomBar = {
            Column {
                if (audioStoriesEnabled && currentRoute != Screen.PodcastPlayer.route) {
                    val playerState by appContainer.podcastAudioPlayer.playerState.collectAsStateWithLifecycle()
                    PodcastMiniPlayer(
                        playerState = playerState,
                        onTogglePlay = { appContainer.podcastAudioPlayer.togglePlayPause() },
                        onRewind = { appContainer.podcastAudioPlayer.seekBy(-5000) },
                        onDismiss = { appContainer.podcastAudioPlayer.dismissMiniPlayer() },
                        onExpand = { epId ->
                            navController.navigate(Screen.PodcastPlayer.createRoute(epId)) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                AnimatedVisibility(
                    visible = isBottomBarVisible,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        bottomNavItems.forEach { screen ->
                            val isSelected = currentRoute?.startsWith(screen.route.substringBefore("?")) == true
                            val targetRoute = if (screen == Screen.Dictionary) "dictionary" else screen.route
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (!isSelected) {
                                        navController.navigate(targetRoute) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) screen.selectedIcon else screen.unselectedIcon,
                                        contentDescription = screen.title
                                    )
                                },
                                label = {
                                    Text(
                                        text = screen.title,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.provideFactory(
                        studyRepository = appContainer.studyRepository,
                        progressRepository = appContainer.progressRepository,
                        userPreferences = appContainer.userPreferences,
                        leitnerDao = appContainer.leitnerDao,
                        vocabularyRepository = appContainer.vocabularyRepository
                    )
                )
                HomeScreen(
                    viewModel = homeViewModel,
                    onStartStudy = {
                        navController.navigate(Screen.Study.route)
                    },
                    onOpenVocabulary = {
                        navController.navigate(Screen.Vocabulary.createRoute("words"))
                    },
                    onOpenWords = {
                        navController.navigate(Screen.Vocabulary.createRoute("words"))
                    },
                    onOpenCharacters = {
                        navController.navigate(Screen.Vocabulary.createRoute("characters"))
                    },
                    onOpenAnalytics = {
                        navController.navigate(Screen.Analytics.route)
                    },
                    onOpenBadges = {
                        navController.navigate(Screen.Badges.route)
                    }
                )
            }

            composable(Screen.Badges.route) {
                val badgesViewModel: BadgesViewModel = viewModel(
                    factory = BadgesViewModel.provideFactory(
                        userPreferences = appContainer.userPreferences,
                        studyRepository = appContainer.studyRepository,
                        dictionaryRepository = appContainer.dictionaryRepository
                    )
                )
                BadgesScreen(
                    viewModel = badgesViewModel,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }

            composable(Screen.Analytics.route) {
                val analyticsViewModel: AnalyticsViewModel = viewModel(
                    factory = AnalyticsViewModel.provideFactory(
                        studyRepository = appContainer.studyRepository,
                        progressRepository = appContainer.progressRepository,
                        leitnerDao = appContainer.leitnerDao
                    )
                )
                AnalyticsScreen(
                    viewModel = analyticsViewModel,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }

            composable(
                route = Screen.Vocabulary.route,
                arguments = listOf(
                    navArgument("tab") {
                        type = NavType.StringType
                        defaultValue = "words"
                    }
                )
            ) { backStackEntry ->
                val tabArg = backStackEntry.arguments?.getString("tab")
                val vocabViewModel: com.matthieu.zi_app.ui.vocabulary.VocabularyListViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.vocabulary.VocabularyListViewModel.provideFactory(
                        localVocabularyRepository = appContainer.vocabularyRepository,
                        dictionaryRepository = appContainer.dictionaryRepository,
                        studyRepository = appContainer.studyRepository
                    )
                )
                LaunchedEffect(tabArg) {
                    val targetTab = if (tabArg == "characters") {
                        com.matthieu.zi_app.ui.vocabulary.ActiveCardTab.CHARACTERS
                    } else {
                        com.matthieu.zi_app.ui.vocabulary.ActiveCardTab.WORDS
                    }
                    vocabViewModel.selectTab(targetTab)
                }
                com.matthieu.zi_app.ui.vocabulary.VocabularyListScreen(
                    viewModel = vocabViewModel,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }

            composable(
                route = Screen.Dictionary.route,
                arguments = listOf(
                    navArgument("level") {
                        type = NavType.IntType
                        defaultValue = -1
                    }
                )
            ) { backStackEntry ->
                val levelArg = backStackEntry.arguments?.getInt("level") ?: -1
                val initialLevel = if (levelArg in 1..7) levelArg else null
                val dictViewModel: com.matthieu.zi_app.ui.dictionary.DictionaryViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.dictionary.DictionaryViewModel.provideFactory(
                        dictionaryRepository = appContainer.dictionaryRepository,
                        localVocabularyRepository = appContainer.vocabularyRepository,
                        studyRepository = appContainer.studyRepository,
                        wordRecommendationEngine = appContainer.wordRecommendationEngine,
                        initialHskLevel = initialLevel
                    )
                )
                DictionaryScreen(
                    viewModel = dictViewModel,
                    onNavigateToWord = { hanzi, pinyin ->
                        navController.navigate(Screen.WordDetail.createRoute(hanzi, pinyin))
                    },
                    onOpenHskBrowser = { level ->
                        dictViewModel.selectHskLevel(level)
                    }
                )
            }

            composable(
                route = Screen.HskBrowser.route,
                arguments = listOf(
                    navArgument("level") {
                        type = NavType.IntType
                        defaultValue = 1
                    }
                )
            ) { backStackEntry ->
                val level = backStackEntry.arguments?.getInt("level") ?: 1
                val dictViewModel: com.matthieu.zi_app.ui.dictionary.DictionaryViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.dictionary.DictionaryViewModel.provideFactory(
                        dictionaryRepository = appContainer.dictionaryRepository,
                        localVocabularyRepository = appContainer.vocabularyRepository,
                        studyRepository = appContainer.studyRepository,
                        wordRecommendationEngine = appContainer.wordRecommendationEngine,
                        initialHskLevel = level
                    )
                )
                DictionaryScreen(
                    viewModel = dictViewModel,
                    onNavigateToWord = { hanzi, pinyin ->
                        navController.navigate(Screen.WordDetail.createRoute(hanzi, pinyin))
                    },
                    onOpenHskBrowser = { lvl ->
                        dictViewModel.selectHskLevel(lvl)
                    }
                )
            }

            composable(
                route = Screen.WordDetail.route,
                arguments = listOf(
                    navArgument("hanzi") { type = NavType.StringType },
                    navArgument("pinyin") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val rawHanzi = backStackEntry.arguments?.getString("hanzi") ?: ""
                val rawPinyin = backStackEntry.arguments?.getString("pinyin") ?: ""
                val hanzi = try {
                    java.net.URLDecoder.decode(rawHanzi, "UTF-8")
                } catch (e: Exception) {
                    rawHanzi
                }
                val pinyin = try {
                    java.net.URLDecoder.decode(rawPinyin, "UTF-8")
                } catch (e: Exception) {
                    rawPinyin
                }

                val detailViewModel: com.matthieu.zi_app.ui.detail.WordDetailViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.detail.WordDetailViewModel.provideFactory(
                        hanzi = hanzi,
                        pinyin = pinyin,
                        dictionaryRepository = appContainer.dictionaryRepository,
                        localVocabularyRepository = appContainer.vocabularyRepository,
                        studyRepository = appContainer.studyRepository
                    )
                )
                com.matthieu.zi_app.ui.detail.WordDetailScreen(
                    viewModel = detailViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToWord = { nextHanzi, nextPinyin ->
                        navController.navigate(Screen.WordDetail.createRoute(nextHanzi, nextPinyin))
                    }
                )
            }

            composable(Screen.Study.route) {
                val studyViewModel: com.matthieu.zi_app.ui.study.StudyViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.study.StudyViewModel.provideFactory(
                        studyRepository = appContainer.studyRepository,
                        vocabularyRepository = appContainer.vocabularyRepository,
                        dictionaryRepository = appContainer.dictionaryRepository,
                        userPreferences = appContainer.userPreferences
                    )
                )
                StudyScreen(
                    viewModel = studyViewModel,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onOpenBadges = {
                        navController.navigate(Screen.Badges.route)
                    },
                    onReturnHome = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = false
                            }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Settings.route) {
                val settingsViewModel: com.matthieu.zi_app.ui.settings.SettingsViewModel = viewModel(
                    factory = com.matthieu.zi_app.ui.settings.SettingsViewModel.provideFactory(
                        userPreferences = appContainer.userPreferences,
                        studyRepository = appContainer.studyRepository,
                        progressRepository = appContainer.progressRepository,
                        databaseBackupRepository = appContainer.databaseBackupRepository,
                        context = context,
                        podcastRepository = appContainer.podcastRepository
                    )
                )
                SettingsScreen(
                    viewModel = settingsViewModel
                )
            }

            composable(Screen.PodcastCatalog.route) {
                val catalogViewModel: PodcastCatalogViewModel = viewModel(
                    factory = PodcastCatalogViewModel.provideFactory(
                        podcastRepository = appContainer.podcastRepository,
                        studyRepository = appContainer.studyRepository
                    )
                )
                PodcastCatalogScreen(
                    viewModel = catalogViewModel,
                    onEpisodeClick = { episodeId ->
                        navController.navigate(Screen.PodcastPlayer.createRoute(episodeId))
                    }
                )
            }

            composable(
                route = Screen.PodcastPlayer.route,
                arguments = listOf(navArgument("episodeId") { type = NavType.IntType })
            ) { backStackEntry ->
                val epId = backStackEntry.arguments?.getInt("episodeId") ?: 1
                val audioPlayer = appContainer.podcastAudioPlayer
                val playerViewModel: PodcastPlayerViewModel = viewModel(
                    key = "podcast_player_$epId",
                    factory = PodcastPlayerViewModel.provideFactory(
                        episodeId = epId,
                        podcastRepository = appContainer.podcastRepository,
                        localVocabularyRepository = appContainer.vocabularyRepository,
                        dictionaryRepository = appContainer.dictionaryRepository,
                        studyRepository = appContainer.studyRepository,
                        audioPlayer = audioPlayer
                    )
                )
                PodcastPlayerScreen(
                    viewModel = playerViewModel,
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}
