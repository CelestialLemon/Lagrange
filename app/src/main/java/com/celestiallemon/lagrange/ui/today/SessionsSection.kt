package com.celestiallemon.lagrange.ui.today

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.celestiallemon.lagrange.data.db.PackageEntity
import com.celestiallemon.lagrange.ui.EpisodeUi
import com.celestiallemon.lagrange.ui.components.Choice
import com.celestiallemon.lagrange.ui.components.Info
import com.celestiallemon.lagrange.ui.components.InfoButton
import com.celestiallemon.lagrange.ui.components.Panel
import com.celestiallemon.lagrange.ui.formatClock
import com.celestiallemon.lagrange.ui.formatDuration
import com.celestiallemon.lagrange.ui.formatDurationShort
import com.celestiallemon.lagrange.ui.theme.Lagrange
import com.celestiallemon.lagrange.ui.theme.Motion
import com.celestiallemon.lagrange.ui.theme.NumberStyles
import com.celestiallemon.lagrange.ui.theme.Spacing

internal enum class TimelineFilter(val label: String) { ALL("All"), RABBIT("Rabbit holes"), NOTIFIED("From notifications") }

private val SessionsInfo = Info(
    "How sessions are rebuilt",
    "A session runs from unlocking the phone to locking it. Locks shorter than 15 seconds are merged in, " +
        "so a quick screen-off doesn't split one sitting into two.\n\nA glance is the screen coming on " +
        "without an unlock: a lock-screen check. Glances don't count toward active time.\n\nWhat started a " +
        "session is inferred from notification timing and is labelled modestly: \"after an alert\" means one " +
        "arrived in the minute before, not that it caused the pickup.",
)

/**
 * The day's sessions, folded into one summary card until asked for: most visits want the totals, not every
 * pickup. Expanded, it shows the filter and the timeline (newest first) as lazy items.
 */
internal fun LazyListScope.sessionItems(
    episodes: List<EpisodeUi>,
    packages: Map<Long, PackageEntity>,
    expanded: Boolean,
    onToggle: () -> Unit,
    filter: TimelineFilter,
    onFilter: (TimelineFilter) -> Unit,
    onOpen: (EpisodeUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unlocked = episodes.filter { !it.session.isGlanceOnly }
    item("sessions-card") {
        SessionsCard(unlocked, episodes.size - unlocked.size, expanded, onToggle, modifier.padding(top = Spacing.l))
    }
    if (!expanded) return
    val visible = timelineRows(episodes, filter)
    item("timeline-filter") { Choice(TimelineFilter.entries, filter, onFilter, { it.label }, forceChips = true) }
    if (visible.isEmpty()) {
        item("timeline-empty") {
            Text(
                if (episodes.isEmpty()) "No sessions this day." else "Nothing matches this filter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Spacing.l),
            )
        }
    }
    items(visible, key = { it.key }) { row ->
        when (row) {
            is TimelineRow.Session -> TimelineSession(row.ep, packages, first = row === visible.first(), onClick = { onOpen(row.ep) })
            is TimelineRow.Glances -> TimelineGlances(row.count)
        }
    }
}

@Composable
private fun SessionsCard(unlocked: List<EpisodeUi>, glances: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, Motion.spatialFast(), label = "chevron")
    val longest = unlocked.maxOfOrNull { it.session.activeDurationMs }
    val rabbit = unlocked.count { it.session.isRabbitHole }
    Panel(modifier, onClick = onToggle, onClickLabel = if (expanded) "Hide sessions" else "Show sessions", spacing = Spacing.xs) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sessions", style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(
                        "${unlocked.size} ${if (unlocked.size == 1) "session" else "sessions"}",
                        "$glances ${if (glances == 1) "glance" else "glances"}",
                        longest?.takeIf { it > 0 }?.let { "longest ${formatDurationShort(it)}" },
                        rabbit.takeIf { it > 0 }?.let { "$it ${if (it == 1) "rabbit hole" else "rabbit holes"}" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InfoButton(SessionsInfo)
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(chevron))
        }
    }
}

internal sealed interface TimelineRow {
    val key: String

    data class Session(val ep: EpisodeUi) : TimelineRow {
        override val key get() = "ep-${ep.session.episodeKey}"
    }

    data class Glances(val count: Int, val after: String) : TimelineRow {
        override val key get() = "gl-$after"
    }
}

/**
 * Newest first. Glances are not hidden behind a toggle: in "All" each run of glances between two sessions shows as
 * one quiet line on the rail, so the rhythm of the day stays visible without the noise.
 */
internal fun timelineRows(episodes: List<EpisodeUi>, filter: TimelineFilter): List<TimelineRow> {
    val rows = ArrayList<TimelineRow>()
    var glances = 0
    var lastKey = "start"
    for (ep in episodes) {
        val s = ep.session
        if (s.isGlanceOnly) {
            glances++
            continue
        }
        val keep = when (filter) {
            TimelineFilter.ALL -> true
            TimelineFilter.RABBIT -> s.isRabbitHole
            TimelineFilter.NOTIFIED -> triggerOf(s.triggerEvidence)?.isNotificationLed == true
        }
        if (filter == TimelineFilter.ALL && glances > 0) rows += TimelineRow.Glances(glances, lastKey)
        glances = 0
        if (keep) rows += TimelineRow.Session(ep)
        lastKey = s.episodeKey
    }
    if (filter == TimelineFilter.ALL && glances > 0) rows += TimelineRow.Glances(glances, lastKey)
    return rows.asReversed()
}

private val TimeColumn = 64.dp
private val RailColumn = 24.dp

@Composable
private fun TimelineSession(ep: EpisodeUi, packages: Map<Long, PackageEntity>, first: Boolean, onClick: () -> Unit) {
    val s = ep.session
    val archetype = archetypeOf(s.archetype)
    val c = Lagrange.colors
    val node = when {
        s.isRabbitHole -> c.ember.accent
        s.totalDistractingMs > 0 -> c.category.distracting.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
    }
    Row(Modifier.fillMaxWidth().rail(node, filled = s.isRabbitHole || s.totalDistractingMs > 0, live = ep.isInProgress, first = first, nodeY = Spacing.l + 10.dp)) {
        Column(Modifier.width(TimeColumn).padding(top = Spacing.l)) {
            Text(formatClock(s.startMs), style = NumberStyles.inline, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width(RailColumn))
        Panel(
            modifier = Modifier.weight(1f),
            onClick = onClick,
            onClickLabel = "Open session",
            shape = MaterialTheme.shapes.medium,
            color = if (s.isRabbitHole) c.ember.container.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerLow,
            padding = PaddingValues(Spacing.l),
            spacing = Spacing.xs,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(archetype?.label ?: s.archetype, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    formatDuration(s.activeDurationMs) + if (ep.isInProgress) " · now" else "",
                    style = NumberStyles.inline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val chain = hopChain(ep, packages)
            if (chain.isNotEmpty()) Text(chain, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            SessionTags(ep, Modifier.padding(top = Spacing.xs))
        }
    }
}

@Composable
private fun TimelineGlances(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .rail(MaterialTheme.colorScheme.outlineVariant, filled = true, live = false, first = false, nodeY = 18.dp, small = true),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(TimeColumn + RailColumn))
        Text(
            if (count == 1) "1 glance" else "$count glances",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The vertical line the day hangs on, drawn behind a whole timeline row at the rail column. It extends past the row
 * so rows separated by list spacing join into one continuous line. The live session's node breathes gently
 * (unless motion is reduced).
 */
private fun Modifier.rail(color: Color, filled: Boolean, live: Boolean, first: Boolean, nodeY: Dp, small: Boolean = false): Modifier = composed {
    val line = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val pulse = if (live && !Lagrange.reducedMotion) {
        rememberInfiniteTransition(label = "live").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = Motion.Emphasized), RepeatMode.Reverse), label = "live-pulse").value
    } else {
        0f
    }
    drawBehind {
        val x = (TimeColumn + RailColumn / 2).toPx()
        val y = nodeY.toPx()
        val gap = Spacing.s.toPx()
        drawLine(line, Offset(x, if (first) y else -gap), Offset(x, size.height + gap), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        val r = (if (small) 3.dp else 6.dp).toPx()
        if (live) drawCircle(color.copy(alpha = 0.25f * (1f - pulse)), radius = r * (1.8f + 1.4f * pulse), center = Offset(x, y))
        drawCircle(surface, radius = r + 3.dp.toPx(), center = Offset(x, y))
        if (filled) drawCircle(color, radius = r, center = Offset(x, y)) else drawCircle(color, radius = r - 1.dp.toPx(), center = Offset(x, y), style = Stroke(2.dp.toPx()))
    }
}
