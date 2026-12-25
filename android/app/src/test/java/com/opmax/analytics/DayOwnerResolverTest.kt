package com.opmax.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure day-owner resolution contract — mirrors the Swift DayOwnerResolverTests in
 * Packages/StrandAnalytics. No Room/Android: [DayOwnerResolver] is a pure function.
 */
class DayOwnerResolverTest {

    @Test
    fun activeStrapWinsSharedDay() {
        // Both the active strap (priority 0) and an import (priority 2) have data → the strap owns it.
        val candidates = listOf(
            DayOwnerResolver.Candidate("my-whoop", priority = 0, hasData = true),
            DayOwnerResolver.Candidate("oura", priority = 2, hasData = true),
        )
        assertEquals(
            "my-whoop",
            DayOwnerResolver.resolve("2026-06-15", lockedOwner = null, candidates = candidates),
        )
    }

    @Test
    fun importFillsGap() {
        // The strap has no data for the day → the import (the only candidate with data) owns it.
        val candidates = listOf(
            DayOwnerResolver.Candidate("my-whoop", priority = 0, hasData = false),
            DayOwnerResolver.Candidate("oura", priority = 2, hasData = true),
        )
        assertEquals(
            "oura",
            DayOwnerResolver.resolve("2026-06-15", lockedOwner = null, candidates = candidates),
        )
    }

    @Test
    fun lockedWins() {
        // A locked owner overrides priority/data — even though only the import has data, the locked
        // "my-whoop" wins.
        val candidates = listOf(
            DayOwnerResolver.Candidate("my-whoop", priority = 0, hasData = false),
            DayOwnerResolver.Candidate("oura", priority = 2, hasData = true),
        )
        assertEquals(
            "my-whoop",
            DayOwnerResolver.resolve("2026-06-15", lockedOwner = "my-whoop", candidates = candidates),
        )
    }

    @Test
    fun noDataNull() {
        // No candidate has data and there is no lock → no owner.
        val candidates = listOf(
            DayOwnerResolver.Candidate("my-whoop", priority = 0, hasData = false),
        )
        assertNull(DayOwnerResolver.resolve("2026-06-15", lockedOwner = null, candidates = candidates))
    }

    /** #2880. Swift `DayOwnerResolverTests.testSameStrapOwnerMostHrRowsWins` pins the same cases. */
    @Test
    fun sameStrapOwnerMostHrRowsWins() {
        fun owner(active: Int, siblings: List<Pair<String, Int>>) =
            DayOwnerResolver.sameStrapOwner("whoop-new", active, siblings)
        assertEquals("my-whoop", owner(234, listOf("my-whoop" to 13_274))) // the #2880 night
        assertEquals("whoop-new", owner(5_000, listOf("my-whoop" to 300)))
        assertEquals("whoop-new", owner(100, listOf("my-whoop" to 100)))   // tie keeps the active strap
        assertEquals("a", owner(10, listOf("a" to 50, "b" to 50)))         // then the earlier sibling
        assertEquals("whoop-new", owner(0, emptyList()))
    }

    /** Removed and added again at 18:00 Monday, slept, opened at 07:00 on Tuesday, worn all along. */
    @Test
    fun theNightAfterReAddingAStrapIsComparedOnThatNightOnly() {
        val h = 3_600L
        val tuesday = 1_798_000_000L / 86_400 * 86_400
        val readded = tuesday - 6 * h
        val now = tuesday + 7 * h
        val night = IntelligenceEngine.sameStrapNight(tuesday, now)
        fun rows(from: Long, to: Long) = (minOf(to, night.last) - maxOf(from, night.first)).coerceAtLeast(0).toInt()
        assertEquals("whoop-new", DayOwnerResolver.sameStrapOwner(
            "whoop-new", rows(readded, now), listOf("my-whoop" to rows(tuesday - 72 * h, readded)),
        ))
        assertEquals(tuesday + 12 * h, IntelligenceEngine.sameStrapNight(tuesday, tuesday + 24 * h).last)
    }
}
