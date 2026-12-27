package com.opmax.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings is a short list. Nothing may be left out of it, and Back must always lead home. */
class SettingsPageTest {
    private val ui = listOf("src/main/java/com/opmax/ui", "app/src/main/java/com/opmax/ui").map(::File).first(File::isDirectory)
    private val list = ui.resolve("SettingsList.kt").readText()
    private val screen = ui.resolve("SettingsScreen.kt").readText()

    @Test
    fun everyPageHasARowThatOpensIt() {
        SettingsPage.entries.forEach { page ->
            val opens = if (page.parent == null) "open(SettingsPage.${page.name})" in list else "page = SettingsPage.${page.name}" in screen
            assertTrue("no row opens $page", opens)
        }
    }

    @Test
    fun everyPageHasSomethingOnIt() {
        SettingsPage.entries.forEach { page ->
            assertEquals("$page", 1, Regex("if \\(page == SettingsPage\\.${page.name}\\) \\{").findAll(screen).count())
        }
    }

    @Test
    fun backAlwaysReachesTheList() {
        SettingsPage.entries.forEach { page ->
            assertTrue("$page", generateSequence(page) { it.parent }.take(4).count() < 4)
        }
    }

    @Test
    fun noCardIsLeftOutsideItsPage() {
        val body = screen.substringAfter("if (page == null) SettingsList")
        // Every card sits after the first page starts and before the dialogs that close the screen.
        assertTrue(body.indexOf("SettingsCard(") > body.indexOf("if (page == SettingsPage."))
        val dialogs = body.indexOf("if (showScoringGuide) {")
        assertTrue(dialogs > 0 && body.lastIndexOf("SettingsCard(") < dialogs)
    }
}
