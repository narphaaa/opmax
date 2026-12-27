package com.opmax.widget

import android.content.Context
import android.content.res.Configuration
import androidx.glance.appwidget.updateAll
import com.opmax.ui.AppLanguagePrefs
import com.opmax.ui.Look
import com.opmax.ui.LookColors
import com.opmax.ui.OpmaxPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Whether a widget should draw dark, resolved the way every widget in this package resolves it.
 *
 * This lived as four byte-identical copies, one per widget. It is extracted because a FIFTH reader
 * arrived that must not disagree with them: [RenderedGate] decides whether a push is worth sending, and
 * the appearance is an input the widgets read at composition rather than one the snapshot carries. A
 * gate that resolved the theme even slightly differently would decline a push the widgets needed, and
 * the widget would sit in the wrong colours until something unrelated moved.
 *
 * The in-app override wins; "system" falls back to the configuration's night mode. Defaults to dark on
 * any failure, matching what the four copies did.
 */
internal object WidgetTheme {

    /** The theme picked in the app, so the widgets match it. */
    fun colors(context: Context): LookColors = look(context).colors(isDark(context))

    fun look(context: Context): Look =
        Look.fromStorage(runCatching { OpmaxPrefs.of(context).getString("noop.look", null) }.getOrNull())

    /** Everything about how the widgets look that doesn't come with the numbers. */
    fun style(context: Context): String = runCatching {
        val prefs = OpmaxPrefs.of(context)
        listOf(look(context), isDark(context), prefs.getString("noop.goals", null), AppLanguagePrefs.selected(context)).joinToString("|")
    }.getOrDefault("")

    @Volatile private var drawn: String? = null

    /** Redraws the widgets if the theme, the goals or the language changed, since no new numbers may be coming. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val style = style(app)
        if (style == drawn) return
        drawn = style
        WidgetRefresh.bump()
        CoroutineScope(Dispatchers.Default).launch {
            listOf(OpmaxGlanceWidget(), OpmaxCompactGlanceWidget(), HrGlanceWidget(), StressGlanceWidget()).forEach { widget ->
                runCatching { widget.updateAll(app) }
            }
        }
    }

    fun isDark(context: Context): Boolean = runCatching {
        when (context.getSharedPreferences("noop_prefs", Context.MODE_PRIVATE)
            .getString("theme.appearance", "system")) {
            "light" -> false
            "dark" -> true
            else -> (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }.getOrDefault(true)
}
