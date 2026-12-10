package com.celestiallemon.lagrange.ui

import android.app.Application
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.ui.theme.LagrangeTheme
import com.celestiallemon.lagrange.ui.trends.TrendsActions
import com.celestiallemon.lagrange.ui.trends.TrendsContent
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "en-rUS-w320dp-h400dp-xhdpi")
class TrendsCompactUiTest {
    @get:Rule val compose = createComposeRule()

    private fun openTrends(onOpenDay: (LocalDate) -> Unit = {}) {
        val fixture = ScreenFixtures.trends()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                LagrangeTheme {
                    LagrangeShellContent(
                        attention = false,
                        todayContent = { _, _ -> Text("Today") },
                        trendsContent = { padding, _, _ -> TrendsContent(fixture, padding, TrendsActions(onOpenDay = onOpenDay)) },
                        settingsContent = { _, _, _, _ -> Text("Settings") },
                    )
                }
            }
        }
        compose.onNode(hasText("Trends") and isSelectable()).performClick()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun recordedDayCalendarStaysReachable() {
        var opened: LocalDate? = null
        openTrends(onOpenDay = { opened = it })
        val target = ScreenFixtures.date.minusDays(1)
        touchInContent("Choose day")
        val label = requireNotNull(DatePickerDefaults.dateFormatter().formatDate(
            target.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            Locale.US,
            forContentDescription = true,
        ))
        compose.onNode(isDialog(), useUnmergedTree = true).performTouchInput { swipeUp(startY = height * 0.68f, endY = height * 0.22f) }
        compose.onNodeWithText(label, substring = true).assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText("Show day").assertIsDisplayed().performClick()
        touchInContent("See this day")
        compose.runOnIdle { assertEquals(target, opened) }
    }

    private fun periodButton() = compose.onNode(SemanticsMatcher("changes date range") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == "Change date range"
    })

    private fun touchInContent(label: String) {
        val list = compose.onNode(hasScrollToIndexAction())
        val item = compose.onNodeWithText(label)
        list.performScrollToNode(hasText(label))
        val tabsBottom = compose.onNode(hasText("Daily") and isSelectable()).fetchSemanticsNode().boundsInRoot.bottom
        val periodTop = periodButton().fetchSemanticsNode().boundsInRoot.top
        assertTrue(periodTop - tabsBottom >= with(compose.density) { 48.dp.toPx() })
        val targetY = (tabsBottom + periodTop) / 2
        val initialY = item.fetchSemanticsNode().boundsInRoot.center.y
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, initialY - targetY) }
        val touchY = item.fetchSemanticsNode().boundsInRoot.center.y
        assertTrue("$label is between the pinned tabs and range control", touchY in tabsBottom..periodTop)
        item.assertIsDisplayed().performTouchInput { click() }
    }

    @Test fun customCalendarStaysReachable() {
        openTrends()
        periodButton().assertIsDisplayed().performClick()
        val custom = hasText("Custom range") and isSelectable()
        compose.onNodeWithText("Custom range").performScrollTo().assertIsDisplayed()
        compose.onNode(custom).performClick()
        compose.onNodeWithText("Apply").assertIsDisplayed()
        compose.onNodeWithText("October 2026").assertIsDisplayed()
    }
}
