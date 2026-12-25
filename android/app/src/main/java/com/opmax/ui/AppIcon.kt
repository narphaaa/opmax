package com.opmax.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.opmax.R

/**
 * The home-screen icons. Each is an `<activity-alias>` in the manifest, and the one that is switched on
 * is the one Android shows. Alias names can never change: a phone remembers which were on and off by
 * name across updates, so renaming the chosen one would leave the app with no icon at all. That is why
 * blue still answers to the old "IconNavy".
 */
enum class AppIcon(
    val storageValue: String,
    val alias: String,
    val look: Look,
    val dark: Boolean,
    @DrawableRes val picture: Int,
    @ColorRes val sky: Int,
) {
    GREEN("green", "com.opmax.IconDefault", Look.GREEN, false, R.drawable.ic_hill_green, R.color.ic_hill_sky_green),
    PLUM("plum", "com.opmax.IconPlum", Look.PLUM, false, R.drawable.ic_hill_plum, R.color.ic_hill_sky_plum),
    BLUE("blue", "com.opmax.IconNavy", Look.BLUE, false, R.drawable.ic_hill_blue, R.color.ic_hill_sky_blue),
    GOLD("gold", "com.opmax.IconGold", Look.GOLD, false, R.drawable.ic_hill_gold, R.color.ic_hill_sky_gold),
    GREEN_DARK("green_dark", "com.opmax.IconGreenDark", Look.GREEN, true, R.drawable.ic_hill_green_dark, R.color.ic_hill_sky_green_dark),
    PLUM_DARK("plum_dark", "com.opmax.IconPlumDark", Look.PLUM, true, R.drawable.ic_hill_plum_dark, R.color.ic_hill_sky_plum_dark),
    BLUE_DARK("blue_dark", "com.opmax.IconBlueDark", Look.BLUE, true, R.drawable.ic_hill_blue_dark, R.color.ic_hill_sky_blue_dark),
    GOLD_DARK("gold_dark", "com.opmax.IconGoldDark", Look.GOLD, true, R.drawable.ic_hill_gold_dark, R.color.ic_hill_sky_gold_dark);

    companion object {
        fun fromStorage(raw: String?): AppIcon? = entries.firstOrNull { it.storageValue == raw }

        /**
         * The icon that goes with a theme. On Automatic it doesn't follow the phone in and out of dark
         * mode, as the icon would then change twice a day. Black and gold is black unless told otherwise.
         */
        fun matching(look: Look, mode: AppearanceMode): AppIcon {
            val dark = when (mode) {
                AppearanceMode.DARK -> true
                AppearanceMode.LIGHT -> false
                AppearanceMode.SYSTEM -> look == Look.GOLD
            }
            return entries.first { it.look == look && it.dark == dark }
        }
    }
}

/** The icon picked by hand, or none while it matches the theme. */
object AppIconStore {
    private const val KEY = "noop.appIcon"
    private const val OLD_KEY_NAVY = "noop.appIconNavy"

    var picked by mutableStateOf<AppIcon?>(null)
        private set

    val current: AppIcon get() = picked ?: AppIcon.matching(LookStore.look, AppearancePrefs.mode)

    fun load(context: Context) {
        val prefs = OpmaxPrefs.of(context)
        picked = AppIcon.fromStorage(prefs.getString(KEY, null))
            ?: AppIcon.BLUE.takeIf { !prefs.contains(KEY) && prefs.getBoolean(OLD_KEY_NAVY, false) }
    }

    /** null goes back to matching the theme. */
    fun set(context: Context, icon: AppIcon?) {
        picked = icon
        OpmaxPrefs.of(context).edit().putString(KEY, icon?.storageValue ?: "match").apply()
    }

    /**
     * Put [current] on the home screen. Called as the app leaves the screen, because Android closes
     * the open screen when this happens (the strap connection carries on). The new icon goes on before the old one comes off, so there is
     * never a moment without one, which is when launchers drop the app from the home screen.
     */
    fun apply(context: Context) {
        val pm = context.packageManager
        val wanted = current
        (listOf(wanted) + (AppIcon.entries - wanted)).forEach { icon ->
            val name = ComponentName(context, icon.alias)
            val state = pm.getComponentEnabledSetting(name)
            val on = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == AppIcon.GREEN)
            if (on == (icon == wanted)) return@forEach
            pm.setComponentEnabledSetting(
                name,
                if (icon == wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
