package com.opmax.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    @Test fun aColonSplitsTheTitleFromItsLine() =
        assertEquals("New widgets" to "In your theme.", headline("New widgets: In your theme."))

    @Test fun withoutAColonItIsOnlyATitle() = assertEquals("Faster" to null, headline("Faster"))

    @Test fun theNewestReleaseIsShortEnoughToReadAtAGlance() {
        val newest = AppChangelog.releases.first()
        assertEquals(AppChangelog.CURRENT_VERSION, newest.version)
        assertTrue("more than 7 things", newest.items.size <= 7)
        newest.items.map(::headline).forEach { (title, detail) ->
            assertTrue("no line under $title", detail != null)
            assertTrue("$title is too long", title.length <= 30 && detail!!.length <= 80)
        }
    }
}
