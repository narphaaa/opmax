package com.opmax.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opmax.R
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
        Text(signedPercent(points), style = HomeType.strong, color = c.ink)
        // Bigger text needs the room more than the bar does, or a long word splits in two.
        val barWidth = (80 / LocalDensity.current.fontScale).coerceIn(44f, 80f).dp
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

internal val HomeBand.icon: ImageVector
    get() = when (this) {
        HomeBand.SLEEP -> Icons.Rounded.Bedtime
        HomeBand.RECOVERY -> Icons.Rounded.BatteryChargingFull
        HomeBand.ACTIVITY -> Icons.AutoMirrored.Rounded.DirectionsRun
    }

/**
 * The last seven days, one row for each band. Each square fills up the same way the band on Today does and has
 * its number in it. [aims] says what a full square, or a normal one, would be.
 */
@Composable
internal fun WeekGrid(week: List<WeekDay>, aims: Map<HomeBand, String>) {
    val c = LookStore.colors
    val rest = stringResource(R.string.chart_rest)
    val today = stringResource(R.string.chart_today)
    // Seven numbers share one row, so past this they would be cut off rather than bigger.
    val shrink = (1.15f / LocalDensity.current.fontScale).coerceAtMost(1f)
    val number = HomeType.small.copy(fontSize = 12.sp * shrink, fontWeight = FontWeight.SemiBold)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeBand.entries.forEach { band ->
            val colors = bandColors(band)
            val name = stringResource(bandTitle(band))
            val aim = aims[band]
            val texts = week.map { it.text(band) ?: if (band == HomeBand.ACTIVITY && it.rest) rest else null }
            val spoken = listOfNotNull(name, aim).joinToString(", ") + ". " +
                week.zip(texts).filter { it.second != null }.joinToString(", ") { (day, text) -> "${shortDay(day.date)} $text" }
            Column(
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(band.icon, contentDescription = null, tint = c.dim, modifier = Modifier.size(16.dp))
                    Text(name, style = HomeType.small, color = c.ink, modifier = Modifier.weight(1f))
                    if (aim != null) Text(aim, style = HomeType.small, color = c.dim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEachIndexed { i, day ->
                        val level = day.level(band)
                        Box(
                            Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).drawBehind {
                                drawRect(if (level == null) c.track else colors.base)
                                val h = size.height * (level ?: 0f).coerceIn(0f, 1f)
                                drawRect(colors.fill, Offset(0f, size.height - h), Size(size.width, h))
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(texts[i] ?: "–", style = number, color = if (level == null) c.dim else colors.ink, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            week.forEachIndexed { i, day ->
                val last = i == week.lastIndex
                Text(
                    if (last) today else shortDay(day.date),
                    style = number.copy(fontWeight = FontWeight.Normal), color = if (last) c.ink else c.dim,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                )
            }
        }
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

/** "+6%" or "−4%", with a proper minus sign. */
internal fun signedPercent(points: Int): String = when {
    points > 0 -> "+$points%"
    points < 0 -> "−${-points}%"
    else -> "0%"
}
