package com.celestiallemon.lagrange.ui.today

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import com.celestiallemon.lagrange.ui.day.appListItems
import com.celestiallemon.lagrange.ui.day.UsageHero
import com.celestiallemon.lagrange.ui.components.SectionHeader
import com.celestiallemon.lagrange.ui.components.Dot
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.celestiallemon.lagrange.data.RecomputeProgress
import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.data.db.DayStatus
import com.celestiallemon.lagrange.data.db.PackageEntity
import com.celestiallemon.lagrange.system.PermissionHealth
import com.celestiallemon.lagrange.ui.CollectorStats
import com.celestiallemon.lagrange.ui.EpisodeUi
import com.celestiallemon.lagrange.ui.MainViewModel
import com.celestiallemon.lagrange.ui.TodayState
import com.celestiallemon.lagrange.ui.TodayViewModel
import com.celestiallemon.lagrange.ui.components.Banner
import com.celestiallemon.lagrange.ui.components.CountUpText
import com.celestiallemon.lagrange.ui.components.EmptyState
import com.celestiallemon.lagrange.ui.components.LagrangeScreen
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.components.Segment
import com.celestiallemon.lagrange.ui.components.SplitMeter
import com.celestiallemon.lagrange.ui.components.Stat
import com.celestiallemon.lagrange.ui.components.StatStrip
import com.celestiallemon.lagrange.ui.components.Tag
import com.celestiallemon.lagrange.ui.formatClock
import com.celestiallemon.lagrange.ui.formatDay
import com.celestiallemon.lagrange.ui.formatDurationShort
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.theme.Lagrange
import com.celestiallemon.lagrange.ui.theme.Motion
import com.celestiallemon.lagrange.ui.theme.NumberStyles
import com.celestiallemon.lagrange.ui.theme.Spacing
import com.celestiallemon.lagrange.ui.theme.Tone
import com.celestiallemon.lagrange.ui.theme.rise
import com.celestiallemon.lagrange.domain.DayBreakdown
import com.celestiallemon.lagrange.ui.day.DayUsageState
import com.celestiallemon.lagrange.ui.day.rememberDayUsageState
import java.time.LocalDate
import kotlin.math.roundToInt

/** What Today (or a past day) can do; the screen itself holds no business logic. */
class TodayActions(
    /** Null where the day can't be edited (history). */
    val onEditBudget: (() -> Unit)? = {},
    val onEditNote: (() -> Unit)? = {},
    val onOpenSession: (EpisodeUi) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    /** Opens one app's history; null hides the affordance. */
    val onOpenApp: ((Long) -> Unit)? = null,
    /** Opens an earlier day; null hides the affordance. */
    val onOpenDay: ((LocalDate) -> Unit)? = null,
)

/** The parts of a day screen that live in Compose state rather than the view model. */
@Stable
class DayScreenState internal constructor(
    val usage: DayUsageState,
    sessions: MutableState<Boolean>,
    details: MutableState<Boolean>,
    filter: MutableState<TimelineFilter>,
) {
    var sessionsOpen by sessions
    var detailsOpen by details
    internal var filter by filter
}

@Composable
fun rememberDayScreenState(key: Any? = Unit): DayScreenState {
    val usage = rememberDayUsageState(key)
    val sessions = rememberSaveable(key) { mutableStateOf(false) }
    val details = rememberSaveable(key) { mutableStateOf(false) }
    val filter = rememberSaveable(key) { mutableStateOf(TimelineFilter.ALL) }
    return remember(usage, sessions, details, filter) { DayScreenState(usage, sessions, details, filter) }
}

@Composable
fun TodayScreen(
    main: MainViewModel,
    padding: PaddingValues,
    onOpenSettings: () -> Unit,
    onOpenApp: ((Long) -> Unit)? = null,
    onOpenDay: ((LocalDate) -> Unit)? = null,
    today: TodayViewModel = viewModel(),
) {
    val stats by main.stats.collectAsStateWithLifecycle()
    val health by main.health.collectAsStateWithLifecycle()
    val state by today.state.collectAsStateWithLifecycle()
    val progress by today.progress.collectAsStateWithLifecycle()
    val detail by today.detail.collectAsStateWithLifecycle()

    // Keyed by episode key, not row id: a rebuild replaces rows (new ids) but keeps keys, so the sheet stays open.
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var editingBudget by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf(false) }
    val s = state
    fun open(key: String) {
        openKey = key
        today.loadDetail(key)
    }

    TodayContent(
        state = s,
        stats = stats,
        health = health,
        progress = progress,
        now = System.currentTimeMillis(),
        padding = padding,
        actions = TodayActions(
            onEditBudget = { editingBudget = true },
            onEditNote = { editingNote = true },
            onOpenSession = { open(it.session.episodeKey) },
            onOpenSettings = onOpenSettings,
            onOpenApp = onOpenApp,
            onOpenDay = onOpenDay,
        ),
    )

    val opened = openKey?.let { key -> s?.episodes?.firstOrNull { it.session.episodeKey == key } }
    if (opened != null && s != null) {
        SessionDetailSheet(
            episode = opened,
            packages = s.packages,
            detail = detail?.takeIf { it.episodeKey == opened.session.episodeKey },
            onDismiss = {
                openKey = null
                today.loadDetail(null)
            },
        )
    }
    if (editingBudget && s != null) {
        BudgetSheet(current = s.budgetMs, onDismiss = { editingBudget = false }, onSave = {
            today.setBudget(it)
            editingBudget = false
        })
    }
    if (editingNote && s != null) {
        NoteSheet(initial = s.note?.noteText.orEmpty(), date = s.date, onDismiss = { editingNote = false }, onSave = {
            today.saveNote(s.date, it)
            editingNote = false
        })
    }
}

@Composable
fun TodayContent(
    state: TodayState?,
    stats: CollectorStats,
    health: PermissionHealth,
    progress: RecomputeProgress,
    now: Long,
    padding: PaddingValues,
    actions: TodayActions = TodayActions(),
) {
    val s = state
    val dayStatus = dayStatusOf(s?.rollup?.dayStatus)
    val ui = rememberDayScreenState()
    val breakdown = remember(s?.apps, s?.packages) { if (s == null) DayBreakdown.EMPTY else DayBreakdown.of(s.apps, s.packages) }

    val openDay = actions.onOpenDay
    LagrangeScreen(
        title = "Today",
        contentPadding = padding,
        actions = {
            if (openDay != null && s != null) {
                IconButton(onClick = { openDay(s.date.minusDays(1)) }) { Icon(Icons.Outlined.History, contentDescription = "Earlier days") }
            }
        },
    ) {
        // One banner at most, the most important first.
        val banner = todayBanner(progress, health, stats, dayStatus, now)
        if (banner != null) item("banner") { TodayBannerView(banner, actions.onOpenSettings, Modifier.rise(0)) }

        if (s == null) return@LagrangeScreen
        if (s.rollup == null) {
            item("empty") {
                EmptyState(
                    title = "Your first timeline is on its way",
                    body = "Lagrange is quietly recording. As soon as a harvest lands, raw events become honest sessions: " +
                        "glances, quick checks, focused stretches and rabbit holes.",
                    modifier = Modifier.rise(1),
                )
            }
            return@LagrangeScreen
        }
        dayBody(s, breakdown, dayStatus, now, live = true, actions = actions, ui = ui)
    }
}

/**
 * Everything one day shows, today or any earlier day, in the order you'd ask about it: where did the time go (the
 * sunburst, then every app), how does that sit with the budget, what was the day's rhythm, and, folded away, the
 * sessions and the rest of the details.
 */
internal fun LazyListScope.dayBody(
    s: TodayState,
    breakdown: DayBreakdown,
    dayStatus: DayStatus?,
    now: Long,
    live: Boolean,
    actions: TodayActions,
    ui: DayScreenState,
) {
    item("header") { DayHeader(s, dayStatus, live, actions, Modifier.rise(1)) }
    item("hero") {
        UsageHero(breakdown, ui.usage, Modifier.rise(1).padding(vertical = Spacing.s)) { HeroCenter(s, breakdown, dayStatus, live) }
    }
    if (s.budgetMs > 0) item("budget") { BudgetBar(s, live, actions.onEditBudget, Modifier.rise(2)) }
    appListItems(breakdown, ui.usage, actions.onOpenApp, emptyText = if (live) "No app time yet today." else "No app time this day.")
    item("rhythm") { RhythmStrip(s, now, live, Modifier.padding(top = Spacing.l)) }
    sessionItems(
        episodes = s.episodes,
        packages = s.packages,
        expanded = ui.sessionsOpen,
        onToggle = { ui.sessionsOpen = !ui.sessionsOpen },
        filter = ui.filter,
        onFilter = { ui.filter = it },
        onOpen = actions.onOpenSession,
    )
    item("details") {
        DayDetails(s, expanded = ui.detailsOpen, onToggle = { ui.detailsOpen = !ui.detailsOpen }, modifier = Modifier.padding(top = Spacing.s))
    }
}

// -- Banner -----------------------------------------------------------------------------------------------------------

private enum class TodayBanner { Rebuilding, Setup, Overdue, Gap }

private fun todayBanner(progress: RecomputeProgress, health: PermissionHealth, stats: CollectorStats, status: DayStatus?, now: Long): Pair<TodayBanner, RecomputeProgress>? = when {
    progress.running -> TodayBanner.Rebuilding
    !health.coreReady -> TodayBanner.Setup
    stats.harvestOverdue(now) -> TodayBanner.Overdue
    status == DayStatus.UNCERTAIN_COVERAGE -> TodayBanner.Gap
    else -> null
}?.let { it to progress }

@Composable
private fun TodayBannerView(b: Pair<TodayBanner, RecomputeProgress>, onOpenSettings: () -> Unit, modifier: Modifier) {
    val (kind, p) = b
    when (kind) {
        TodayBanner.Rebuilding -> Banner(
            "Rebuilding your timeline",
            Tone.Brand,
            Icons.Outlined.Sync,
            body = "${p.doneDays} of ${p.totalDays} days done. Figures may shift a little until it finishes.",
            modifier = modifier,
        )
        TodayBanner.Setup -> Banner(
            "Finish setting up",
            Tone.Caution,
            Icons.Outlined.WarningAmber,
            body = "Usage Access and Notification Access let Lagrange record. Until both are on, days count as partial.",
            action = "Open permissions" to onOpenSettings,
            modifier = modifier,
        )
        TodayBanner.Overdue -> Banner(
            "Nothing recorded for over two days",
            Tone.Caution,
            Icons.Outlined.HourglassEmpty,
            body = "Android keeps only about a week of usage history. Check battery settings so recording keeps up.",
            action = "Check settings" to onOpenSettings,
            modifier = modifier,
        )
        TodayBanner.Gap -> Banner(
            "Recording had a gap today",
            Tone.Caution,
            Icons.Outlined.WarningAmber,
            body = "Numbers are a lower bound, so today isn't compared with your usual.",
            modifier = modifier,
        )
    }
}

// -- Header and hero -------------------------------------------------------------------------------------------------

internal fun headline(s: TodayState, status: DayStatus?, live: Boolean = true): String = when {
    status == DayStatus.SPIKE -> "A heavier day than usual"
    status == DayStatus.GOOD_DAY -> if (live) "A lighter day so far" else "A lighter day than usual"
    s.budgetMs > 0 && (s.rollup?.distractingMs ?: 0) > s.budgetMs -> "Past ${if (live) "today's" else "the day's"} budget"
    status == DayStatus.NORMAL -> if (live) "A typical day so far" else "A typical day"
    status == DayStatus.UNCERTAIN_COVERAGE -> "A partly recorded day"
    else -> if (live) "Your day so far" else "Your day"
}

/** One line of verdict, the date (today only; a past day's date is in its navigator), the status and the day's note. */
@Composable
private fun DayHeader(s: TodayState, status: DayStatus?, live: Boolean, actions: TodayActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (live) Text(formatDay(s.date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(headline(s, status, live), style = MaterialTheme.typography.titleLarge)
        val note = s.note?.noteText
        val editNote = actions.onEditNote
        val tagged = status != null && status != DayStatus.NORMAL
        if (tagged || editNote != null || note != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (tagged) Tag(status!!.chip, tone = status.tone, modifier = Modifier.align(Alignment.CenterVertically))
                if (editNote != null || note != null) {
                    AssistChip(
                        onClick = { editNote?.invoke() },
                        enabled = editNote != null,
                        label = { Text(note ?: "Add a note", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)) },
                        leadingIcon = { Icon(Icons.Outlined.EditNote, null, Modifier.size(AssistChipDefaults.IconSize)) },
                    )
                }
            }
        }
    }
}

/** The middle of the ring: the day's screen time, and how it sits against the usual for this day of the week. */
@Composable
private fun HeroCenter(s: TodayState, b: DayBreakdown, status: DayStatus?, live: Boolean) {
    val lowerBound = status == DayStatus.UNCERTAIN_COVERAGE
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (lowerBound) Text("≥", style = NumberStyles.stat, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CountUpText(b.totalMs, ::formatDurationShort, NumberStyles.hero.copy(fontSize = NumberStyles.hero.fontSize * 0.7f))
    }
    Text("screen time", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val (caption, tone) = usualCaption(s, b.totalMs, status, live)
    if (caption != null) {
        Text(
            caption,
            style = MaterialTheme.typography.labelMedium,
            color = if (tone == Tone.Neutral) MaterialTheme.colorScheme.onSurfaceVariant else Lagrange.colors.tone(tone).accent,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
    }
}

/** "usually 2h 40m", tinted when the day runs well over or under; or how far the baseline has to go. */
internal fun usualCaption(s: TodayState, totalMs: Long, status: DayStatus?, live: Boolean): Pair<String?, Tone> {
    val cmp = s.comparison
    val median = (cmp?.slice?.medianMs ?: s.rollup?.baselineMedianMs?.takeIf { !live })
        ?.takeIf { status != DayStatus.UNCERTAIN_COVERAGE }
    return when {
        median != null -> "usually ${formatDurationShort(median)}" to when {
            totalMs > median * 1.2 -> Tone.Ember
            totalMs < median * 0.8 -> Tone.Good
            else -> Tone.Neutral
        }
        cmp != null && cmp.coveredDays < cmp.coveredDaysNeeded -> "baseline ${cmp.coveredDays}/${cmp.coveredDaysNeeded} days" to Tone.Neutral
        else -> null to Tone.Neutral
    }
}

/**
 * Distracting time against the daily budget, as one bar. Today it's the thing you can change, so tapping edits it;
 * a past day shows the budget that applied then.
 */
@Composable
private fun BudgetBar(s: TodayState, live: Boolean, onEdit: (() -> Unit)?, modifier: Modifier) {
    val used = s.rollup?.distractingMs ?: 0L
    val budget = s.budgetMs
    val over = used > budget
    val colors = Lagrange.colors
    val accent = if (over) colors.critical.accent else colors.category.distracting
    Panel(
        modifier.semantics(mergeDescendants = true) {},
        onClick = onEdit,
        onClickLabel = "Edit budget",
        spacing = Spacing.s,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(categoryColor(AppCategory.DISTRACTING), size = 8.dp)
            Spacer(Modifier.width(Spacing.s))
            Text("Distracting budget", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${formatDurationShort(used)} of ${formatDurationShort(budget)}", style = NumberStyles.inline)
        }
        SplitMeter(
            listOf(
                Segment(used.coerceAtMost(budget).toFloat(), accent),
                Segment((budget - used).coerceAtLeast(0).toFloat(), MaterialTheme.colorScheme.surfaceContainerHighest),
            ),
            height = 8.dp,
        )
        Text(
            when {
                over -> "${formatDurationShort(used - budget)} over"
                live -> "${formatDurationShort(budget - used)} left"
                else -> "${formatDurationShort(budget - used)} under"
            } + if (onEdit != null) " · tap to change" else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (over) colors.critical.accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// -- Rhythm -----------------------------------------------------------------------------------------------------------

/** How the day was lived, beyond the totals: how often the phone came out, and the longest stretch without it. */
@Composable
private fun RhythmStrip(s: TodayState, now: Long, live: Boolean, modifier: Modifier) {
    val r = s.rollup ?: return
    val unlocked = s.episodes.filter { !it.session.isGlanceOnly }
    val inProgress = unlocked.lastOrNull()?.takeIf { it.isInProgress }
    val lastEnded = unlocked.lastOrNull { !it.isInProgress }
    // While Lagrange itself is open there is always an in-progress session; the honest "current" stretch is the one
    // that ended with this pickup. Earlier days have no "now".
    val current = when {
        !live -> null
        inProgress != null && lastEnded != null -> inProgress.session.startMs - lastEnded.session.endMs
        lastEnded != null -> now - lastEnded.session.endMs
        else -> null
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        SectionHeader("Rhythm", topPadding = 0.dp)
        Panel(spacing = Spacing.s) {
            StatStrip {
                Stat("Pickups", r.physicalPickupCount.toString(), Modifier.weight(1f), caption = "${r.episodeCount} sessions")
                Stat(
                    "Phone-free",
                    if (r.longestFocusGapMs > 0) formatDurationShort(r.longestFocusGapMs) else "–",
                    Modifier.weight(1f),
                    caption = current?.let { (if (inProgress != null) "before this: " else "now: ") + formatDurationShort(it) } ?: "longest",
                )
                Stat("Notifications", r.notificationCount.toString(), Modifier.weight(1f), caption = r.firstPickupMs?.let { "first pickup ${formatClock(it)}" })
            }
        }
    }
}

internal fun PackageEntity?.categoryOrNeutral(): AppCategory =
    this?.category?.let { c -> AppCategory.entries.firstOrNull { it.name == c } } ?: AppCategory.NEUTRAL

// -- Day details ------------------------------------------------------------------------------------------------------

/** Everything else about the day, folded away: useful, but not what you open the app for. */
@Composable
private fun DayDetails(s: TodayState, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val r = s.rollup ?: return
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, Motion.spatialFast(), label = "chevron")
    Panel(modifier.animateContentSize(Motion.spatial()), onClick = onToggle, onClickLabel = if (expanded) "Hide day details" else "Show day details") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Day details", style = MaterialTheme.typography.titleMedium)
                if (!expanded) {
                    Text("Glances, quick checks, screen-on time…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(chevron))
        }
        if (expanded) {
            val cells = listOf(
                "Screen on" to formatDurationShort(r.totalScreenMs),
                "Glances" to r.glanceCount.toString(),
                "Quick checks" to r.microCheckCount.toString(),
                "Rabbit holes" to r.rabbitHoleCount.toString(),
                "Last active" to (r.lastActivityMs?.let { formatClock(it) } ?: "–"),
                "Overnight" to (r.overnightGapMs?.let { formatDurationShort(it) } ?: "–"),
            )
            cells.chunked(3).forEach { row ->
                StatStrip {
                    row.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f), valueStyle = NumberStyles.stat.copy(fontSize = NumberStyles.stat.fontSize * 0.8f)) }
                }
            }
        }
    }
}
