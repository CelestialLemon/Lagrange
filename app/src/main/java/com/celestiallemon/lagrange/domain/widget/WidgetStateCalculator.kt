package com.celestiallemon.lagrange.domain.widget

import com.celestiallemon.lagrange.data.db.DayCoverage
import com.celestiallemon.lagrange.data.db.DayStatus
import com.celestiallemon.lagrange.domain.digest.DigestComposer

/** What the home-screen widget needs to know, gathered by the app (all wall-clock times are epoch ms). */
data class WidgetInput(
    val nowMs: Long,
    val hasUsageAccess: Boolean,
    /** Today's rollup exists (the first harvest and rebuild have landed). */
    val hasRollup: Boolean,
    val distractingMs: Long = 0,
    val budgetMs: Long = 0,
    val dayCoverage: DayCoverage? = null,
    val dayStatus: DayStatus? = null,
    /** Start of the latest unlocked episode, if it was still in progress at the last rebuild. */
    val inProgressStartMs: Long? = null,
    /** End of the latest finished unlocked episode today. */
    val lastEndedMs: Long? = null,
    val longestFocusGapMs: Long = 0,
    val lastHarvestAtMs: Long? = null,
    /**
     * How far the derived numbers shown (rollup, sessions) actually reach; null when nothing was derived. A harvest
     * that landed without a rebuild doesn't move it, so it is what freshness is judged by.
     */
    val dataThroughMs: Long? = null,
)

enum class WidgetStatus { ON_TRACK, NEAR_BUDGET, OVER_BUDGET, GRANT_ACCESS, COVERAGE_GAP, WAITING }



/** Everything the widget draws, as text and one progress fraction; no Android types, so it is unit-testable. */
data class WidgetState(
    val status: WidgetStatus,
    val statusLabel: String,
    /** Big number, e.g. "42m" or "≥ 42m" when collection had a gap. */
    val usedText: String,
    /** "of 1h budget" */
    val budgetText: String,
    /** 0..1, clamped; the bar is full once over budget. */
    val progress: Float,
    val streakLabel: String,
    val streakText: String,
    val longestText: String,
    /** When the state goes stale on its own (the data becoming stale); the refresher re-renders then. */
    val nextChangeAtMs: Long? = null,
) {
    companion object {
        val LOADING = WidgetState(
            status = WidgetStatus.WAITING,
            statusLabel = "Starting up",
            usedText = "—",
            budgetText = "",
            progress = 0f,
            streakLabel = "Phone-free",
            streakText = "—",
            longestText = "—",
        )
    }
}

/**
 * Maps today's numbers to the widget. The widget can't tick (it is redrawn on rollups and state changes, not every
 * minute), so time-relative facts are shown as clock times ("since 14:05", "until 15:42") that stay true between
 * redraws, and coverage problems are named instead of rendering a confident 0m.
 */
object WidgetStateCalculator {
    /** "Near budget" from this share of the budget onward. */
    const val NEAR_BUDGET_RATIO = 0.8
    /** No harvest for this long is a coverage gap (the same 48 h as the coverage alert and the Today banner). */
    private const val STALE_HARVEST_MS = 48 * 60 * 60_000L

    /**
     * Harvests run hourly; past this, today's tail is unobserved: totals become "≥", no "On track" verdict, and the
     * live phone-free stretch is withheld (a pickup since the last harvest would be invisible).
     */
    const val STALE_TAIL_MS = 2 * 60 * 60_000L

    fun compute(input: WidgetInput, clock: (Long) -> String): WidgetState {
        val dataThrough = input.dataThroughMs
        val tailStale = dataThrough == null || input.nowMs - dataThrough > STALE_TAIL_MS
        val nextChange = listOfNotNull(
            // Redraw when the data goes stale, so "On track" can't outlive the last rebuild unnoticed.
            dataThrough?.let { it + STALE_TAIL_MS + 1 }?.takeIf { it > input.nowMs },
        ).minOrNull()
        // Unknown coverage or status on an existing rollup (a newer writer) is never presented as a whole day.
        val dayGap = input.dayCoverage == DayCoverage.PARTIAL_HARVEST || input.dayStatus == DayStatus.UNCERTAIN_COVERAGE ||
            (input.hasRollup && (input.dayCoverage == null || input.dayStatus == null))
        val (streakLabel, streakText) = if (tailStale || dayGap) "Phone-free" to "—" else streak(input, clock)
        // A stretch measured across a collection gap could hide pickups, so a gap day shows no "longest".
        val longest = if (input.hasRollup && !dayGap && input.longestFocusGapMs > 0) DigestComposer.duration(input.longestFocusGapMs) else "—"
        val budget = input.budgetMs.coerceAtLeast(0)
        val budgetText = if (budget > 0) "of ${DigestComposer.duration(budget)} budget" else "no budget set"

        if (!input.hasUsageAccess) {
            return WidgetState(WidgetStatus.GRANT_ACCESS, "Grant access", "—", "Usage Access is off", 0f, streakLabel, "—", "—", nextChange)
        }
        val harvestStale = input.lastHarvestAtMs != null && input.nowMs - input.lastHarvestAtMs > STALE_HARVEST_MS
        if (!input.hasRollup) {
            val status = if (harvestStale) WidgetStatus.COVERAGE_GAP else WidgetStatus.WAITING
            val label = if (harvestStale) "Coverage gap" else "Waiting for data"
            return WidgetState(status, label, "—", budgetText, 0f, streakLabel, "—", "—", nextChange)
        }
        val gap = harvestStale || dayGap || tailStale
        val used = input.distractingMs.coerceAtLeast(0)
        val ratio = if (budget > 0) used.toDouble() / budget else 0.0
        val status = when {
            // Over is over even with a gap: the recorded part alone already passed the budget.
            budget > 0 && used > budget -> WidgetStatus.OVER_BUDGET
            gap -> WidgetStatus.COVERAGE_GAP
            budget > 0 && ratio >= NEAR_BUDGET_RATIO -> WidgetStatus.NEAR_BUDGET
            else -> WidgetStatus.ON_TRACK
        }
        val label = when (status) {
            WidgetStatus.OVER_BUDGET -> "Over by ${DigestComposer.duration(used - budget)}"
            WidgetStatus.COVERAGE_GAP -> when {
                harvestStale || dayGap || dataThrough == null -> "Coverage gap"
                else -> "As of ${clock(dataThrough)}"
            }
            WidgetStatus.NEAR_BUDGET -> if (used >= budget) "At budget" else "Near budget · ${DigestComposer.duration(budget - used)} left"
            else -> if (budget > 0) "On track · ${DigestComposer.duration(budget - used)} left" else "On track"
        }
        val usedText = (if (gap) "≥ " else "") + DigestComposer.duration(used)
        return WidgetState(
            status = status,
            statusLabel = label,
            usedText = usedText,
            budgetText = budgetText,
            progress = ratio.coerceIn(0.0, 1.0).toFloat(),
            streakLabel = streakLabel,
            streakText = streakText,
            longestText = longest,
            nextChangeAtMs = nextChange,
        )
    }

    /**
     * The honest "current" stretch: while an episode is in progress it is the phone-free gap that ended with this
     * pickup; otherwise the phone has been down since the last episode ended (shown as a clock time).
     */
    private fun streak(input: WidgetInput, clock: (Long) -> String): Pair<String, String> {
        val inProgress = input.inProgressStartMs
        val ended = input.lastEndedMs
        return when {
            !input.hasRollup -> "Phone-free" to "—"
            inProgress != null && ended != null && inProgress > ended -> "Before this pickup" to DigestComposer.duration(inProgress - ended)
            inProgress == null && ended != null -> "Phone-free since" to clock(ended)
            else -> "Phone-free" to "—"
        }
    }

}
