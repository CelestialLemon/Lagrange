package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.data.db.DayStatus
import com.celestiallemon.lagrange.domain.DailyMetrics
import com.celestiallemon.lagrange.domain.DayBreakdown
import com.celestiallemon.lagrange.domain.DayQuality
import com.celestiallemon.lagrange.domain.TrendMetric
import com.celestiallemon.lagrange.domain.TrendPoint
import com.celestiallemon.lagrange.domain.TrendReport
import com.celestiallemon.lagrange.ui.components.DetailSheet
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.components.label
import com.celestiallemon.lagrange.ui.formatCount
import com.celestiallemon.lagrange.ui.formatDurationShort
import com.celestiallemon.lagrange.ui.theme.Spacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The chart and its day readout. The caller owns date selection so it can retain it across metrics
 * and reset it on range changes. Until a date is chosen, the latest day in the plotted range is focused.
 */
@Composable
internal fun DailyTrendChart(
    report: TrendReport,
    days: Map<LocalDate, DailyMetrics>,
    bar: Color,
    showMa7: Boolean,
    showMa28: Boolean,
    onToggleMa7: () -> Unit,
    onToggleMa28: () -> Unit,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    today: LocalDate? = null,
) {
    val metric = report.metric
    val points = report.points
    val series = remember(days, metric) {
        if (metric != TrendMetric.ACTIVE_USAGE) null else days.mapValues { (_, day) ->
            listOf(day.distractingMs.toDouble(), day.neutralMs.toDouble(), day.utilityMs.toDouble())
        }
    }
    val stackColors = if (series == null) emptyList() else DayBreakdown.COUNTED.map { categoryColor(it) }
    val colors = rememberTrendColors(bar)
    val budget = points.lastOrNull { it.reference != null }?.reference
    val index = points.indexOfFirst { it.date == selected }.takeIf { it >= 0 } ?: points.lastIndex
    val point = points.getOrNull(index)

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        TrendChart(
            points = points,
            unit = metric.unit,
            diverging = metric.diverging,
            showMa7 = showMa7,
            showMa28 = showMa28,
            referenceLabel = budget?.let { "Budget ${formatDurationShort(it.toLong())}" },
            selected = point?.date,
            onSelect = { date -> date?.let(onSelect) },
            description = "${metric.label} over ${report.range.days} days, averaging " +
                "${formatMetric(report.coveredMean, metric.unit)} per covered day. " +
                "Choose a bar or use Previous day and Next day.",
            colors = colors,
            stack = series,
            stackColors = stackColors,
            showSelectionCursor = true,
        )
        if (point != null) {
            var detailsOpen by remember(point.date, metric, report.range) { mutableStateOf(false) }
            SelectedDayReadout(
                point = point,
                metric = metric,
                previousDay = points.getOrNull(index - 1)?.date,
                nextDay = points.getOrNull(index + 1)?.date,
                onSelect = onSelect,
                onDetails = { detailsOpen = true },
                onOpenDay = { onOpenDay(point.date) },
            )
            if (detailsOpen) {
                SelectedDayDetails(
                    point = point,
                    metric = metric,
                    day = days[point.date],
                    today = today,
                    onDismiss = { detailsOpen = false },
                )
            }
        }
        if (series != null) CategoryKey(DayBreakdown.COUNTED.zip(stackColors))
        if (metric == TrendMetric.PHYSICAL_PICKUPS) {
            Text(
                "Inner bars show sessions, with quick relocks grouped together.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ChartLegend(showMa7, showMa28, budget?.let { "Daily budget" }, colors, onToggleMa7, onToggleMa28)
    }
}

@Composable
private fun SelectedDayReadout(
    point: TrendPoint,
    metric: TrendMetric,
    previousDay: LocalDate?,
    nextDay: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onDetails: () -> Unit,
    onOpenDay: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Reserve a second line for wrapping at narrow effective widths and enlarged text.
            val effectiveWidth = maxWidth.value / LocalDensity.current.fontScale
            val metricLines = if (effectiveWidth < 165f) 2 else 1
            val labelLines = if (effectiveWidth < 115f) 2 else 1
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.s)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(dayReadoutDate.format(point.date), style = MaterialTheme.typography.titleMedium, minLines = labelLines)
                DayValue(point.sample.value?.let { formatMetric(it, metric.unit) }, metric.dayLabel, metricLines)
                metric.secondaryDayLabel?.let { label ->
                    DayValue(point.sample.secondary?.let { formatMetric(it, metric.unit) }, label, metricLines)
                }
                Text(
                    point.sample.quality.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = labelLines,
                )
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(enabled = point.sample.quality != DayQuality.NO_DATA, onClick = onOpenDay) {
                Text("See this day")
            }
            Row {
                IconButton(onClick = onDetails) {
                    Icon(Icons.Outlined.Info, "Day details")
                }
                IconButton(enabled = previousDay != null, onClick = { previousDay?.let(onSelect) }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous day")
                }
                IconButton(enabled = nextDay != null, onClick = { nextDay?.let(onSelect) }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next day")
                }
            }
        }
    }
}

@Composable
private fun DayValue(value: String?, label: String, minLines: Int = 1) {
    Text(
        buildAnnotatedString {
            append(label)
            append("  ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(value ?: "—") }
        },
        style = MaterialTheme.typography.bodyLarge,
        minLines = minLines,
    )
}

@Composable
private fun SelectedDayDetails(
    point: TrendPoint,
    metric: TrendMetric,
    day: DailyMetrics?,
    today: LocalDate?,
    onDismiss: () -> Unit,
) {
    val sample = point.sample
    DetailSheet(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                dayReadoutDate.format(point.date),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            val status = when (sample.dayStatus) {
                DayStatus.SPIKE -> "Spike"
                DayStatus.GOOD_DAY -> "Good day"
                else -> null
            }
            val relativeDate = when (point.date) {
                today -> "Today"
                today?.minusDays(1) -> "Yesterday"
                else -> null
            }
            Text(
                listOfNotNull(relativeDate, sample.quality.label, status).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DayValue(sample.value?.let { formatMetric(it, metric.unit) }, metric.dayLabel)
            metric.secondaryDayLabel?.let { label ->
                DayValue(sample.secondary?.let { formatMetric(it, metric.unit) }, label)
            }
            if (day != null && sample.quality != DayQuality.NO_DATA && metric != TrendMetric.PHYSICAL_PICKUPS) {
                DayValue(formatCount(day.pickups.toLong()), "Pickups")
            }
            val coverageNote = when {
                sample.quality == DayQuality.NO_DATA -> "No activity data was recorded. This day is excluded from averages and comparisons."
                !sample.quality.countsAsCovered -> "These values reflect the activity recorded so far. This day is excluded from averages and comparisons."
                else -> null
            }
            coverageNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        if (day != null && sample.quality != DayQuality.NO_DATA) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Screen time by category", style = MaterialTheme.typography.titleSmall)
                if (metric != TrendMetric.ACTIVE_USAGE) {
                    val prefix = if (day.quality == DayQuality.PARTIAL) "≥ " else ""
                    DayValue(prefix + formatDurationShort(day.activeMs), "Screen time")
                }
                val durations = listOf(day.distractingMs, day.neutralMs, day.utilityMs)
                DayBreakdown.COUNTED.zip(durations).forEach { (category, duration) ->
                    DayValue(formatDurationShort(duration), category.label)
                }
            }
        }
        if (point.ma7 != null || point.ma28 != null || point.reference != null) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Chart context", style = MaterialTheme.typography.titleSmall)
                point.ma7?.let { DayValue(formatMetric(it, metric.unit), "7-day average") }
                point.ma28?.let { DayValue(formatMetric(it, metric.unit), "28-day average") }
                point.reference?.let { DayValue(formatMetric(it, metric.unit), "Daily budget") }
            }
        }
    }
}

private val dayReadoutDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private val TrendMetric.dayLabel: String
    get() = when (this) {
        TrendMetric.EPISODES -> "Sessions"
        TrendMetric.VALUED_VS_REGRETTED -> "Valued"
        else -> label
    }

private val TrendMetric.secondaryDayLabel: String?
    get() = when (this) {
        TrendMetric.PHYSICAL_PICKUPS -> "Sessions"
        TrendMetric.VALUED_VS_REGRETTED -> "Regretted"
        else -> null
    }
