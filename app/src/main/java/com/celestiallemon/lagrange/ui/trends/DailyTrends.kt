package com.celestiallemon.lagrange.ui.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.celestiallemon.lagrange.domain.DayQuality
import com.celestiallemon.lagrange.domain.TrendMetric
import com.celestiallemon.lagrange.domain.TrendReport
import com.celestiallemon.lagrange.domain.TrendWindow
import com.celestiallemon.lagrange.ui.components.Info
import com.celestiallemon.lagrange.ui.components.InfoButton
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun DailyTrends(
    report: TrendReport,
    days: Map<LocalDate, DailyMetrics>,
    today: LocalDate?,
    requestedWindow: TrendWindow,
    onMetric: (TrendMetric) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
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
            days, today, onOpenDay,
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
) {
    val metric = r.metric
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
        DailyTrendChart(r, days, bar, ma7, ma28, toggle7, toggle28, selected, onSelect, onOpenDay, today)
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
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DatePicker(state = state)
            }
        }
    }
}

private fun Long.chartDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
