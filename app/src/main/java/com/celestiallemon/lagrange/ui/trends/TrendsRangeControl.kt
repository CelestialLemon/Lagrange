package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.ui.theme.Spacing

/** Places the shared picker above the app's bottom navigation. */
@Composable
internal fun TrendsRangeControl(ui: TrendsUiState, onWindow: (TrendWindow) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        TrendsPeriodPicker(
            state = ui,
            onWindowChange = onWindow,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Spacing.gutter, vertical = Spacing.s),
        )
    }
}
