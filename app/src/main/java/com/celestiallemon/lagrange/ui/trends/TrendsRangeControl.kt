package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.ui.theme.Spacing

/** The request drives selection, and the loaded range describes the data currently on screen. */
@Composable
internal fun TrendsRangeControl(ui: TrendsUiState, onWindow: (TrendWindow) -> Unit) {
    val data = ui.overview?.data
    WindowChips(
        window = ui.requested,
        today = data?.today,
        earliest = data?.earliest,
        onWindow = onWindow,
        range = data?.range,
        modifier = Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
    )
}
