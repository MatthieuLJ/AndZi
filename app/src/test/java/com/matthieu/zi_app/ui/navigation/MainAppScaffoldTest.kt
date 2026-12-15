package com.matthieu.zi_app.ui.navigation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.matthieu.zi_app.ComposeTestActivity
import com.matthieu.zi_app.ui.theme.AndZiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainAppScaffoldTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComposeTestActivity>()

    @Test
    fun testMainAppScaffold_startTestFalse_showsHomeAndBottomNav() {
        composeTestRule.setContent {
            AndZiTheme {
                MainAppScaffold(
                    startTest = false
                )
            }
        }

        // Top bar title on Home screen
        composeTestRule.onNodeWithText("Daily Practice & SRS Review").assertExists()

        // Bottom navigation items are visible
        composeTestRule.onNodeWithText("Study").assertExists()
        composeTestRule.onNodeWithText("Dictionary").assertExists()
        composeTestRule.onNodeWithText("Settings").assertExists()
        composeTestRule.onNodeWithText("Settings").assertExists()
    }

    @Test
    fun testMainAppScaffold_startTestTrue_opensStudyAndClosingReturnsHomeWithBottomNav() {
        var startTest = true
        composeTestRule.setContent {
            AndZiTheme {
                MainAppScaffold(
                    startTest = startTest,
                    onTestStarted = { startTest = false }
                )
            }
        }
        composeTestRule.waitForIdle()

        // The close practice button should exist in the TopAppBar of StudyScreen
        composeTestRule.onNodeWithContentDescription("Close Practice")
            .assertExists()
            .assertHasClickAction()
            .performClick()
        composeTestRule.waitForIdle()

        // After closing practice, we should be on HomeScreen with the bottom nav visible
        composeTestRule.onNodeWithText("Daily Practice & SRS Review").assertExists()
        composeTestRule.onNodeWithText("Study").assertExists()
        composeTestRule.onNodeWithText("Dictionary").assertExists()
        composeTestRule.onNodeWithText("Settings").assertExists()

        // Tapping another bottom nav item (e.g. Dictionary) works
        composeTestRule.onNodeWithText("Dictionary").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun testWordDetailComponentClickNavigates() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.matthieu.zi_app.data.local.AndZiDatabase.ensureDictionaryExtracted(context)

        var navController: androidx.navigation.NavHostController? = null
        composeTestRule.setContent {
            AndZiTheme {
                val nc = androidx.navigation.compose.rememberNavController()
                navController = nc
                MainAppScaffold(
                    navController = nc,
                    startTest = false
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. Navigate to WordDetail for 可
        val route = Screen.WordDetail.createRoute("可", "ke3")
        composeTestRule.runOnUiThread {
            navController?.navigate(route)
        }
        composeTestRule.waitForIdle()

        // Wait until Character Decomposition loads and "口" appears
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("口").fetchSemanticsNodes().isNotEmpty()
        }

        // 2. Click on component 口
        val allNodes = composeTestRule.onAllNodesWithText("口")
        allNodes[0].performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Verify navigation to 口 occurred
        val currentEntry = navController?.currentBackStackEntry
        val currentHanzi = currentEntry?.arguments?.getString("hanzi")
        val decodedHanzi = java.net.URLDecoder.decode(currentHanzi ?: "", "UTF-8")
        org.junit.Assert.assertEquals("口", decodedHanzi)
    }
}
