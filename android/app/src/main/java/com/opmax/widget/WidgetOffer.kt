package com.opmax.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.opmax.ui.OpmaxPrefs

/** Puts the widget on the home screen from inside the app, for the many people who never open the widget list. */
internal object WidgetOffer {
    private const val ANSWERED = "noop.widgetOffered"

    private fun manager(context: Context): AppWidgetManager? = runCatching { AppWidgetManager.getInstance(context) }.getOrNull()

    /** Some home screens can't be asked. */
    fun possible(context: Context): Boolean = runCatching { manager(context)?.isRequestPinAppWidgetSupported }.getOrNull() == true

    /** The phone shows its own "add this?" box, so nothing lands on the home screen without a yes. */
    fun add(context: Context) {
        answered(context)
        runCatching { manager(context)?.requestPinAppWidget(ComponentName(context, OpmaxWidgetReceiver::class.java), null, null) }
    }

    /** Today suggests it one time only, and never to someone who already has a widget. */
    fun worthOffering(context: Context): Boolean =
        !OpmaxPrefs.of(context).getBoolean(ANSWERED, false) && possible(context) && !placed(context)

    fun answered(context: Context) {
        OpmaxPrefs.of(context).edit().putBoolean(ANSWERED, true).apply()
    }

    private fun placed(context: Context): Boolean = runCatching {
        listOf(OpmaxWidgetReceiver::class.java, OpmaxCompactWidgetReceiver::class.java, HrWidgetReceiver::class.java, StressWidgetReceiver::class.java)
            .any { manager(context)?.getAppWidgetIds(ComponentName(context, it)).orEmpty().isNotEmpty() }
    }.getOrDefault(false)

    private fun IntArray?.orEmpty() = this ?: IntArray(0)
}
