package com.celestiallemon.lagrange.domain

import com.celestiallemon.lagrange.data.db.AppCategory
import com.celestiallemon.lagrange.data.db.DailyAppRollupEntity
import com.celestiallemon.lagrange.data.db.PackageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayBreakdownTest {
    private val min = 60_000L

    private fun pkg(id: Long, name: String, cat: AppCategory) =
        PackageEntity(id = id, packageName = "pkg.$name", displayName = name, category = cat.name, updatedAtMs = 0)

    private fun row(id: Long, minutes: Long, opens: Int = 1) = DailyAppRollupEntity("2026-12-05", id, minutes * min, opens, 0, 1, 0)

    private val packages = listOf(
        pkg(1, "Reddit", AppCategory.DISTRACTING),
        pkg(2, "YouTube", AppCategory.DISTRACTING),
        pkg(3, "Signal", AppCategory.NEUTRAL),
        pkg(4, "Maps", AppCategory.UTILITY),
        pkg(5, "Launcher", AppCategory.EXCLUDED),
        pkg(6, "Lagrange", AppCategory.SELF_APP),
    ).associateBy { it.id }

    @Test
    fun `groups counted apps by category, busiest first, leaving out excluded apps and Lagrange`() {
        val b = DayBreakdown.of(
            listOf(row(1, 30), row(2, 50), row(3, 20), row(4, 10), row(5, 40), row(6, 5), row(3, 0)),
            packages,
        )
        assertEquals(110 * min, b.totalMs)
        assertEquals(listOf("YouTube", "Reddit", "Signal", "Maps"), b.apps.map { it.name })
        assertEquals(listOf(AppCategory.DISTRACTING, AppCategory.NEUTRAL, AppCategory.UTILITY), b.categories.map { it.category })
        assertEquals(80 * min, b.distractingMs)
        assertEquals(80.0 / 110.0, b.share(AppCategory.DISTRACTING), 1e-9)
        assertEquals(0.0, b.share(AppCategory.EXCLUDED), 0.0)
    }

    @Test
    fun `unknown packages count as neutral and an empty day has no share`() {
        val b = DayBreakdown.of(listOf(row(99, 12)), packages)
        assertEquals(AppCategory.NEUTRAL, b.apps.single().category)
        assertEquals("Unknown app", b.apps.single().name)
        assertEquals(0.0, DayBreakdown.EMPTY.share(AppCategory.DISTRACTING), 0.0)
        assertTrue(DayBreakdown.EMPTY.isEmpty)
    }

    @Test
    fun `sunburst nests each app arc inside its category and folds small apps into one arc`() {
        val pk = (1L..9L).associateWith { pkg(it, "D$it", AppCategory.DISTRACTING) } + (10L to pkg(10, "N", AppCategory.NEUTRAL))
        // Eight distracting apps (40, 35, ... 5 minutes) and one neutral app.
        val rows = (1L..8L).map { row(it, 45 - it * 5) } + row(10, 60)
        val b = DayBreakdown.of(rows, pk)
        val arcs = SunburstLayout.of(b, maxAppsPerCategory = 6)

        val inner = arcs.filter { it.ring == SunburstLayout.INNER }
        assertEquals(1.0, inner.sumOf { it.sweep }, 1e-9)
        assertEquals(0.0, inner.first().start, 0.0)

        val outer = arcs.filter { it.ring == SunburstLayout.OUTER }
        assertEquals(1.0, outer.sumOf { it.sweep }, 1e-9)
        for (cat in inner) {
            val children = outer.filter { it.category == cat.category }
            assertEquals(cat.start, children.first().start, 1e-9)
            assertEquals(cat.sweep, children.sumOf { it.sweep }, 1e-9)
        }
        val others = outer.single { it.key is SunburstKey.Others }
        assertEquals(AppCategory.DISTRACTING, others.category)
        assertEquals("2 more", others.label)
        assertEquals((10 + 5) * min, others.totalMs)
    }

    @Test
    fun `hit testing finds the arc under an angle in the right ring`() {
        val b = DayBreakdown.of(listOf(row(1, 30), row(3, 10)), packages)
        val arcs = SunburstLayout.of(b)
        // Distracting is the first 75% of the circle, Signal the rest.
        assertEquals(SunburstKey.Category(AppCategory.DISTRACTING), SunburstLayout.hit(arcs, 0.10, SunburstLayout.INNER)?.key)
        assertEquals(SunburstKey.App(3, AppCategory.NEUTRAL), SunburstLayout.hit(arcs, 0.90, SunburstLayout.OUTER)?.key)
        assertEquals(SunburstKey.App(3, AppCategory.NEUTRAL), SunburstLayout.hit(arcs, -0.10, SunburstLayout.OUTER)?.key)
        assertNull(SunburstLayout.hit(arcs, 0.5, null))
        assertTrue(SunburstLayout.of(DayBreakdown.EMPTY).isEmpty())
    }
}
