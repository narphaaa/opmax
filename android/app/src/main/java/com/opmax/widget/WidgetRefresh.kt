package com.opmax.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Makes a widget that was drawn moments ago read its numbers and colours again.
 *
 * Glance keeps a widget running for most of a minute after drawing it, and asking for an update in that time
 * does not call `provideGlance` again. Anything read there would stay as it was, so a new night or a new theme
 * could be missed. Reading through [fresh] and calling [bump] before an update fixes that.
 */
internal object WidgetRefresh {
    private val tick = MutableStateFlow(0)

    fun bump() = tick.update { it + 1 }

    @Composable
    fun <T> fresh(read: () -> T): T {
        val now by tick.collectAsState()
        return remember(now) { read() }
    }

    /** A corrupt pref must degrade to the empty widget, not throw halfway through. */
    fun snapshot(context: Context): WidgetSnapshot = runCatching { WidgetSnapshotStore.load(context) }.getOrDefault(WidgetSnapshot())
}
