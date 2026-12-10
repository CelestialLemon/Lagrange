package com.celestiallemon.lagrange.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.ui.theme.ProvideScreenArrival
import com.celestiallemon.lagrange.ui.theme.Spacing

/**
 * Every screen in Lagrange: a serif title bar, then one scrolling column.
 *
 * Top-level tabs ([onBack] == null) use a single-row [TopAppBar] so no empty action row pushes content down;
 * drill-in screens ([onBack] != null) use a collapsing [LargeTopAppBar] with the back arrow above the title.
 *
 * The title is a plain noun ("Today", "Trends"). What the screen *says* belongs in its hero, not its header.
 * [contentPadding] is the padding the shell reserves (the navigation bar); system bar insets are handled here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LagrangeScreen(
    title: String,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    /** When this changes the content counts as newly arrived, so staggered entrances play again (e.g. a new tab). */
    arrivalKey: Any? = Unit,
    /** Gap between items. Dense tools (the inspector) use less. */
    itemSpacing: androidx.compose.ui.unit.Dp = Spacing.s,
    /** Top bar icons: a screen's one or two global actions. */
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    /** Compact tab screens can use the app navigation label and leave more space for content. */
    showTitle: Boolean = true,
    /** Screen-specific controls that stay below the title while the list scrolls. */
    header: (@Composable () -> Unit)? = null,
    /** Screen-specific controls above the app's bottom navigation. */
    footer: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val barState = rememberTopAppBarState()
    val behavior = if (onBack != null) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior(barState)
    } else {
        TopAppBarDefaults.pinnedScrollBehavior(barState)
    }
    val barColors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
    LaunchedEffect(listState.canScrollBackward) {
        if (!listState.canScrollBackward) barState.contentOffset = 0f
    }
    ProvideScreenArrival(arrivalKey) {
        Scaffold(
            modifier = modifier
                .fillMaxSize()
                .nestedScroll(behavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0.dp),
            bottomBar = {
                if (footer != null) {
                    Column(Modifier.padding(bottom = contentPadding.calculateBottomPadding())) { footer() }
                }
            },
            topBar = {
                val showAppBar = onBack != null || showTitle
                val insets = if (showAppBar) Modifier else Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets)
                Column(Modifier.background(MaterialTheme.colorScheme.surface).then(insets)) {
                    if (onBack != null) {
                        LargeTopAppBar(
                            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            navigationIcon = {
                                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                            },
                            actions = actions,
                            scrollBehavior = behavior,
                            colors = barColors,
                        )
                    } else if (showTitle) {
                        TopAppBar(
                            title = { Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            actions = actions,
                            scrollBehavior = behavior,
                            colors = barColors,
                        )
                    }
                    header?.invoke()
                }
            },
        ) { inner ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = Spacing.gutter,
                    end = Spacing.gutter,
                    top = inner.calculateTopPadding() + Spacing.xs,
                    bottom = (if (footer == null) contentPadding else inner).calculateBottomPadding() + Spacing.xxxl,
                ),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
            ) {
                content()
            }
        }
    }
}
