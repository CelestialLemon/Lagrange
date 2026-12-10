package com.celestiallemon.lagrange.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.celestiallemon.lagrange.ui.components.DrillIn
import com.celestiallemon.lagrange.ui.theme.LagrangeTheme
import com.celestiallemon.lagrange.ui.trends.TrendsActions
import com.celestiallemon.lagrange.ui.trends.TrendsContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h720dp-xhdpi")
class TrendsOverviewUiTest {
    @get:Rule val compose = createComposeRule()

    private fun tab(text: String) = compose.onNode(hasText(text) and isSelectable())

    @Test
    fun `Trends bottom navigation opens three direct views and retains origin state`() {
        val fixture = ScreenFixtures.trends()
        compose.setContent {
            LagrangeTheme {
                LagrangeShellContent(
                    attention = false,
                    todayContent = { _, _ -> Text("Today body") },
                    trendsContent = { padding, nav, saveable ->
                        DrillIn(
                            top = nav.app,
                            onBack = { nav.onApp(null) },
                            base = {
                                saveable.SaveableStateProvider("overview") {
                                    TrendsContent(fixture, padding, TrendsActions(onOpenApp = nav.onApp))
                                }
                            },
                            detail = { Text("App detail $it") },
                        )
                    },
                    settingsContent = { _, _, _, _ -> Text("Settings body") },
                )
            }
        }

        tab("Trends").performClick()
        tab("Daily").assertIsSelected().assertIsDisplayed()
        tab("Weekdays").assertIsDisplayed()
        tab("Apps").assertIsDisplayed()
        compose.captureScreenshot("trends-after-daily")

        tab("Weekdays").assertIsDisplayed().performClick()
        compose.onNodeWithText("Weekdays and weekends").assertIsDisplayed()
        compose.captureScreenshot("trends-after-weekdays")

        tab("Apps").performClick()
        tab("Apps").assertIsSelected()
        compose.onNodeWithText("App usage").assertIsDisplayed()
        compose.onNodeWithText("Distracting time").assertDoesNotExist()
        compose.captureScreenshot("trends-after-apps")

        compose.onNodeWithText("Instagram").performClick()
        compose.onNodeWithText("App detail 1").assertIsDisplayed()
        tab("Trends").performClick()
        tab("Apps").assertIsSelected()

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Maps"))
        compose.onNodeWithText("Maps").assertIsDisplayed()
        tab("Daily").assertIsDisplayed().performClick()
        tab("Daily").assertIsSelected()
        tab("Apps").performClick()
        compose.onNodeWithText("Maps").assertIsDisplayed()

        tab("Today").performClick()
        tab("Trends").performClick()
        tab("Apps").assertIsSelected()
        compose.onNodeWithText("Maps").assertIsDisplayed()
    }
}
