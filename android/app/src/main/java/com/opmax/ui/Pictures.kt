package com.opmax.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// The drawings our screens are built from. Each one should make sense before any word next to it is read.
//
// One rule for touch: everything that opens something has an [OpenBadge] and dips when pressed. Nothing
// else has either.

/** Makes something open on tap. It dips under the finger, so it feels like a button. */
@Composable
internal fun Modifier.opens(shape: Shape, onClick: () -> Unit): Modifier {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val dip = animateFloatAsState(if (pressed) 0.96f else 1f, label = "dip")
    return graphicsLayer { scaleX = dip.value; scaleY = dip.value }
        .clip(shape)
        .clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick)
}

/** The arrow that says "tap me for more". */
@Composable
internal fun OpenBadge(ink: Color = LookStore.colors.ink) {
    Box(Modifier.size(28.dp).background(ink.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

/** The top line of a card: a picture of what it is, its name, and the arrow if it opens. */
@Composable
internal fun CardHead(icon: ImageVector, title: String, opens: Boolean, ink: Color = LookStore.colors.ink, extra: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(title, style = HomeType.strong, color = ink, modifier = Modifier.weight(1f))
        extra()
        if (opens) OpenBadge(ink)
    }
}

/** Cards two to a row, with an odd last one across the full width. One to a row when large text would squash them. */
@Composable
internal fun TileGrid(tiles: List<@Composable (Modifier) -> Unit>) {
    if (LocalDensity.current.fontScale > 1.25f) {
        tiles.forEach { it(Modifier) }
        return
    }
    tiles.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

/** One stat: what it is, the number, and a picture of whether that is good. */
@Composable
internal fun StatTile(
    icon: ImageVector,
    name: String,
    value: String,
    unit: String,
    modifier: Modifier,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
) {
    val c = LookStore.colors
    Column(
        modifier.fillMaxWidth().opens(RoundedCornerShape(24.dp), onClick).background(c.card).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RowIcon(icon) }
            OpenBadge()
        }
        Text(name, style = HomeType.small, color = c.dim, modifier = Modifier.padding(top = 10.dp))
        BigNumber(value, unit, 28)
        Box(Modifier.fillMaxWidth().padding(top = 10.dp)) { picture() }
    }
}

@Composable
internal fun BigNumber(value: String, unit: String, size: Int, ink: Color = LookStore.colors.ink) {
    if (unit == "%") return BigNumber("$value%", "", size, ink)
    Row {
        Text(value, style = HomeType.title(size), color = ink, modifier = Modifier.alignByBaseline())
        if (unit.isNotEmpty()) {
            Text(" $unit", style = HomeType.small, color = ink.copy(alpha = 0.75f), modifier = Modifier.alignByBaseline())
        }
    }
}

/**
 * Where a number sits against the person's normal. The thick stretch is normal and the dot is now, so a dot
 * outside it stands out before any word is read.
 */
@Composable
internal fun RangeGauge(value: Double, normal: ClosedFloatingPointRange<Double>, verdict: Verdict, modifier: Modifier = Modifier) {
    val c = LookStore.colors
    val dot = when (verdict) {
        Verdict.WORSE, Verdict.UNUSUAL -> c.bad
        else -> c.ink
    }
    val at = gaugePosition(value, normal)
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val y = size.height / 2
        drawLine(c.track, Offset(4.dp.toPx(), y), Offset(size.width - 4.dp.toPx(), y), 8.dp.toPx(), StrokeCap.Round)
        drawLine(
            c.sleepFill,
            Offset(size.width * GAUGE_NORMAL_FROM, y), Offset(size.width * (1 - GAUGE_NORMAL_FROM), y),
            8.dp.toPx(), StrokeCap.Round,
        )
        val x = (size.width * at).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
        drawCircle(c.card, 8.dp.toPx(), Offset(x, y))
        drawCircle(dot, 6.dp.toPx(), Offset(x, y))
    }
}

/** A few days as bars, today darkest. [goal] is drawn as a dashed line. */
@Composable
internal fun MiniBars(values: List<Double?>, color: Color, modifier: Modifier = Modifier, goal: Double? = null) {
    val c = LookStore.colors
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        val top = maxOf(values.maxOf { it ?: 0.0 }, goal ?: 0.0).takeIf { it > 0 } ?: 1.0
        val slot = size.width / values.size
        val wide = minOf(slot * 0.62f, 14.dp.toPx())
        values.forEachIndexed { i, v ->
            val h = (size.height * (v ?: 0.0) / top).toFloat().coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                if (v == null) c.track else if (i == values.lastIndex) color else color.copy(alpha = 0.45f),
                Offset(slot * i + (slot - wide) / 2, size.height - h), Size(wide, h), CornerRadius(4.dp.toPx()),
            )
        }
        goal?.let { goalLine((size.height * (1 - it / top)).toFloat(), c.dim) }
    }
}

private fun DrawScope.goalLine(y: Float, color: Color) = drawLine(
    color, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
)

/** A line of values with a dot on the last one. */
@Composable
internal fun MiniLine(values: List<Double>, modifier: Modifier = Modifier) {
    val c = LookStore.colors
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        if (values.size < 2) return@Canvas
        val low = values.min()
        val span = (values.max() - low).takeIf { it > 0 } ?: 1.0
        val edge = 5.dp.toPx()
        val points = values.mapIndexed { i, v ->
            Offset(
                edge + (size.width - edge * 2) * i / (values.size - 1),
                edge + (size.height - edge * 2) * (1 - ((v - low) / span).toFloat()),
            )
        }
        drawPath(lineThrough(points), c.usual, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(c.ink, edge, points.last())
    }
}

private fun lineThrough(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
}

/** Two ages on one line: the person's own as a ring and the fitness one as a solid dot. */
@Composable
internal fun AgeLine(age: Int, fitnessAge: Double) {
    val c = LookStore.colors
    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
        val reach = maxOf(abs(fitnessAge - age), 8.0) * 1.4
        val y = size.height / 2
        fun x(v: Double) = (size.width / 2 + (v - age) / reach * size.width / 2).toFloat()
        drawLine(c.track, Offset(4.dp.toPx(), y), Offset(size.width - 4.dp.toPx(), y), 8.dp.toPx(), StrokeCap.Round)
        val color = if (fitnessAge > age + 5) c.bad else c.sleepFill
        drawLine(color, Offset(x(age.toDouble()), y), Offset(x(fitnessAge), y), 8.dp.toPx(), StrokeCap.Round)
        drawCircle(c.card, 7.dp.toPx(), Offset(x(age.toDouble()), y))
        drawCircle(c.dim, 6.dp.toPx(), Offset(x(age.toDouble()), y), style = Stroke(2.dp.toPx()))
        drawCircle(c.ink, 7.dp.toPx(), Offset(x(fitnessAge), y))
    }
}

/** What pulled a score down, to the left, and what pushed it up, to the right. */
@Composable
internal fun PushRow(icon: ImageVector, name: String, points: Int, biggest: Int, description: String, onClick: () -> Unit) {
    val c = LookStore.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 54.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Text(name, style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
        // Bigger text needs the room more than the bar does, or a long word splits in two.
        val barWidth = (112 / LocalDensity.current.fontScale).coerceIn(56f, 112f).dp
        Canvas(Modifier.width(barWidth).height(18.dp)) {
            val middle = size.width / 2
            val reach = middle * abs(points) / biggest.coerceAtLeast(1)
            drawRoundRect(c.track, size = size, cornerRadius = CornerRadius(size.height / 2))
            drawRoundRect(
                if (points > 0) c.sleepFill else c.recoveryFill,
                Offset(if (points > 0) middle else middle - reach, 0f), Size(reach, size.height), CornerRadius(size.height / 2),
            )
            drawLine(c.ink, Offset(middle, -3.dp.toPx()), Offset(middle, size.height + 3.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        }
        OpenBadge()
    }
}

/** Moon to sun: when to be asleep, for how long, and when the day starts. */
@Composable
internal fun NightBar(from: String, length: String, to: String) {
    val c = LookStore.colors
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        NightEnd(Icons.Rounded.Bedtime, from, c.ink)
        Box(
            Modifier.weight(1f).height(44.dp).background(c.sleepFill, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(length, style = HomeType.title(20), color = c.sleepInk) }
        NightEnd(Icons.Rounded.WbSunny, to, c.sun)
    }
}

@Composable
private fun NightEnd(icon: ImageVector, time: String, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(time, style = HomeType.strong, color = LookStore.colors.ink)
    }
}

/** Three steps, like phone signal: one lit is easy, three is hard. */
@Composable
internal fun Steps(lit: Int) {
    val c = LookStore.colors
    Canvas(Modifier.size(width = 54.dp, height = 40.dp)) {
        repeat(3) { i ->
            val h = size.height * (i + 1) / 3
            val wide = 14.dp.toPx()
            drawRoundRect(
                if (i < lit) c.activityFill else c.track,
                Offset(i * 20.dp.toPx(), size.height - h), Size(wide, h), CornerRadius(5.dp.toPx()),
            )
        }
    }
}

internal val HomeBand.icon: ImageVector
    get() = when (this) {
        HomeBand.SLEEP -> Icons.Rounded.Bedtime
        HomeBand.RECOVERY -> Icons.Rounded.BatteryChargingFull
        HomeBand.ACTIVITY -> Icons.AutoMirrored.Rounded.DirectionsRun
    }

/** The last seven days, one row for each band. Each square fills up the same way the band on Today does. */
@Composable
internal fun WeekGrid(week: List<WeekDay>, description: String) {
    val c = LookStore.colors
    val bands = HomeBand.entries
    val fills = bands.map { bandColors(it) }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bands.forEach {
                Box(Modifier.size(width = 24.dp, height = 34.dp), contentAlignment = Alignment.CenterStart) {
                    Icon(it.icon, contentDescription = null, tint = c.dim, modifier = Modifier.size(18.dp))
                }
            }
        }
        week.forEachIndexed { i, day ->
            val today = i == week.lastIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    day.letter,
                    style = HomeType.small,
                    color = if (today) c.ink else c.dim,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.height(24.dp),
                )
                Canvas(Modifier.fillMaxWidth().height(114.dp)) {
                    val tall = 34.dp.toPx()
                    val round = CornerRadius(10.dp.toPx())
                    bands.forEachIndexed { row, band ->
                        val y = row * 40.dp.toPx()
                        val level = day.level(band)
                        if (level == null) {
                            drawCircle(c.usual, 3.dp.toPx(), Offset(size.width / 2, y + tall / 2))
                            return@forEachIndexed
                        }
                        val box = Path().apply {
                            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, y, size.width, y + tall, round))
                        }
                        drawPath(box, fills[row].base)
                        val h = tall * level.coerceIn(0f, 1f)
                        clipTo(box) { drawRect(fills[row].fill, Offset(0f, y + tall - h), Size(size.width, h)) }
                    }
                }
            }
        }
    }
}

private inline fun DrawScope.clipTo(path: Path, crossinline draw: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.clipPath(path)
    draw()
    drawContext.canvas.restore()
}

internal class ChartPoint(val day: String, val value: Double)

/**
 * Days as bars. Drag across it to read one. [normal] is shaded behind, [goal] is a dashed line, and with
 * [fromZero] off the bars start just under the lowest one, so small changes in a heart rate can be seen.
 */
@Composable
internal fun DayChart(
    points: List<ChartPoint>,
    selected: Int,
    onSelect: (Int) -> Unit,
    color: Color,
    fromZero: Boolean,
    description: String,
    normal: ClosedFloatingPointRange<Double>? = null,
    goal: Double? = null,
) {
    val c = LookStore.colors
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .semantics { contentDescription = description }
            .pointerInput(points.size) {
                fun read(x: Float) = onSelect((x / size.width * points.size).toInt().coerceIn(0, points.lastIndex))
                // Only sideways drags are taken, so the page can still be scrolled from on top of the chart.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    read(down.position.x)
                    awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume(); read(change.position.x) }
                        ?.let { drag -> horizontalDrag(drag.id) { it.consume(); read(it.position.x) } }
                }
            },
    ) {
        val high = maxOf(points.maxOf { it.value }, normal?.endInclusive ?: 0.0, goal ?: 0.0)
        val lowest = minOf(points.minOf { it.value }, normal?.start ?: Double.MAX_VALUE)
        val low = if (fromZero) 0.0 else lowest - (high - lowest).coerceAtLeast(0.5) * 0.25
        val span = (high - low).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (size.height * (1 - (v - low) / span)).toFloat()
        normal?.let {
            drawRoundRect(
                c.track, Offset(0f, y(it.endInclusive)), Size(size.width, y(it.start) - y(it.endInclusive)), CornerRadius(8.dp.toPx()),
            )
        }
        val slot = size.width / points.size
        val wide = (slot * 0.64f).coerceAtMost(26.dp.toPx())
        points.forEachIndexed { i, p ->
            val top = y(p.value).coerceAtMost(size.height - 4.dp.toPx())
            drawRoundRect(
                if (i == selected) c.ink else color,
                Offset(slot * i + (slot - wide) / 2, top), Size(wide, size.height - top), CornerRadius(minOf(wide / 2, 8.dp.toPx())),
            )
        }
        goal?.let { goalLine(y(it), c.ink) }
    }
}

/** The night as four levels: awake at the top, then dreaming, light and deep. */
@Composable
internal fun NightChart(night: Night, description: String) {
    val c = LookStore.colors
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = description }) {
        val lane = size.height / 4
        val thick = lane * 0.72f
        fun top(stage: Stage) = lane * stage.ordinal + (lane - thick) / 2
        night.pieces.zipWithNext { a, b ->
            if (b.from - a.to < 0.004f && a.stage != b.stage) {
                val x = size.width * b.from
                drawLine(c.usual, Offset(x, top(a.stage) + thick / 2), Offset(x, top(b.stage) + thick / 2), 1.5.dp.toPx())
            }
        }
        night.pieces.forEach {
            val w = (size.width * (it.to - it.from)).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                c.stage(it.stage), Offset(size.width * it.from, top(it.stage)), Size(w, thick), CornerRadius(minOf(w / 2, 6.dp.toPx())),
            )
        }
    }
}

internal fun LookColors.stage(stage: Stage): Color = when (stage) {
    Stage.AWAKE -> awake
    Stage.DREAM -> stageDream
    Stage.LIGHT -> stageLight
    Stage.DEEP -> stageDeep
}

internal fun percent(share: Float) = "${(share * 100).roundToInt()}%"
