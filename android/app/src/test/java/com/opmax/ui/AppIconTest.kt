package com.opmax.ui

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class AppIconTest {
    private val app = RuntimeEnvironment.getApplication()
    private val pm = app.packageManager

    @Before fun fresh_install() {
        OpmaxPrefs.of(app).edit().clear().commit()
        LookStore.load(app)
        AppearancePrefs.load(app)
        AppIconStore.load(app)
    }

    private fun state(icon: AppIcon) = pm.getComponentEnabledSetting(ComponentName(app, icon.alias))

    /** What the phone would show, counting the one the manifest switches on. */
    private fun showing() = AppIcon.entries.filter {
        state(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state(it) == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && it == AppIcon.GREEN)
    }

    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/$path")).documentElement

    private fun Element.all(tag: String) =
        getElementsByTagName(tag).let { n -> (0 until n.length).map { n.item(it) as Element } }

    @Test fun a_new_install_shows_the_green_hill() {
        AppIconStore.apply(app)
        assertEquals(listOf(AppIcon.GREEN), showing())
    }

    @Test fun the_icon_follows_the_theme() {
        LookStore.set(app, Look.PLUM)
        AppIconStore.apply(app)
        assertEquals(listOf(AppIcon.PLUM), showing())
        AppearancePrefs.set(app, AppearanceMode.DARK)
        AppIconStore.apply(app)
        assertEquals(listOf(AppIcon.PLUM_DARK), showing())
    }

    @Test fun black_and_gold_is_black_unless_set_to_light() {
        assertEquals(AppIcon.GOLD_DARK, AppIcon.matching(Look.GOLD, AppearanceMode.SYSTEM))
        assertEquals(AppIcon.GOLD, AppIcon.matching(Look.GOLD, AppearanceMode.LIGHT))
    }

    @Test fun a_picked_icon_stays_when_the_theme_changes() {
        AppIconStore.set(app, AppIcon.BLUE_DARK)
        LookStore.set(app, Look.PLUM)
        AppIconStore.load(app)
        AppIconStore.apply(app)
        assertEquals(listOf(AppIcon.BLUE_DARK), showing())
        AppIconStore.set(app, null)
        AppIconStore.load(app)
        AppIconStore.apply(app)
        assertEquals(listOf(AppIcon.PLUM), showing())
    }

    @Test fun every_switch_leaves_exactly_one_icon() {
        for (from in AppIcon.entries) for (to in AppIcon.entries) {
            AppIconStore.set(app, from)
            AppIconStore.apply(app)
            AppIconStore.set(app, to)
            AppIconStore.apply(app)
            assertEquals("$from to $to", listOf(to), showing())
        }
    }

    @Test fun the_old_navy_icon_becomes_blue_until_changed() {
        OpmaxPrefs.of(app).edit().putBoolean("noop.appIconNavy", true).commit()
        AppIconStore.load(app)
        assertEquals(AppIcon.BLUE, AppIconStore.picked)
        AppIconStore.set(app, null)
        AppIconStore.load(app)
        assertNull(AppIconStore.picked)
    }

    @Test fun the_manifest_has_every_icon_and_starts_with_only_green() {
        val icons = xml("AndroidManifest.xml").all("activity-alias")
            .filter { it.getAttribute("android:name").startsWith("com.opmax.Icon") }
        assertEquals(AppIcon.entries.map { it.alias }.toSet(), icons.map { it.getAttribute("android:name") }.toSet())
        assertEquals(
            listOf(AppIcon.GREEN.alias),
            icons.filter { it.getAttribute("android:enabled") == "true" }.map { it.getAttribute("android:name") },
        )
        icons.forEach { alias ->
            val icon = AppIcon.entries.first { it.alias == alias.getAttribute("android:name") }
            val file = if (icon == AppIcon.GREEN) "ic_launcher" else "ic_launcher_${icon.storageValue}"
            assertEquals("@mipmap/$file", alias.getAttribute("android:icon"))
            val layer = xml("res/mipmap-anydpi-v26/$file.xml").all("foreground").single()
            assertEquals("@drawable/ic_hill_${icon.storageValue}", layer.getAttribute("android:drawable"))
        }
    }

    @Test fun the_icons_wear_their_themes_colours() {
        val skies = xml("res/values/ic_hill_colors.xml").all("color").associate { it.getAttribute("name") to it.textContent }
        for (icon in AppIcon.entries) {
            val (sun, hill) = xml("res/drawable/ic_hill_${icon.storageValue}.xml").all("path").map { it.getAttribute("android:fillColor") }
            val theme = icon.look.colors(icon.dark)
            assertEquals("$icon sun", hex(theme.sun), sun)
            // Black and gold gets a gold hill: grey on black hardly shows at icon size.
            if (icon != AppIcon.GOLD_DARK) assertEquals("$icon hill", hex(theme.hill), hill)
            if (!icon.dark) assertEquals("$icon sky", hex(theme.skyGood), skies["ic_hill_sky_${icon.storageValue}"])
        }
    }

    @Test fun notifications_open_the_screen_and_not_an_icon_that_may_be_gone() {
        val target = appLaunchIntent(app).component!!.className
        assertEquals(MainActivity::class.java.name, target)
        assertTrue(AppIcon.entries.none { it.alias == target })
    }

    private fun hex(c: androidx.compose.ui.graphics.Color) =
        "#%02X%02X%02X".format((c.red * 255 + .5f).toInt(), (c.green * 255 + .5f).toInt(), (c.blue * 255 + .5f).toInt())
}
