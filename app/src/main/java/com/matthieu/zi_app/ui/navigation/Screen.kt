package com.matthieu.zi_app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen(
        route = "home",
        title = "Study",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School
    )

    data object Dictionary : Screen(
        route = "dictionary?level={level}",
        title = "Dictionary",
        selectedIcon = Icons.Filled.Book,
        unselectedIcon = Icons.Outlined.Book
    ) {
        fun createRoute(level: Int? = null) = if (level != null) "dictionary?level=$level" else "dictionary?level=-1"
    }

    data object Analytics : Screen(
        route = "analytics",
        title = "Analytics",
        selectedIcon = Icons.Filled.AutoGraph,
        unselectedIcon = Icons.Outlined.AutoGraph
    )

    data object Badges : Screen(
        route = "badges",
        title = "Streaks & Badges",
        selectedIcon = Icons.Filled.Whatshot,
        unselectedIcon = Icons.Outlined.Whatshot
    )

    data object Study : Screen(
        route = "study",
        title = "Study Session",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School
    )

    data object Settings : Screen(
        route = "settings",
        title = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )

    data object Vocabulary : Screen(
        route = "vocabulary?tab={tab}",
        title = "Active Cards",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School
    ) {
        fun createRoute(tab: String = "words") = "vocabulary?tab=$tab"
    }

    data object HskBrowser : Screen(
        route = "hsk_browser?level={level}",
        title = "HSK Vocabulary",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School
    ) {
        fun createRoute(level: Int = 1) = "dictionary?level=$level"
    }

    data object WordDetail : Screen(
        route = "word_detail/{hanzi}?pinyin={pinyin}",
        title = "Word Detail",
        selectedIcon = Icons.Filled.Book,
        unselectedIcon = Icons.Outlined.Book
    ) {
        fun createRoute(hanzi: String, pinyin: String = ""): String {
            val encodedHanzi = java.net.URLEncoder.encode(hanzi, "UTF-8")
            val encodedPinyin = java.net.URLEncoder.encode(pinyin, "UTF-8")
            return if (pinyin.isNotEmpty()) "word_detail/$encodedHanzi?pinyin=$encodedPinyin" else "word_detail/$encodedHanzi"
        }
    }

    data object PodcastCatalog : Screen(
        route = "podcast_catalog",
        title = "Stories",
        selectedIcon = Icons.Filled.Headphones,
        unselectedIcon = Icons.Outlined.Headphones
    )

    data object PodcastPlayer : Screen(
        route = "podcast_player/{episodeId}",
        title = "Story Player",
        selectedIcon = Icons.Filled.Headphones,
        unselectedIcon = Icons.Outlined.Headphones
    ) {
        fun createRoute(episodeId: Int) = "podcast_player/$episodeId"
    }

    companion object {
        val bottomNavItems: List<Screen>
            get() = listOf(Home, Dictionary)
    }
}
