package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.domain.DateRange
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.domain.WindowKind
import com.celestiallemon.lagrange.ui.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

private enum class PeriodPickerPage { CLOSED, OPTIONS, CUSTOM }

private val WindowKind.periodLabel: String
    get() = when (this) {
        WindowKind.D7 -> "Last 7 days"
        WindowKind.D30 -> "Last 30 days"
        WindowKind.D90 -> "Last 90 days"
        WindowKind.Y1 -> "Last 365 days"
        WindowKind.ALL -> "All time"
        WindowKind.CUSTOM -> "Custom range"
    }

/**
 * Place once in the common Trends chrome, above the app navigation and outside each analytical view.
 * The caller supplies the same [TrendsUiState] and window action that drive those views.
 * Only the chooser and its unconfirmed calendar selection belong to this component.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendsPeriodPicker(
    state: TrendsUiState,
    onWindowChange: (TrendWindow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = state.requested
    val data = state.overview?.data
    var page by rememberSaveable { mutableStateOf(PeriodPickerPage.CLOSED) }
    val triggerFocus = remember { FocusRequester() }
    var triggerFocused by remember { mutableStateOf(false) }
    var restoreTriggerFocus by remember { mutableStateOf(false) }
    LaunchedEffect(page) {
        if (page == PeriodPickerPage.CLOSED && restoreTriggerFocus) {
            triggerFocus.requestFocus()
            restoreTriggerFocus = false
        }
    }

    val dateText = data?.range?.let { range ->
        val dates = periodDates(range)
        if (state.stale) "Showing $dates" else dates
    }
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(modifier = modifier, shape = shape, color = scheme.surfaceContainerHigh) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .focusRequester(triggerFocus)
                .onFocusChanged { triggerFocused = it.isFocused }
                .clickable(role = Role.Button, onClickLabel = "Change date range") {
                    restoreTriggerFocus = triggerFocused
                    page = PeriodPickerPage.OPTIONS
                }
                .heightIn(min = 56.dp)
                .padding(horizontal = Spacing.l, vertical = Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.DateRange, contentDescription = null, tint = scheme.primary)
            Column(Modifier.weight(1f)) {
                Text(window.kind.periodLabel, style = MaterialTheme.typography.titleSmall)
                if (dateText != null) {
                    Text(dateText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null, tint = scheme.onSurfaceVariant)
        }
    }

    when (page) {
        PeriodPickerPage.CLOSED -> Unit
        PeriodPickerPage.OPTIONS -> PeriodOptions(
            selected = window.kind,
            onDismiss = { page = PeriodPickerPage.CLOSED },
            onSelect = { kind ->
                if (kind == WindowKind.CUSTOM) {
                    page = PeriodPickerPage.CUSTOM
                } else {
                    page = PeriodPickerPage.CLOSED
                    val next = TrendWindow(kind)
                    if (next != window) onWindowChange(next)
                }
            },
        )
        PeriodPickerPage.CUSTOM -> CustomTrendRangeDialog(
            window = window,
            today = data?.today,
            earliest = data?.earliest,
            range = data?.let { window.resolve(it.today, it.earliest) },
            onDismiss = { page = PeriodPickerPage.OPTIONS },
            onApply = { next ->
                page = PeriodPickerPage.CLOSED
                if (next != window) onWindowChange(next)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodOptions(selected: WindowKind, onDismiss: () -> Unit, onSelect: (WindowKind) -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val scheme = MaterialTheme.colorScheme
    val selectedFocus = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.safeDrawing },
    ) {
        LaunchedEffect(Unit) { selectedFocus.requestFocus() }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.l),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Date range",
                    Modifier.weight(1f).padding(start = Spacing.m).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = {
                    scope.launch {
                        sheetState.hide()
                        onDismiss()
                    }
                }) { Icon(Icons.Outlined.Close, "Close date ranges") }
            }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                WindowKind.entries.forEach { kind ->
                    val active = kind == selected
                    Surface(
                        shape = shape,
                        color = if (active) scheme.secondaryContainer else scheme.surfaceContainerLow,
                        contentColor = if (active) scheme.onSecondaryContainer else scheme.onSurface,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .then(if (active) Modifier.focusRequester(selectedFocus) else Modifier)
                                .selectable(selected = active, role = Role.RadioButton, onClick = {
                                    scope.launch {
                                        sheetState.hide()
                                        onSelect(kind)
                                    }
                                })
                                .heightIn(min = 48.dp)
                                .padding(horizontal = Spacing.m, vertical = Spacing.s),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(kind.periodLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                if (active) Icon(Icons.Outlined.Check, contentDescription = null)
                                else if (kind == WindowKind.CUSTOM) Icon(Icons.Outlined.DateRange, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun periodDates(range: DateRange): String {
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val start = range.start.format(format)
    return if (range.start == range.end) start else "$start – ${range.end.format(format)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomTrendRangeDialog(
    window: TrendWindow,
    today: LocalDate?,
    earliest: LocalDate?,
    range: DateRange?,
    onDismiss: () -> Unit,
    onApply: (TrendWindow) -> Unit,
) {
    val max = today ?: LocalDate.now()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = (window.customStart ?: range?.start)?.utcMillis(),
        initialSelectedEndDateMillis = (window.customEnd ?: range?.end)?.utcMillis(),
        // Wide enough for the history, an earlier custom start, and at least last year.
        yearRange = listOfNotNull(earliest?.year, (window.customStart ?: range?.start)?.year, max.minusYears(1).year).min()..max.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = !utcTimeMillis.utcDate().isAfter(max)
            override fun isSelectableYear(year: Int): Boolean = year <= max.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis?.utcDate()
                    if (start != null) onApply(TrendWindow.custom(start, state.selectedEndDateMillis?.utcDate() ?: start))
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.height(480.dp), showModeToggle = true)
    }
}

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
