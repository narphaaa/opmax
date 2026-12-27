package com.opmax.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.opmax.R
import com.opmax.ui.ActivityRead
import com.opmax.ui.HomeBand
import com.opmax.ui.HomeGoal
import com.opmax.ui.LookColors
import com.opmax.ui.MainActivity
import com.opmax.ui.OpmaxPrefs
import com.opmax.ui.activityRead
import com.opmax.ui.homeBands
import com.opmax.ui.homeDuration
import com.opmax.ui.percentText
import com.opmax.ui.uiString

// The home screen widgets for sleep, recovery and activity: the bands from the top of Today, in the theme and
// the order picked in the app. The big and the small one are the same widget placed at a different size.

/** One band. [progress] is null when there is nothing to fill it with yet. */
internal data class WidgetBand(val band: HomeBand, val value: String, val progress: Float?)

/** The bands with something in them, the one the person cares about most first. */
internal fun widgetBands(snap: WidgetSnapshot, goals: List<HomeGoal>, rest: String): List<WidgetBand> = homeBands(goals).map { band ->
    when (band) {
        HomeBand.SLEEP -> {
            val sleep = snap.sleepMin
            WidgetBand(band, sleep?.let { homeDuration(it.toDouble()) } ?: "–", sleep?.let { it / (snap.sleepGoalMin ?: DEFAULT_SLEEP_GOAL).toFloat() })
        }
        HomeBand.RECOVERY -> WidgetBand(band, snap.recoveryPct?.let { percentText(it.toDouble()) } ?: "–", snap.recoveryPct?.let { it / 100f })
        HomeBand.ACTIVITY -> when (val read = activityRead(snap.effortPct?.toDouble(), snap.recoveryPct?.toDouble())) {
            is ActivityRead.Goal -> WidgetBand(band, "${read.percent}%", read.progress)
            is ActivityRead.RestDay -> WidgetBand(band, rest, null)
            ActivityRead.NoGoal -> WidgetBand(band, "–", null)
        }
    }
}

private const val DEFAULT_SLEEP_GOAL = 450

abstract class BandsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val (bands, colors) = WidgetRefresh.fresh {
                val goals = HomeGoal.decode(OpmaxPrefs.of(context).getString("noop.goals", null))
                widgetBands(WidgetRefresh.snapshot(context), goals, uiString(R.string.home_rest)) to WidgetTheme.colors(context)
            }
            Bands(bands, colors)
        }
    }

    /** Glance already contains errors in a layout. This swaps its generic one for ours, and the next update heals it. */
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        runCatching {
            val views = android.widget.RemoteViews(context.packageName, R.layout.opmax_widget_error)
            android.appwidget.AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views)
        }
    }
}

private val Gap = 6.dp

/** Three across when it is short, three down when it is square, and the same shape as Today when it is tall. */
@Composable
private fun Bands(bands: List<WidgetBand>, c: LookColors) {
    val size = LocalSize.current
    val outer = GlanceModifier.fillMaxSize().background(ColorProvider(c.bg)).cornerRadius(24.dp).padding(8.dp)
        .clickable(actionStartActivity<MainActivity>())
    when {
        size.height < 100.dp -> Row(outer) {
            bands.forEachIndexed { i, band ->
                if (i > 0) Spacer(GlanceModifier.width(Gap))
                Tall(band, c, GlanceModifier.defaultWeight().fillMaxHeight(), 16.sp, named = size.width >= 300.dp)
            }
        }
        size.height < 170.dp -> Column(outer) {
            bands.forEachIndexed { i, band ->
                if (i > 0) Spacer(GlanceModifier.height(Gap))
                Wide(band, c, GlanceModifier.defaultWeight().fillMaxWidth())
            }
        }
        else -> Column(outer) {
            Tall(bands.first(), c, GlanceModifier.defaultWeight().fillMaxWidth(), 32.sp, named = true)
            Spacer(GlanceModifier.height(Gap))
            Row(GlanceModifier.defaultWeight().fillMaxWidth()) {
                bands.drop(1).forEachIndexed { i, band ->
                    if (i > 0) Spacer(GlanceModifier.width(Gap))
                    Tall(band, c, GlanceModifier.defaultWeight().fillMaxHeight(), 22.sp, named = size.width >= 220.dp)
                }
            }
        }
    }
}

@Composable
private fun Wide(band: WidgetBand, c: LookColors, modifier: GlanceModifier) {
    val ink = ColorProvider(ink(band.band, c))
    Filled(band, c, modifier) {
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(icon(band.band)), contentDescription = null, modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ink))
            Spacer(GlanceModifier.width(8.dp))
            Text(uiString(name(band.band)), style = TextStyle(color = ink, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(band.value, style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

@Composable
private fun Tall(band: WidgetBand, c: LookColors, modifier: GlanceModifier, valueSize: TextUnit, named: Boolean) {
    val ink = ColorProvider(ink(band.band, c))
    Filled(band, c, modifier) {
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(icon(band.band)), contentDescription = null, modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ink))
                if (named) Text(uiString(name(band.band)), style = TextStyle(color = ink, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.padding(start = 6.dp))
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(band.value, style = TextStyle(color = ink, fontSize = valueSize, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

/** Filled from the start as far as the goal, like the bands in the app. */
@Composable
private fun Filled(band: WidgetBand, c: LookColors, modifier: GlanceModifier, content: @Composable () -> Unit) {
    val (base, fill) = when (band.band) {
        HomeBand.SLEEP -> c.sleep to c.sleepFill
        HomeBand.RECOVERY -> c.recovery to c.recoveryFill
        HomeBand.ACTIVITY -> c.activity to c.activityFill
    }
    val spoken = listOf(uiString(name(band.band)), band.value).joinToString(" ")
    Box(
        modifier.cornerRadius(16.dp)
            .background(ImageProvider(fillPicture(band.progress ?: 0f, base, fill)), ContentScale.FillBounds)
            .semantics { contentDescription = spoken },
    ) { content() }
}

private const val FILL_STEPS = 100

/** A strip one pixel high that the launcher stretches, so an update stays a few hundred bytes. */
private fun fillPicture(progress: Float, base: Color, fill: Color): Bitmap {
    val until = fillUntil(progress)
    val pixels = IntArray(FILL_STEPS) { if (it < until) fill.toArgb() else base.toArgb() }
    return Bitmap.createBitmap(pixels, FILL_STEPS, 1, Bitmap.Config.ARGB_8888)
}

internal fun fillUntil(progress: Float): Int = (progress.coerceIn(0f, 1f) * FILL_STEPS).toInt()

private fun ink(band: HomeBand, c: LookColors): Color = when (band) {
    HomeBand.SLEEP -> c.sleepInk
    HomeBand.RECOVERY -> c.recoveryInk
    HomeBand.ACTIVITY -> c.activityInk
}

@StringRes
private fun name(band: HomeBand): Int = when (band) {
    HomeBand.SLEEP -> R.string.home_sleep
    HomeBand.RECOVERY -> R.string.home_recovery
    HomeBand.ACTIVITY -> R.string.home_activity
}

@DrawableRes
private fun icon(band: HomeBand): Int = when (band) {
    HomeBand.SLEEP -> R.drawable.ic_widget_sleep
    HomeBand.RECOVERY -> R.drawable.ic_widget_recovery
    HomeBand.ACTIVITY -> R.drawable.ic_widget_activity
}
