package com.opmax.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Metric cards used to run under the footer and off the bottom of the only page. */
class TrendsReportPagesTest {

    private fun pages(cards: Int, firstTop: Float) =
        TrendsReportFormat.cardsPerPage(cards, firstTop, top = 28f, bottom = 738f, height = 96f, gap = 10f)

    @Test
    fun aFullReportTakesTwoPages() = assertEquals(listOf(3, 6), pages(9, firstTop = 402f))

    @Test
    fun aShortReportStaysOnOnePage() = assertEquals(listOf(2), pages(2, firstTop = 250f))

    @Test
    fun aFirstPageWithNoRoomPassesEverythingOn() = assertEquals(listOf(0, 6, 1), pages(7, firstTop = 700f))

    @Test
    fun noCardIsLostAndNoneRunsPastTheEnd() {
        for (cards in 0..20) for (start in 28..740 step 7) {
            val perPage = pages(cards, start.toFloat())
            assertEquals(cards, perPage.sum())
            perPage.forEachIndexed { i, n ->
                val top = if (i == 0) start.toFloat() else 28f
                assertTrue(n == 0 || top + n * 96f + (n - 1) * 10f <= 738f)
            }
        }
    }
}
