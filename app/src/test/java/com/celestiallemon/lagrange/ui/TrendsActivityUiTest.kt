package com.celestiallemon.lagrange.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.work.testing.WorkManagerTestInitHelper
import com.celestiallemon.lagrange.LagrangeApplication
import com.celestiallemon.lagrange.MainActivity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplication

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = LagrangeApplication::class,
    qualifiers = "w360dp-h800dp-xhdpi",
    shadows = [TrendsActivityUiTest.ApplicationStartup::class],
)
class TrendsActivityUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Implements(LagrangeApplication::class)
    class ApplicationStartup : ShadowApplication() {
        @RealObject
        private lateinit var application: LagrangeApplication

        @Implementation
        fun onCreate() {
            WorkManagerTestInitHelper.initializeTestWorkManager(application)
            Shadow.directlyOn<Any?, LagrangeApplication>(application, LagrangeApplication::class.java, "onCreate")
        }
    }

    @Test
    fun `MainActivity Trends entry loads and switches views`() {
        val graph = (compose.activity.application as LagrangeApplication).graph
        runBlocking {
            withTimeout(15_000) {
                graph.awaitReady()
                graph.preferences.setOnboardingComplete(true)
            }
        }

        val trends = hasText("Trends") and isSelectable()
        compose.waitUntil(15_000) { compose.onAllNodes(trends).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(trends).performClick()
        compose.onNode(hasText("Weekdays") and isSelectable()).performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Weekdays and weekends")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Weekdays and weekends").assertIsDisplayed()

        compose.onNode(hasText("Apps") and isSelectable()).performClick()
        val empty = hasText("No app usage in this window yet.")
        compose.waitUntil(15_000) { compose.onAllNodes(empty).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(empty).assertIsDisplayed()
    }
}
