package com.matrix.netmeter.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.matrix.netmeter.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.shadows.ShadowLog
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Runs the real app (repository, dataset builder, resolver, screens) on Robolectric with a fake
 * history source, and saves screenshots to app/build/ui-screenshots for visual review.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = UiTestApp::class, qualifiers = "w400dp-h860dp-xhdpi")
class AppScreensTest {

    @get:Rule(order = 0)
    val access = object : ExternalResource() {
        override fun before() { FakeHistoryGateway.accessRevoked = false }
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun logToStdout() {
        ShadowLog.stream = System.out
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(timeoutMillis = 20_000) {
                rule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            println("Timed out waiting for '$text'. Screen:\n" + rule.onRoot(useUnmergedTree = true).printToString(maxDepth = 30))
            runCatching { shot("failure_" + text.take(20).replace(Regex("[^A-Za-z0-9]"), "_")) }.onFailure { it.printStackTrace() }
            throw e
        }
    }

    /** The vertical list of pager page [page] (pages next to the current one stay composed). */
    private fun list(page: Int = 0) = rule.onAllNodes(
        hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
    )[page]

    private fun shot(name: String) = saveScreenshot(rule, name)

    /** Opens an app row by its label; rows can sit under the sticky search bar after scrolling. */
    private fun openRow(label: String) {
        rule.onAllNodesWithText(label)[0].performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun awaitDashboard() {
        waitForText("Historical data available from", substring = true)
        waitForText("Total used")
    }

    @Test
    fun dashboardShowsHistoryAppsAndSections() {
        awaitDashboard()
        // Regression: initial focus must not pull the pager to a neighbouring tab.
        rule.onNodeWithText("ALL").assertIsSelected()
        shot("01_dashboard_all_light")
        list().performScrollToNode(hasText("Streamly"))
        rule.onNodeWithText("Chatter", useUnmergedTree = true).assertExists()
        shot("01b_dashboard_rows_light")
        list().performScrollToNode(hasText("Unidentified", substring = true))
        shot("02_dashboard_sections_light")
        rule.onAllNodesWithText("Removed apps", useUnmergedTree = true).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        rule.onAllNodesWithText("Hotspot & tethering", useUnmergedTree = true).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
    }

    @Test
    fun searchFiltersAndShowsEmptyMessage() {
        awaitDashboard()
        val field = rule.onAllNodes(hasSetTextAction()).onFirst()
        list().performScrollToNode(hasSetTextAction())
        field.performTextInput("CHAT")
        rule.waitForIdle()
        rule.onNodeWithText("Chatter", useUnmergedTree = true).assertExists()
        assertEquals(0, rule.onAllNodesWithText("Streamly", useUnmergedTree = true).fetchSemanticsNodes().size)
        shot("03_search_match")
        field.performTextClearance()
        field.performTextInput("zzzz")
        waitForText("No apps match", substring = true)
        shot("04_search_empty")
    }

    @Test
    fun mobileTabShowsOnlyMobileUsers() {
        awaitDashboard()
        rule.onNodeWithText("MOBILE DATA", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        shot("05_dashboard_mobile")
    }

    @Test
    fun appDetailsScreen() {
        awaitDashboard()
        list().performScrollToNode(hasText("Streamly"))
        openRow("Streamly")
        waitForText("Total in period")
        rule.mainClock.advanceTimeBy(1_000)
        shot("06_details_top")
        list().performScrollToNode(hasText("All available history"))
        shot("07_details_bottom")
    }

    @Test
    fun analyticsScreen() {
        awaitDashboard()
        rule.onNode(hasContentDescription("Analytics")).performClick()
        waitForText("Overall internet consumption")
        rule.mainClock.advanceTimeBy(1_000)
        shot("08_analytics_top")
        list().performScrollToNode(hasText("Mobile data consumption"))
        shot("09a_analytics_networks")
        list().performScrollToNode(hasText("Foreground vs background"))
        shot("09_analytics_middle")
        list().performScrollToNode(hasText("Highest-consuming apps"))
        list().performTouchInput { swipeUp() }
        shot("10_analytics_bottom")
    }

    @Test
    fun settingsScreen() {
        awaitDashboard()
        rule.onNode(hasContentDescription("Settings and data sources")).performClick()
        waitForText("Data & privacy")
        rule.mainClock.advanceTimeBy(1_000)
        shot("11_settings")
    }

    @Test
    @Config(qualifiers = "+night")
    fun darkTheme() {
        awaitDashboard()
        shot("12_dashboard_dark")
        list().performScrollToNode(hasText("Streamly"))
        shot("12b_dashboard_rows_dark")
        openRow("Streamly")
        waitForText("Total in period")
        rule.mainClock.advanceTimeBy(1_000)
        shot("13_details_dark")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = UiTestApp::class, qualifiers = "w400dp-h860dp-xhdpi")
class AccessRevokedTest {

    /** Runs before the activity starts, so the very first read is refused. */
    @get:Rule(order = 0)
    val revoke = object : ExternalResource() {
        override fun before() { FakeHistoryGateway.accessRevoked = true }
        override fun after() { FakeHistoryGateway.accessRevoked = false }
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun securityExceptionShowsOnboarding() {
        rule.waitUntil(timeoutMillis = 20_000) {
            rule.onAllNodesWithText("Open Usage access settings", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        saveScreenshot(rule, "00_onboarding")
    }
}

/** Draws the activity window into a PNG under app/build/ui-screenshots (for review, not asserted). */
internal fun saveScreenshot(rule: AndroidComposeTestRule<*, MainActivity>, name: String) {
    rule.waitForIdle()
    var bitmap: Bitmap? = null
    rule.runOnUiThread {
        val view = rule.activity.window.decorView
        bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }
    val dir = File("build/ui-screenshots").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
