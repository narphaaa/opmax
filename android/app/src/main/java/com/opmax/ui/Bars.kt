package com.opmax.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// Every chart with bars in our own screens is this one.
//
// A bar on its own says nothing, so each one has its number and its day under it, and a line across the
// chart always has its name and number at the end.

/** One bar. [text] is what is written under it, and [value] is null when there is nothing to draw. */
internal data class ChartBar(val label: String, val text: String, val value: Double?)

/** Something to measure the bars against, such as a goal. */
internal data class ChartLine(val name: String, val text: String, val value: Double) {
    val label: String get() = listOf(name, text).joinToString(" ")
}

private val PlotHeight = 104.dp
private val BarWidth = 24.dp
private val LineGap = 8.dp

private val barNumber = HomeType.small.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
private val barLabel = HomeType.small.copy(fontSize = 12.sp, lineHeight = 16.sp)

/** Where the bottom and top of the chart are. */
private class Scale(val low: Double, high: Double) {
    private val span = (high - low).takeIf { it > 0 } ?: 1.0
    fun share(value: Double) = ((value - low) / span).toFloat().coerceIn(0f, 1f)
}

/**
 * [bars] from left to right, the latest one brightest. With [fromZero] off they are dots instead: a heart rate
 * of 52 or 55 only shows a difference when the chart starts near them, and a bar has to start at zero.
 *
 * When the numbers don't fit side by side, because of large text or a long language, it becomes a list.
 */
@Composable
internal fun BarChart(bars: List<ChartBar>, color: Color, line: ChartLine? = null, fromZero: Boolean = true) {
    val values = bars.mapNotNull { it.value }
    if (values.isEmpty()) return
    val high = maxOf(values.max(), line?.value ?: values.max())
    val low = minOf(values.min(), line?.value ?: values.min())
    val scale = if (fromZero) Scale(0.0, high) else ((high - low).coerceAtLeast(0.5) * 0.2).let { Scale(low - it, high + it) }
    val spoken = (bars.filter { it.value != null }.map { "${it.label} ${it.text}" } + listOfNotNull(line?.label))
        .joinToString(", ")
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
        val room = constraints.maxWidth
        val fits = remember(bars, line, room, density) {
            val gutter = line?.let { maxOf(measurer.width(it.name, barLabel), measurer.width(it.text, barNumber)) + with(density) { LineGap.roundToPx() } } ?: 0
            bars.all { bar -> maxOf(measurer.width(bar.text, barNumber), bar.label.split(' ').maxOf { measurer.width(it, barLabel) }) <= (room - gutter) / bars.size }
        }
        if (fits) Columns(bars, color, line, scale, fromZero) else Lines(bars, color, line, scale, fromZero)
    }
}

private fun TextMeasurer.width(text: String, style: TextStyle) = measure(text, style, softWrap = false, maxLines = 1).size.width

@Composable
private fun Columns(bars: List<ChartBar>, color: Color, line: ChartLine?, scale: Scale, fromZero: Boolean) {
    val c = LookStore.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(PlotHeight)) {
                val slot = size.width / bars.size
                fun y(value: Double) = size.height * (1 - scale.share(value))
                fun x(i: Int) = slot * ((if (rtl) bars.lastIndex - i else i) + 0.5f)
                if (fromZero) {
                    drawLine(c.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    val wide = minOf(BarWidth.toPx(), slot * 0.72f)
                    bars.forEachIndexed { i, bar ->
                        val value = bar.value?.takeIf { it > 0 } ?: return@forEachIndexed
                        val top = y(value).coerceAtMost(size.height - 3.dp.toPx())
                        drawBar(Rect(Offset(x(i) - wide / 2, top), Size(wide, size.height - top)), if (i == bars.lastIndex) c.ink else color)
                    }
                    line?.let { dashes(y(it.value), c.dim) }
                } else {
                    line?.let { dashes(y(it.value), c.dim) }
                    val dots = bars.mapIndexedNotNull { i, bar -> bar.value?.let { i to Offset(x(i), y(it)) } }
                    dots.zipWithNext { a, b -> drawLine(c.usual, a.second, b.second, 2.dp.toPx(), StrokeCap.Round) }
                    dots.forEach { (i, at) ->
                        drawCircle(c.card, 7.dp.toPx(), at)
                        drawCircle(if (i == bars.lastIndex) c.ink else color, 5.dp.toPx(), at)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                bars.forEachIndexed { i, bar ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(bar.text, style = barNumber, color = if (bar.value == null) c.dim else c.ink, maxLines = 1, softWrap = false)
                        Text(bar.label, style = barLabel, color = if (i == bars.lastIndex) c.ink else c.dim, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (line != null) {
            Column(
                Modifier.padding(start = LineGap).layout { measurable, constraints ->
                    val name = measurable.measure(constraints.copy(minHeight = 0))
                    // Level with the line, even when that puts half of it above the chart.
                    val y = PlotHeight.toPx() * (1 - scale.share(line.value)) - name.height / 2f
                    layout(name.width, PlotHeight.roundToPx()) { name.placeRelative(0, y.roundToInt()) }
                },
            ) {
                Text(line.name, style = barLabel, color = c.dim, maxLines = 1, softWrap = false)
                Text(line.text, style = barNumber, color = c.ink, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The same chart on its side, one line for each bar. */
@Composable
private fun Lines(bars: List<ChartBar>, color: Color, line: ChartLine?, scale: Scale, fromZero: Boolean) {
    val c = LookStore.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (line != null) Text(line.label, style = HomeType.small, color = c.dim)
        bars.forEachIndexed { i, bar ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(bar.label, style = HomeType.small, color = if (i == bars.lastIndex) c.ink else c.dim, modifier = Modifier.weight(1f))
                    Text(bar.text, style = HomeType.small.copy(fontWeight = FontWeight.SemiBold), color = if (bar.value == null) c.dim else c.ink)
                }
                if (fromZero) ShareBar(bar.value?.let { scale.share(it) } ?: 0f, if (i == bars.lastIndex) c.ink else color)
            }
        }
    }
}

/** One bar lying down, filled from the start. */
@Composable
internal fun ShareBar(share: Float, color: Color) {
    val c = LookStore.colors
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.track)) {
        if (share > 0f) Box(Modifier.fillMaxWidth(share.coerceIn(0.03f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
    }
}

/** Round at the top and flat where it stands on the floor. */
private fun DrawScope.drawBar(rect: Rect, color: Color) {
    val round = CornerRadius(4.dp.toPx())
    drawPath(Path().apply { addRoundRect(RoundRect(rect, topLeft = round, topRight = round)) }, color)
}

private fun DrawScope.dashes(y: Float, color: Color) = drawLine(
    color, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
)
