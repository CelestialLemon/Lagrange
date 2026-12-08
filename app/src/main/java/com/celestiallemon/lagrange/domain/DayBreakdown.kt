package com.celestiallemon.lagrange.domain

import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.data.db.DailyAppRollupEntity
import com.celestiallemon.lagrange.data.db.PackageEntity

/** One app's time on one day, with what the user has said about it. */
data class AppUsage(
    val pkgId: Long,
    val name: String,
    val packageName: String?,
    val category: AppCategory,
    val totalMs: Long,
    val opens: Int,
)

/** One category's share of a day, with its apps busiest first. */
data class CategorySlice(val category: AppCategory, val totalMs: Long, val apps: List<AppUsage>)

/**
 * Where a day's screen time went: every counted app, grouped by category. Excluded apps (launcher, system UI) and
 * Lagrange itself are left out, as they are of active time, so [totalMs] is the day's active time as the apps saw it.
 */
data class DayBreakdown(val totalMs: Long, val categories: List<CategorySlice>, val apps: List<AppUsage>) {
    val distractingMs: Long get() = msOf(AppCategory.DISTRACTING)

    fun msOf(category: AppCategory): Long = categories.firstOrNull { it.category == category }?.totalMs ?: 0L

    /** [category]'s share of the day, 0 when nothing was used. */
    fun share(category: AppCategory): Double = if (totalMs <= 0) 0.0 else msOf(category).toDouble() / totalMs

    val isEmpty: Boolean get() = totalMs <= 0

    companion object {
        /** The categories a breakdown shows, in the order rings and legends draw them. */
        val COUNTED = listOf(AppCategory.DISTRACTING, AppCategory.NEUTRAL, AppCategory.UTILITY)

        val EMPTY = DayBreakdown(0, emptyList(), emptyList())

        fun of(rows: List<DailyAppRollupEntity>, packages: Map<Long, PackageEntity>): DayBreakdown {
            val apps = rows.asSequence()
                .filter { it.totalMs > 0 }
                .map { r ->
                    val pkg = packages[r.pkgId]
                    AppUsage(
                        pkgId = r.pkgId,
                        name = pkg?.displayName?.ifBlank { null } ?: pkg?.packageName ?: "Unknown app",
                        packageName = pkg?.packageName,
                        category = categoryOf(pkg),
                        totalMs = r.totalMs,
                        opens = r.openCount,
                    )
                }
                .filter { it.category in COUNTED }
                .sortedWith(compareByDescending<AppUsage> { it.totalMs }.thenBy { it.name.lowercase() })
                .toList()
            val categories = COUNTED.mapNotNull { c ->
                val inCategory = apps.filter { it.category == c }
                if (inCategory.isEmpty()) null else CategorySlice(c, inCategory.sumOf { it.totalMs }, inCategory)
            }
            return DayBreakdown(apps.sumOf { it.totalMs }, categories, apps)
        }

        /** A package's category; unknown or missing ones count as neutral. */
        fun categoryOf(pkg: PackageEntity?): AppCategory =
            pkg?.category?.let { c -> AppCategory.entries.firstOrNull { it.name == c } } ?: AppCategory.NEUTRAL
    }
}

/** What one arc of the usage sunburst stands for. */
sealed interface SunburstKey {
    data class Category(val category: AppCategory) : SunburstKey

    data class App(val pkgId: Long, val category: AppCategory) : SunburstKey

    /** The smaller apps of a category, folded into one arc so the ring stays legible. */
    data class Others(val category: AppCategory) : SunburstKey
}

/** One arc: [start] and [sweep] are fractions of the full circle, starting at twelve o'clock and running clockwise. */
data class SunburstArc(
    val key: SunburstKey,
    val ring: Int,
    val category: AppCategory,
    val start: Double,
    val sweep: Double,
    val totalMs: Long,
    val label: String,
    /** 0 for the category itself or its biggest app; larger for smaller apps, so shades can step lighter. */
    val rank: Int,
)

/**
 * The geometry of a two-ring sunburst: categories inside, their apps outside, each app arc nested inside its
 * category's. Apps too small to read (under [minAppFraction] of the day, or past [maxAppsPerCategory]) are folded into
 * one "others" arc per category. Pure arithmetic, so it is tested on the JVM.
 */
object SunburstLayout {
    const val INNER = 0
    const val OUTER = 1

    fun of(b: DayBreakdown, maxAppsPerCategory: Int = 6, minAppFraction: Double = 0.015): List<SunburstArc> {
        if (b.totalMs <= 0) return emptyList()
        val total = b.totalMs.toDouble()
        val arcs = ArrayList<SunburstArc>()
        var cursor = 0.0
        for (slice in b.categories) {
            val sweep = slice.totalMs / total
            arcs += SunburstArc(SunburstKey.Category(slice.category), INNER, slice.category, cursor, sweep, slice.totalMs, slice.category.name, 0)
            var inner = cursor
            val shown = slice.apps.take(maxAppsPerCategory).filter { it.totalMs / total >= minAppFraction }
            shown.forEachIndexed { i, app ->
                val s = app.totalMs / total
                arcs += SunburstArc(SunburstKey.App(app.pkgId, slice.category), OUTER, slice.category, inner, s, app.totalMs, app.name, i)
                inner += s
            }
            val rest = slice.apps.drop(shown.size)
            val restMs = rest.sumOf { it.totalMs }
            if (restMs > 0) {
                val label = if (rest.size == 1) rest.single().name else "${rest.size} more"
                arcs += SunburstArc(SunburstKey.Others(slice.category), OUTER, slice.category, inner, restMs / total, restMs, label, shown.size)
            }
            cursor += sweep
        }
        return arcs
    }

    /**
     * The arc under a point, given its angle as a fraction of the circle from twelve o'clock clockwise, and which
     * ring it fell in (null outside both rings).
     */
    fun hit(arcs: List<SunburstArc>, fraction: Double, ring: Int?): SunburstArc? {
        if (ring == null) return null
        val f = ((fraction % 1.0) + 1.0) % 1.0
        return arcs.firstOrNull { it.ring == ring && f >= it.start && f < it.start + it.sweep }
    }
}
