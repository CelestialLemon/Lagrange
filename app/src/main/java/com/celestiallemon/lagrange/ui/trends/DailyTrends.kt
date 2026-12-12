package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.domain.DailyMetrics
import com.celestiallemon.lagrange.domain.DateRange
import com.celestiallemon.lagrange.domain.DayBreakdown
import com.celestiallemon.lagrange.domain.DayQuality
import com.celestiallemon.lagrange.domain.TrendMetric
import com.celestiallemon.lagrange.domain.TrendPoint
import com.celestiallemon.lagrange.domain.TrendReport
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.ui.components.Info
import com.celestiallemon.lagrange.ui.components.InfoButton
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.formatDay
import com.celestiallemon.lagrange.ui.formatDurationShort
import com.celestiallemon.lagrange.ui.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A chart point and its full daily rollup, shared by bar taps and calendar selection. */
internal data class DailyTrendSelection(
    val point: TrendPoint,
    val metric: TrendMetric,
    val day: DailyMetrics?,
    val today: LocalDate?,
)

@Composable
internal fun DailyTrends(
    report: TrendReport,
    days: Map<LocalDate, DailyMetrics>,
    today: LocalDate?,
    requestedWindow: TrendWindow,
    onMetric: (TrendMetric) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    selectedDayContent: @Composable (DailyTrendSelection, (() -> Unit)?) -> Unit = { selection, onOpen ->
        DailySelectionCallout(selection, onOpen)
    },
) {
    var selected by key(requestedWindow, report.range) {
        rememberSaveable { mutableStateOf<String?>(null) }
    }
    var ma7 by rememberSaveable { mutableStateOf(false) }
    var ma28 by rememberSaveable { mutableStateOf(false) }
    val bar = barColor(report.metric)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        ChartPanel(
            report, bar, ma7, ma28, { ma7 = !ma7 }, { ma28 = !ma28 },
            selected?.let(LocalDate::parse), { selected = it?.toString() }, onMetric,
            days, today, onOpenDay, selectedDayContent,
        )
        Row(Modifier.padding(horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            CoverageLegend(
                report.coveredDays, report.partialDays, report.noDataDays, report.inProgressDays,
                if (report.metric == TrendMetric.ACTIVE_USAGE) categoryColor(AppCategory.NEUTRAL) else bar,
                Modifier.weight(1f),
            )
            InfoButton(
                Info(
                    "Covered, partial and missing days",
                    "A covered day was recorded from start to end. A partial day had a gap in recording (the phone was " +
                        "off, or Lagrange was stopped): its bar shows what was seen, hatched, and it never enters an average " +
                        "or comparison. A day with no data is left empty rather than drawn as zero.\n\n" +
                        "Averages and the change against the previous period only use covered days, and only when each " +
                        "side has enough of them." + (deltaDetail(report.delta, report.metric.unit)?.let { "\n\n$it" } ?: ""),
                ),
            )
        }
    }
}

@Composable
private fun ChartPanel(
    r: TrendReport,
    bar: Color,
    ma7: Boolean,
    ma28: Boolean,
    toggle7: () -> Unit,
    toggle28: () -> Unit,
    selected: LocalDate?,
    onSelect: (LocalDate?) -> Unit,
    onMetric: (TrendMetric) -> Unit,
    days: Map<LocalDate, DailyMetrics>,
    today: LocalDate?,
    onOpenDay: (LocalDate) -> Unit,
    selectedDayContent: @Composable (DailyTrendSelection, (() -> Unit)?) -> Unit,
) {
    val metric = r.metric
    val stacked = metric == TrendMetric.ACTIVE_USAGE
    val stackColors = DayBreakdown.COUNTED.map { categoryColor(it) }
    val stack = remember(days, stacked) {
        if (!stacked) null else days.mapValues { (_, d) -> listOf(d.distractingMs.toDouble(), d.neutralMs.toDouble(), d.utilityMs.toDouble()) }
    }
    val colors = rememberTrendColors(bar = bar)
    val budget = r.points.lastOrNull { it.reference != null }?.reference
    val refLabel = budget?.let { "Budget ${formatDurationShort(it.toLong())}" }
    val recordedDates = remember(r.points) {
        r.points.asSequence().filter { it.sample.quality != DayQuality.NO_DATA }.map { it.date }.toSet()
    }
    Panel(spacing = Spacing.m) {
        PickupMetricToggle(metric, onMetric)
        ChooseChartDay(
            range = r.range,
            recordedDates = recordedDates,
            selected = selected,
            onSelect = onSelect,
        )
        TrendChart(
            points = r.points,
            unit = metric.unit,
            diverging = metric.diverging,
            showMa7 = ma7,
            showMa28 = ma28,
            referenceLabel = refLabel,
            selected = selected,
            onSelect = onSelect,
            description = "${metric.label} over ${r.range.days} days, averaging ${formatMetric(r.coveredMean, metric.unit)} per covered day",
            colors = colors,
            stack = stack,
            stackColors = stackColors,
        )
        if (stacked) CategoryKey(DayBreakdown.COUNTED.zip(stackColors))
        ChartLegend(ma7, ma28, refLabel?.let { "Daily budget" }, colors, toggle7, toggle28)
        val point = selected?.let { d -> r.points.firstOrNull { it.date == d } }
        if (point != null) {
            val openDay: (() -> Unit)? =
                if (point.sample.quality != DayQuality.NO_DATA) ({ onOpenDay(point.date) }) else null
            selectedDayContent(DailyTrendSelection(point, metric, days[point.date], today), openDay)
        } else {
            Text(
                if (metric == TrendMetric.PHYSICAL_PICKUPS) {
                    "The inner bar is sessions (unlocks, quick locks merged). Tap a bar to see that day."
                } else {
                    "Tap a bar to see that day."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChooseChartDay(range: DateRange, recordedDates: Set<LocalDate>, selected: LocalDate?, onSelect: (LocalDate) -> Unit) {
    var picking by rememberSaveable(range.start.toString(), range.end.toString()) { mutableStateOf(false) }
    TextButton(
        onClick = { picking = true },
        enabled = recordedDates.isNotEmpty(),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Spacing.s))
        Text("Choose day")
    }
    if (picking && recordedDates.isNotEmpty()) {
        val initialDate = selected?.takeIf { it in recordedDates } ?: recordedDates.max()
        val selectableDates = remember(recordedDates) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis.chartDate() in recordedDates
            }
        }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = range.start.year..range.end.year,
            selectableDates = selectableDates,
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                val date = state.selectedDateMillis?.chartDate()?.takeIf { it in recordedDates }
                TextButton(enabled = date != null, onClick = {
                    date?.let(onSelect)
                    picking = false
                }) { Text("Show day") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state)
        }
    }
}

private fun Long.chartDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun DailySelectionCallout(selection: DailyTrendSelection, onOpen: (() -> Unit)?) {
    val (point, metric, day, today) = selection
    val dateLabel = when (point.date) {
        today -> "Today"
        today?.minusDays(1) -> "Yesterday"
        else -> formatDay(point.date) + if (point.date.year != today?.year) " ${point.date.year}" else ""
    }
    val recorded = day?.takeIf { point.sample.quality != DayQuality.NO_DATA }
    val summary = recorded?.let {
        buildList {
            if (metric != TrendMetric.ACTIVE_USAGE) {
                val prefix = if (it.quality == DayQuality.PARTIAL) "≥ " else ""
                add("$prefix${formatDurationShort(it.activeMs)} screen time")
            }
            if (metric != TrendMetric.DISTRACTING && it.distractingMs == 0L) add("0m distracting")
            if (metric != TrendMetric.PHYSICAL_PICKUPS) add("${it.pickups} pickups")
        }.joinToString(" · ")
    }
    DayCallout(
        point,
        metric.unit,
        valueLabel = metric.label,
        secondaryLabel = if (metric == TrendMetric.PHYSICAL_PICKUPS) "sessions" else null,
        parts = recorded?.let {
            DayBreakdown.COUNTED.zip(listOf(it.distractingMs, it.neutralMs, it.utilityMs))
                .filterNot { (category, _) -> metric == TrendMetric.DISTRACTING && category == AppCategory.DISTRACTING }
        },
        onOpen = onOpen,
        dateLabel = dateLabel,
        summary = summary,
    )
}
