package com.celestiallemon.lagrange.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.domain.WindowKind
import com.celestiallemon.lagrange.ui.theme.LagrangeTheme
import com.celestiallemon.lagrange.ui.trends.TrendsActions
import com.celestiallemon.lagrange.ui.trends.TrendsContent
import com.celestiallemon.lagrange.ui.trends.TrendsUiModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
class TrendsPeriodUiTest {
    @get:Rule val compose = createComposeRule()

    private fun periodButton() = compose.onNode(
        SemanticsMatcher("changes date range") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Change date range" },
    )

    @Test
    fun `Trends tab has one range picker and labels the old dates while a new period loads`() {
        val fixture = ScreenFixtures.trends()
        var ui by mutableStateOf(fixture.ui)
        val changes = mutableListOf<TrendWindow>()
        compose.setContent {
            LagrangeTheme {
                LagrangeShellContent(
                    attention = false,
                    todayContent = { _, _ -> Text("Today body") },
                    trendsContent = { padding, _, _ ->
                        TrendsContent(
                            TrendsUiModel(ui, fixture.report, fixture.apps, fixture.metric, fixture.query, fixture.category, fixture.sort),
                            padding,
                            TrendsActions(onWindow = {
                                changes += it
                                ui = ui.copy(requested = it, loading = true)
                            }),
                        )
                    },
                    settingsContent = { _, _, _, _ -> Text("Settings body") },
                )
            }
        }
        compose.onNode(hasText("Trends") and isSelectable()).performClick()
        periodButton().assertIsDisplayed().performClick()

        compose.onNode(hasText("Last 30 days") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Last 7 days") and isSelectable()).assertIsDisplayed()
        compose.onNode(hasText("Last 90 days") and isSelectable()).assertIsDisplayed()
        compose.onNode(hasText("Last 365 days") and isSelectable()).assertIsDisplayed()
        compose.onNode(hasText("All time") and isSelectable()).assertIsDisplayed()
        compose.onNode(hasText("Custom range") and isSelectable()).assertIsDisplayed().performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNode(hasText("Last 30 days") and isSelectable()).assertIsSelected()
        assertEquals(emptyList<TrendWindow>(), changes)

        compose.onNode(hasText("Last 7 days") and isSelectable()).performClick()
        periodButton().assert(hasText("Last 7 days") and hasText("Showing ", substring = true))
        val sevenDays = TrendWindow(WindowKind.D7)
        assertEquals(listOf(sevenDays), changes)

        compose.onNode(hasText("Weekdays") and isSelectable()).performClick()
        periodButton().assert(hasText("Last 7 days")).assertIsDisplayed()
        compose.onNode(hasText("Apps") and isSelectable()).performClick()
        periodButton().assert(hasText("Last 7 days")).assertIsDisplayed()
        periodButton().performClick()
        compose.onNode(hasText("Last 7 days") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Custom range") and isSelectable()).performClick()
        compose.onNodeWithText("Apply").performClick()
        val today = checkNotNull(fixture.ui.overview).data.today
        assertEquals(listOf(sevenDays, TrendWindow.custom(today.minusDays(6), today)), changes)
    }
}
