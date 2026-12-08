package com.celestiallemon.lagrange.ui

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.celestiallemon.lagrange.data.RecomputeProgress
import com.celestiallemon.lagrange.domain.TrendMetric
import com.celestiallemon.lagrange.ui.theme.LagrangeTheme
import com.celestiallemon.lagrange.ui.today.TodayActions
import com.celestiallemon.lagrange.ui.today.TodayContent
import com.celestiallemon.lagrange.ui.trends.TrendsActions
import com.celestiallemon.lagrange.ui.trends.TrendsContent
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w411dp-h2400dp-xxhdpi")
class DayHistoryUiTest {
    @get:Rule val compose = createComposeRule()

    private val f = ScreenFixtures

    private fun scrollTo(text: String) = compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))

    @Test
    fun `Today lists every counted app, folds sessions away, and links to apps and earlier days`() {
        var openedApp: Long? = null
        var openedDay: LocalDate? = null
        compose.setContent {
            LagrangeTheme {
                TodayContent(
                    f.today(), f.stats, f.health, RecomputeProgress(), f.now, PaddingValues(),
                    TodayActions(onOpenApp = { openedApp = it }, onOpenDay = { openedDay = it }),
                )
            }
        }
        compose.onNodeWithContentDescription("Earlier days").performClick()
        assertEquals(f.date.minusDays(1), openedDay)

        scrollTo("Apps")
        // Every app that counts toward screen time, but not excluded ones.
        for (name in listOf("Instagram", "YouTube", "Reddit", "WhatsApp", "Chrome", "Maps", "Gmail")) {
            scrollTo(name)
            compose.onNodeWithText(name).assertExists()
        }
        compose.onNodeWithText("Spotify").assertDoesNotExist()
        scrollTo("Instagram")
        compose.onNodeWithText("Instagram").performClick()
        assertEquals(1L, openedApp)

        // The timeline stays folded until asked for.
        scrollTo("Sessions")
        compose.onNodeWithText("From notifications").assertDoesNotExist()
        compose.onNodeWithText("Sessions").performClick()
        scrollTo("From notifications")
        compose.onNodeWithText("From notifications").assertExists()
    }

    @Test
    fun `Trends lists days newest first and opens one`() {
        var opened: LocalDate? = null
        compose.setContent {
            LagrangeTheme {
                TrendsContent(f.trends(TrendMetric.ACTIVE_USAGE), PaddingValues(), TrendsActions(onOpenDay = { opened = it }))
            }
        }
        scrollTo("Day by day")
        scrollTo("Yesterday")
        compose.onNodeWithText("Yesterday").performClick()
        assertEquals(f.date.minusDays(1), opened)
        compose.onNodeWithText("Screen time by category").assertExists()
    }

    @Test
    fun `Today's history and app links switch to Trends at that day or app, and reselecting Trends returns to the overview`() {
        compose.setContent {
            LagrangeTheme {
                LagrangeShellContent(
                    attention = false,
                    todayContent = { _, nav ->
                        androidx.compose.foundation.layout.Column {
                            Button(onClick = { nav.onOpenDay(LocalDate.of(2026, 12, 4)) }) { Text("open day") }
                            Button(onClick = { nav.onOpenApp(7) }) { Text("open app") }
                        }
                    },
                    trendsContent = { _, nav, _ -> Text("route day=${nav.day} app=${nav.app}") },
                    settingsContent = { _, _, _, _ -> Text("Settings body") },
                )
            }
        }
        compose.onNodeWithText("open day").performClick()
        compose.onNodeWithText("route day=2026-12-04 app=null").assertExists()
        compose.onNode(hasText("Trends") and isSelectable()).assertIsSelected()

        compose.onNode(hasText("Trends") and isSelectable()).performClick()
        compose.onNodeWithText("route day=null app=null").assertExists()

        compose.onNode(hasText("Today") and isSelectable()).performClick()
        compose.onNodeWithText("open app").performClick()
        compose.onNodeWithText("route day=null app=7").assertExists()
    }
}
