package com.celestiallemon.lagrange.ui.day

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.celestiallemon.lagrange.domain.DayBreakdown
import com.celestiallemon.lagrange.ui.SessionDetail
import com.celestiallemon.lagrange.ui.TodayState
import com.celestiallemon.lagrange.ui.afterReady
import com.celestiallemon.lagrange.ui.components.EmptyState
import com.celestiallemon.lagrange.ui.components.LagrangeScreen
import com.celestiallemon.lagrange.ui.dayState
import com.celestiallemon.lagrange.ui.formatDay
import com.celestiallemon.lagrange.ui.graph
import com.celestiallemon.lagrange.ui.loadSessionDetail
import com.celestiallemon.lagrange.ui.minuteTickFlow
import com.celestiallemon.lagrange.ui.theme.Spacing
import com.celestiallemon.lagrange.ui.theme.rise
import com.celestiallemon.lagrange.ui.today.SessionDetailSheet
import com.celestiallemon.lagrange.ui.today.TodayActions
import com.celestiallemon.lagrange.ui.today.dayBody
import com.celestiallemon.lagrange.ui.today.dayStatusOf
import com.celestiallemon.lagrange.ui.today.rememberDayScreenState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** How far back and forward a day can be stepped: the first day with data, and today. */
data class DayBounds(val today: LocalDate, val earliest: LocalDate?)

/** One earlier day, live (a rebuild or a category change shows at once). */
@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.graph
    private val date = MutableStateFlow<LocalDate?>(null)

    fun show(d: LocalDate) {
        date.value = d
    }

    val bounds: StateFlow<DayBounds?> = graph.afterReady {
        minuteTickFlow().mapLatest { now -> withContext(Dispatchers.IO) { DayBounds(derived.dateOf(now), trends.earliest()) } }.distinctUntilChanged()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<TodayState?> = date.filterNotNull().flatMapLatest { d ->
        graph.afterReady { dayState(d, flowOf(null), budgetFromPrefs = false) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val openDetail = MutableStateFlow<String?>(null)

    val detail: StateFlow<SessionDetail?> = openDetail.mapLatest { key ->
        if (key == null) return@mapLatest null
        withContext(Dispatchers.IO) {
            val episode = state.value?.episodes?.firstOrNull { it.session.episodeKey == key } ?: return@withContext null
            loadSessionDetail(graph.database, episode)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun loadDetail(episodeKey: String?) {
        openDetail.value = episodeKey
    }
}

/** "Today", "Yesterday", or the date (with the year once it isn't this one). */
internal fun dayTitle(date: LocalDate, today: LocalDate?): String = when {
    today == null -> formatDay(date)
    date == today -> "Today"
    date == today.minusDays(1) -> "Yesterday"
    date.year != today.year -> "${formatDay(date)} ${date.year}"
    else -> formatDay(date)
}

/**
 * One day of history, the way Digital Wellbeing shows it: step back and forward a day at a time, or pick a date,
 * and see that day's budget, screen time, every app used and its sessions.
 */
@Composable
fun DayScreen(
    date: LocalDate,
    onDate: (LocalDate) -> Unit,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpenApp: ((Long) -> Unit)?,
    vm: DayViewModel = viewModel(),
) {
    LaunchedEffect(date) { vm.show(date) }
    val bounds by vm.bounds.collectAsStateWithLifecycle()
    val loaded by vm.state.collectAsStateWithLifecycle()
    val detail by vm.detail.collectAsStateWithLifecycle()
    // Until the view model has caught up with the chosen date, what it holds is another day's.
    val s = loaded?.takeIf { it.date == date }
    val ui = rememberDayScreenState(date.toString())
    // Today opened from history is still being lived: say "so far", show the phone-free stretch running now.
    val isToday = date == bounds?.today
    val breakdown = remember(s?.apps, s?.packages) { if (s == null) DayBreakdown.EMPTY else DayBreakdown.of(s.apps, s.packages) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    fun go(d: LocalDate) {
        openKey = null
        onDate(d)
    }

    LagrangeScreen(title = dayTitle(date, bounds?.today), contentPadding = padding, onBack = onBack) {
        item("navigator") {
            DayNavigator(date, bounds, ::go, Modifier.rise(0))
        }
        when {
            s == null -> item("loading") { EmptyState("Reading this day", "One moment.") }
            s.rollup == null -> item("no-data") {
                EmptyState(
                    "Nothing recorded this day",
                    if (bounds?.earliest?.let { date.isBefore(it) } == true) "Lagrange started recording later." else "The phone may have been off, or recording was stopped.",
                )
            }
            else -> dayBody(
                s,
                breakdown,
                dayStatusOf(s.rollup.dayStatus),
                now = System.currentTimeMillis(),
                live = isToday,
                actions = TodayActions(
                    onEditBudget = null,
                    onEditNote = null,
                    onOpenSession = {
                        openKey = it.session.episodeKey
                        vm.loadDetail(it.session.episodeKey)
                    },
                    onOpenApp = onOpenApp,
                ),
                ui = ui,
            )
        }
    }

    val opened = openKey?.let { key -> s?.episodes?.firstOrNull { it.session.episodeKey == key } }
    if (opened != null && s != null) {
        SessionDetailSheet(
            episode = opened,
            packages = s.packages,
            detail = detail?.takeIf { it.episodeKey == opened.session.episodeKey },
            onDismiss = {
                openKey = null
                vm.loadDetail(null)
            },
        )
    }
}

/** ‹ previous day · the date (tap for a calendar) · next day ›. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayNavigator(date: LocalDate, bounds: DayBounds?, onDate: (LocalDate) -> Unit, modifier: Modifier) {
    var picking by remember { mutableStateOf(false) }
    val today = bounds?.today
    val earliest = bounds?.earliest
    val canBack = earliest == null || date.isAfter(earliest)
    val canForward = today != null && date.isBefore(today)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        FilledTonalIconButton(onClick = { onDate(date.minusDays(1)) }, enabled = canBack) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous day")
        }
        TextButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.s))
            Text(formatDay(date) + if (today != null && date.year != today.year) " ${date.year}" else "", style = MaterialTheme.typography.titleMedium)
        }
        FilledTonalIconButton(onClick = { onDate(date.plusDays(1)) }, enabled = canForward) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next day")
        }
    }
    if (picking) {
        val max = today ?: maxOf(LocalDate.now(), date)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.utcMillis(),
            // The shown date can be past the device's "today" after a westward trip over New Year: keep it in range.
            yearRange = minOf(earliest?.year ?: max.year, date.year, max.year - 1)..maxOf(max.year, date.year),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = utcTimeMillis.utcDate()
                    return !d.isAfter(max) && (earliest == null || !d.isBefore(earliest))
                }

                override fun isSelectableYear(year: Int): Boolean = year <= maxOf(max.year, date.year)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.utcDate()?.let(onDate)
                        picking = false
                    },
                ) { Text("Show day") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state, showModeToggle = true)
        }
    }
}

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
