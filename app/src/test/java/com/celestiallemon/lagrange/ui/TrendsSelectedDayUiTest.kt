package com.celestiallemon.lagrange.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.domain.DateRange
import com.celestiallemon.lagrange.domain.DayQuality
import com.celestiallemon.lagrange.domain.TrendMetric
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.theme.LagrangeTheme
import com.celestiallemon.lagrange.ui.theme.Spacing
import com.celestiallemon.lagrange.ui.trends.DailyTrendChart
import com.celestiallemon.lagrange.ui.trends.TrendsActions
import com.celestiallemon.lagrange.ui.trends.TrendsContent
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w411dp-h1250dp-xhdpi")
class TrendsSelectedDayUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectsBarsFromTrendsAndOpensTheExactDay() {
        val model = ScreenFixtures.trends(TrendMetric.ACTIVE_USAGE)
        val today = requireNotNull(model.report).range.end
        val yesterday = today.minusDays(1)
        compose.setContent {
            LagrangeTheme {
                LagrangeShellContent(
                    attention = false,
                    todayContent = { _, _ -> Text("Today fixture") },
                    trendsContent = { padding, nav, _ ->
                        val opened = nav.day
                        if (opened == null) {
                            TrendsContent(model, padding, TrendsActions(onOpenDay = { nav.onDay(it) }))
                        } else {
                            Text("Opened day $opened")
                        }
                    },
                    settingsContent = { _, _, _, _ -> Text("Settings fixture") },
                )
            }
        }
        compose.onNode(hasText("Trends") and isSelectable()).performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(chartDescription, substring = true))
        val chart = compose.onNodeWithContentDescription(chartDescription, substring = true)
        val previous = compose.onNodeWithContentDescription("Previous day")
        val next = compose.onNodeWithContentDescription("Next day")
        next.assertIsNotEnabled()
        previous.performClick()
        compose.onNodeWithText(formatted(yesterday), useUnmergedTree = true).assertExists()
        next.assertIsEnabled()

        chart.performTouchInput { click(Offset(width - 1f, center.y)) }
        compose.onNodeWithText(formatted(today), useUnmergedTree = true).assertExists()
        next.assertIsNotEnabled()

        previous.performClick()
        compose.onNodeWithText("See this day").performClick()
        compose.onNodeWithText("Opened day $yesterday").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h1250dp-xhdpi")
    fun keepsThePlotAndControlsInPlaceAtLargeFontScale() {
        val model = ScreenFixtures.trends(TrendMetric.PHYSICAL_PICKUPS)
        val report = requireNotNull(model.report)
        val points = report.points.takeLast(3).mapIndexed { index, point ->
            when (index) {
                0 -> point.copy(sample = point.sample.copy(value = 0.0, secondary = 0.0))
                1 -> point.copy(sample = point.sample.copy(quality = DayQuality.NO_DATA, value = null, secondary = null, trend = null))
                else -> point
            }
        }
        val shortReport = report.copy(points = points, range = DateRange(points.first().date, points.last().date))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                LagrangeTheme {
                    var selected by remember { mutableStateOf<LocalDate?>(null) }
                    Panel(Modifier.padding(horizontal = Spacing.gutter)) {
                        DailyTrendChart(
                            report = shortReport,
                            days = emptyMap(),
                            bar = categoryColor(AppCategory.NEUTRAL),
                            showMa7 = false,
                            showMa28 = false,
                            onToggleMa7 = {},
                            onToggleMa28 = {},
                            selected = selected,
                            onSelect = { selected = it },
                            onOpenDay = { error("A missing day has no day history") },
                        )
                    }
                }
            }
        }
        val chart = compose.onNodeWithContentDescription("Pickups over", substring = true)
        val previous = compose.onNodeWithContentDescription("Previous day")
        val next = compose.onNodeWithContentDescription("Next day")
        val chartBounds = chart.fetchSemanticsNode().boundsInRoot
        val controlsBounds = previous.fetchSemanticsNode().boundsInRoot
        next.assertIsNotEnabled()
        previous.performClick()
        compose.onNodeWithText("No data", useUnmergedTree = true).assertExists()
        assertEquals(chartBounds, chart.fetchSemanticsNode().boundsInRoot)
        assertEquals(controlsBounds, previous.fetchSemanticsNode().boundsInRoot)
        previous.performClick()
        compose.onNodeWithText("Pickups  0", useUnmergedTree = true).assertExists()
        previous.assertIsNotEnabled()
        next.performClick()
        compose.onNodeWithText("See this day").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Day details").performClick()
        compose.onNodeWithText("No activity data was recorded.", substring = true).assertExists()
    }

    @Test
    fun capturesSelectedBarInTrends() {
        val model = ScreenFixtures.trends(TrendMetric.ACTIVE_USAGE)
        compose.setContent {
            LagrangeTheme(darkTheme = false) { TrendsContent(model, PaddingValues(), TrendsActions()) }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(chartDescription, substring = true))
        compose.onNodeWithContentDescription(chartDescription, substring = true).performTouchInput {
            click(Offset(width * 0.84f, center.y))
        }
        compose.waitForIdle()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        File(dir, "trends-selected-day.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }

        compose.onNodeWithContentDescription("Day details").performClick()
        compose.onNodeWithText("Distracting  ", substring = true).assertExists()
        compose.onNodeWithText("7-day average", substring = true).assertExists()
    }

    private fun formatted(date: LocalDate) = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

    private companion object {
        const val chartDescription = "Screen time over"
    }
}
