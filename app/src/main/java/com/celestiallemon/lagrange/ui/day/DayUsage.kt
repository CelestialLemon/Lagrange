package com.celestiallemon.lagrange.ui.day

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.domain.AppUsage
import com.celestiallemon.lagrange.domain.DayBreakdown
import com.celestiallemon.lagrange.domain.SunburstArc
import com.celestiallemon.lagrange.domain.SunburstKey
import com.celestiallemon.lagrange.domain.SunburstLayout
import com.celestiallemon.lagrange.ui.components.AppIcon
import com.celestiallemon.lagrange.ui.components.BarRow
import com.celestiallemon.lagrange.ui.components.Choice
import com.celestiallemon.lagrange.ui.components.Dot
import com.celestiallemon.lagrange.ui.components.Info
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.components.SectionHeader
import com.celestiallemon.lagrange.ui.components.categoryColor
import com.celestiallemon.lagrange.ui.components.label
import com.celestiallemon.lagrange.ui.formatDurationShort
import com.celestiallemon.lagrange.ui.theme.Lagrange
import com.celestiallemon.lagrange.ui.theme.Motion
import com.celestiallemon.lagrange.ui.theme.NumberStyles
import com.celestiallemon.lagrange.ui.theme.Spacing
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How many apps the list shows before "Show all". */
internal const val APPS_PREVIEW = 8

/** What the day's usage section remembers: the list's category filter and whether it shows every app. */
@Stable
class DayUsageState internal constructor(filter: MutableState<String?>, expanded: MutableState<Boolean>) {
    var filterName by filter
        private set
    var appsExpanded by expanded

    /** The arc picked in the sunburst; not saved, a highlight is a passing thing. */
    var selected by mutableStateOf<SunburstKey?>(null)

    val filter: AppCategory? get() = filterName?.let { n -> AppCategory.entries.firstOrNull { it.name == n } }

    fun setFilter(category: AppCategory?) {
        filterName = category?.name
        selected = category?.let { SunburstKey.Category(it) }
    }

    fun select(key: SunburstKey?) {
        selected = key
        when (key) {
            is SunburstKey.Category -> filterName = key.category.name
            is SunburstKey.Others -> filterName = key.category.name
            null -> filterName = null
            // Keep the highlighted app visible in the list.
            is SunburstKey.App -> if (filterName != null) filterName = key.category.name
        }
    }
}

/** Remembered per screen (and per day, through [key]), across rotation and process death. */
@Composable
fun rememberDayUsageState(key: Any? = Unit): DayUsageState {
    val filter = rememberSaveable(key) { mutableStateOf<String?>(null) }
    val expanded = rememberSaveable(key) { mutableStateOf(false) }
    return remember(filter, expanded) { DayUsageState(filter, expanded) }
}

/**
 * The day's usage, Digital Wellbeing style: a sunburst (categories inside, apps outside) with the distracting share,
 * then every app used that day with its time and opens. Emits lazy items so a long app list stays cheap.
 */
fun LazyListScope.dayUsageItems(
    breakdown: DayBreakdown,
    state: DayUsageState,
    onOpenApp: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
    emptyText: String = "No app time yet today.",
) {
    item("usage-header") {
        SectionHeader(
            "Where your time went",
            modifier = modifier,
            supporting = if (breakdown.isEmpty) null else "${formatDurationShort(breakdown.totalMs)} across ${breakdown.apps.size} ${if (breakdown.apps.size == 1) "app" else "apps"}",
            info = Info(
                "Categories",
                "The inner ring is your categories, the outer ring the apps inside each. Tap an arc to see it, or the " +
                    "middle to clear.\n\nDistracting apps count toward your budget. Neutral apps (messaging, the browser) are " +
                    "tracked normally. Utility apps (maps, banking, 2FA) are tracked separately. Excluded apps (the " +
                    "launcher, system UI) and Lagrange itself are left out.\n\nChanging an app's category re-colours its whole history.",
            ),
        )
    }
    if (breakdown.isEmpty) {
        item("usage-empty") {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    item("usage-chart") { UsagePanel(breakdown, state) }

    val filter = state.filter
    val list = if (filter == null) breakdown.apps else breakdown.apps.filter { it.category == filter }
    val shown = if (state.appsExpanded) list else list.take(APPS_PREVIEW)
    item("usage-apps-header") {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SectionHeader("Apps", supporting = "${list.size} used" + (filter?.let { " · ${it.label.lowercase()}" } ?: ""), topPadding = Spacing.l)
            // A filter whose apps have all moved category (or a lone category) keeps its chips, so "All" is always reachable.
            val options = listOf<AppCategory?>(null) + (breakdown.categories.map { it.category } + listOfNotNull(filter)).distinct()
            if (options.size > 2 || filter != null) Choice(options, filter, state::setFilter, { it?.label ?: "All" }, forceChips = true)
        }
    }
    val top = list.firstOrNull()?.totalMs?.coerceAtLeast(1) ?: 1
    items(shown, key = { "usage-app-${it.pkgId}" }) { app -> AppUsageRow(app, top, onOpenApp) }
    if (list.size > APPS_PREVIEW) {
        item("usage-apps-more") {
            TextButton(onClick = { state.appsExpanded = !state.appsExpanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.appsExpanded) "Show fewer" else "Show all ${list.size} apps")
            }
        }
    }
}

@Composable
private fun AppUsageRow(app: AppUsage, top: Long, onOpenApp: ((Long) -> Unit)?) {
    val color = categoryColor(app.category)
    val click = onOpenApp?.let { open -> Modifier.clickable(onClickLabel = "Open ${app.name}") { open(app.pkgId) } } ?: Modifier
    BarRow(
        label = app.name,
        value = formatDurationShort(app.totalMs),
        fraction = app.totalMs.toFloat() / top,
        color = color,
        caption = "${app.category.label} · ${if (app.opens == 1) "1 open" else "${app.opens} opens"}",
        leading = { AppIcon(app.packageName, app.name, color) },
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .then(click)
            .padding(horizontal = Spacing.xs),
    )
}

/** The sunburst with its legend: one row per category, with its time and share of the day. */
@Composable
private fun UsagePanel(b: DayBreakdown, state: DayUsageState) {
    Panel(spacing = Spacing.l) {
        UsageSunburst(b, state.selected, state::select, Modifier.align(Alignment.CenterHorizontally))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            b.categories.forEach { slice ->
                val active = state.filter == slice.category
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClickLabel = "Show ${slice.category.label.lowercase()} apps") {
                            state.setFilter(if (active) null else slice.category)
                        }
                        .padding(vertical = Spacing.xs, horizontal = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Dot(categoryColor(slice.category), size = 10.dp)
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        slice.category.label,
                        style = if (active) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatDurationShort(slice.totalMs), style = NumberStyles.inline)
                    Text(
                        "${(b.share(slice.category) * 100).roundToInt()}%",
                        style = NumberStyles.inline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

/**
 * Two rings: categories inside, the apps inside each category outside, each app nested under its category. The
 * middle shows the day's total and distracting share, or whatever arc was tapped. Tapping the middle clears it.
 */
@Composable
fun UsageSunburst(
    b: DayBreakdown,
    selected: SunburstKey?,
    onSelect: (SunburstKey?) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
) {
    val arcs = remember(b) { SunburstLayout.of(b) }
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val colors = DayBreakdown.COUNTED.associateWith { categoryColor(it) }
    val reduced = Lagrange.reducedMotion
    // Revealed once; live updates (Today's numbers move every minute) redraw in place.
    val sweep = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) sweep.animateTo(1f, Motion.spatialSlow()) }
    val currentArcs by rememberUpdatedState(arcs)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val picked = selected?.let { k -> arcs.firstOrNull { it.key == k } }

    Box(
        modifier
            .size(size)
            .semantics { contentDescription = describe(b) }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val g = RingGeometry.of(this.size.width.toFloat(), this.size.height.toFloat())
                    val dx = p.x - g.cx
                    val dy = p.y - g.cy
                    val dist = sqrt(dx * dx + dy * dy)
                    val ring = when {
                        dist >= g.innerFrom && dist <= g.innerTo -> SunburstLayout.INNER
                        dist >= g.outerFrom && dist <= g.outerTo -> SunburstLayout.OUTER
                        else -> null
                    }
                    if (dist < g.innerFrom) return@detectTapGestures currentOnSelect(null)
                    // Angle from twelve o'clock, clockwise, as a fraction of the circle.
                    val fraction = (atan2(dx.toDouble(), -dy.toDouble()) / (2 * Math.PI) + 1.0) % 1.0
                    val hit = SunburstLayout.hit(currentArcs, fraction, ring)
                    currentOnSelect(if (hit == null || hit.key == currentSelected) null else hit.key)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val g = RingGeometry.of(this.size.width, this.size.height)
            val reveal = sweep.value
            val gapDeg = 0.8f
            for (arc in arcs) {
                val base = colors[arc.category] ?: Color.Gray
                val shade = when {
                    arc.ring == SunburstLayout.INNER -> base
                    arc.key is SunburstKey.Others -> lerp(base, surface, 0.62f)
                    else -> lerp(base, surface, (0.14f * (arc.rank + 1)).coerceAtMost(0.56f))
                }
                val dim = picked != null && !related(arc, picked)
                val color = if (dim) shade.copy(alpha = 0.28f) else shade
                val (from, to) = if (arc.ring == SunburstLayout.INNER) g.innerFrom to g.innerTo else g.outerFrom to g.outerTo
                val thickness = to - from
                val mid = (from + to) / 2
                val start = (-90.0 + arc.start * 360.0 * reveal).toFloat()
                val sweepDeg = (arc.sweep * 360.0 * reveal).toFloat()
                val drawn = if (sweepDeg > gapDeg * 2) sweepDeg - gapDeg else sweepDeg.coerceAtLeast(0.2f)
                drawArc(
                    color = color,
                    startAngle = start + (sweepDeg - drawn) / 2,
                    sweepAngle = drawn,
                    useCenter = false,
                    topLeft = Offset(g.cx - mid, g.cy - mid),
                    size = Size(mid * 2, mid * 2),
                    style = Stroke(thickness),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(size * 0.4f)) {
            if (picked == null) {
                Text(formatDurationShort(b.totalMs), style = NumberStyles.stat, maxLines = 1)
                Text("screen time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (b.distractingMs > 0) {
                    Text(
                        "${(b.share(AppCategory.DISTRACTING) * 100).roundToInt()}% distracting",
                        style = MaterialTheme.typography.labelMedium,
                        color = categoryColor(AppCategory.DISTRACTING),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                val title = if (picked.ring == SunburstLayout.INNER) picked.category.label else picked.label
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(formatDurationShort(picked.totalMs), style = NumberStyles.stat, maxLines = 1)
                Text(
                    "${(picked.sweep * 100).roundToInt()}% of the day",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** An arc stays lit when it is the picked one, or its category (or the picked category's apps). */
private fun related(arc: SunburstArc, picked: SunburstArc): Boolean = when {
    arc.key == picked.key -> true
    picked.ring == SunburstLayout.INNER -> arc.category == picked.category
    else -> arc.ring == SunburstLayout.INNER && arc.category == picked.category
}

private fun describe(b: DayBreakdown): String =
    "Screen time ${formatDurationShort(b.totalMs)}: " + b.categories.joinToString("; ") { c ->
        "${c.category.label} ${formatDurationShort(c.totalMs)}, ${(b.share(c.category) * 100).roundToInt()} percent"
    }

/** Ring radii shared by drawing and hit testing, so a tap lands on what is drawn. */
private data class RingGeometry(val cx: Float, val cy: Float, val innerFrom: Float, val innerTo: Float, val outerFrom: Float, val outerTo: Float) {
    companion object {
        fun of(w: Float, h: Float): RingGeometry {
            val r = minOf(w, h) / 2f
            return RingGeometry(w / 2f, h / 2f, r * 0.50f, r * 0.72f, r * 0.75f, r * 0.98f)
        }
    }
}
