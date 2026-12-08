package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.celestiallemon.lagrange.ui.components.DrillIn
import com.celestiallemon.lagrange.ui.day.DayScreen
import java.time.LocalDate

/**
 * Where the Trends tab is: the overview, one [day] of history, or one [app]'s deep dive. An app opened from a day
 * sits on top of it, so back returns to the day.
 */
class TrendsNav(
    val day: LocalDate? = null,
    val app: Long? = null,
    val onDay: (LocalDate?) -> Unit = {},
    val onApp: (Long?) -> Unit = {},
)

/**
 * The Trends tab: the overview, a day drilled into from it, or one app's deep dive (from the overview or a day).
 * Each layer keeps its scroll position while one above it is open, and the back gesture previews the way out
 * (see [DrillIn]).
 */
@Composable
fun TrendsTab(
    padding: PaddingValues,
    nav: TrendsNav,
    saveable: SaveableStateHolder = rememberSaveableStateHolder(),
) {
    val trends: TrendsViewModel = viewModel()
    val window by trends.window.collectAsStateWithLifecycle()
    val day = nav.day
    val app = nav.app
    // While a layer animates out its route is already cleared; keep drawing what it showed.
    val lastDay = remember { mutableStateOf(day) }
    if (day != null) lastDay.value = day
    // The day layer is keyed by "day" alone, so stepping between days inside it doesn't replay the drill-in.
    val top: String? = when {
        day != null -> "day"
        app != null -> "app:$app"
        else -> null
    }
    @Composable
    fun AppLayer(pkgId: Long) {
        saveable.SaveableStateProvider("app-$pkgId") { AppDeepDiveScreen(pkgId, window, padding, onBack = { nav.onApp(null) }) }
    }
    DrillIn(
        top = top,
        onBack = { if (day != null) nav.onDay(null) else nav.onApp(null) },
        base = {
            saveable.SaveableStateProvider("overview") {
                TrendsScreen(padding, onOpenApp = { nav.onApp(it) }, onOpenDay = { nav.onDay(it) }, vm = trends)
            }
        },
        detail = { key ->
            val shownDay = day ?: lastDay.value
            // An app layer's key carries its id, so it still draws while animating out.
            val shownApp = key.removePrefix("app:").toLongOrNull()
            if (key == "day") {
                DrillIn(
                    top = app,
                    onBack = { nav.onApp(null) },
                    base = { saveable.SaveableStateProvider("day") { if (shownDay != null) DayScreen(shownDay, onDate = { nav.onDay(it) }, padding = padding, onBack = { nav.onDay(null) }, onOpenApp = { nav.onApp(it) }) } },
                    detail = { AppLayer(it) },
                )
            } else if (shownApp != null) {
                AppLayer(shownApp)
            }
        },
    )
}
