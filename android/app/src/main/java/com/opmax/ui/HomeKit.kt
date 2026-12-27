package com.opmax.ui

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.opmax.R
import kotlinx.coroutines.delay

// The shared pieces of our own screens: page, card, band, sunrise, rows and buttons.

internal object HomeType {
    /** Headings and big numbers. */
    fun title(size: Int) = TextStyle(
        fontFamily = appFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = size.sp,
        lineHeight = 1.25.em,
        letterSpacing = (-0.02).em,
        lineBreak = LineBreak.Heading,
    )

    /** A big number that changes while you watch it. Every digit is the same width, so it doesn't jiggle. */
    fun live(size: Int) = title(size).copy(fontFeatureSettings = "tnum")

    val body = OpmaxType.body.copy(lineHeight = 21.sp)
    val strong = OpmaxType.body.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val small = OpmaxType.body.copy(fontSize = 14.sp, lineHeight = 19.sp)
}

private val CardShape = RoundedCornerShape(28.dp)

/** A scrolling page. Leaves room for the tab bar at the bottom. With [onRefresh], pulling it down syncs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePage(onRefresh: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = LookStore.colors
    val page: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier
                .fillMaxSize()
                .background(c.bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 14.dp, bottom = 24.dp + BottomBarStyleStore.barHeightForContent()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
    if (onRefresh == null) return page(Modifier)
    val pull = rememberPullToRefreshState()
    LaunchedEffect(pull.isRefreshing) {
        if (!pull.isRefreshing) return@LaunchedEffect
        onRefresh()
        // How far along a sync is can't be known, and the line under the picture says it is running.
        delay(900)
        pull.endRefresh()
    }
    Box(Modifier.nestedScroll(pull.nestedScrollConnection).clipToBounds()) {
        page(Modifier)
        PullToRefreshContainer(pull, Modifier.align(Alignment.TopCenter), containerColor = c.card, contentColor = c.ink)
    }
}

@Composable
internal fun HomeTitle(above: String?, title: String, back: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = LookStore.colors
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (back) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.setup_back)) { dispatcher?.onBackPressed() }
        Column(Modifier.weight(1f).padding(start = if (back) 4.dp else 0.dp)) {
            if (above != null) Text(above, style = HomeType.body, color = c.dim)
            Text(title, style = HomeType.title(33), color = c.ink, modifier = Modifier.semantics { heading() })
        }
        trailing()
    }
}

@Composable
internal fun HomeSection(text: String) {
    Text(
        text,
        style = HomeType.title(21),
        color = LookStore.colors.ink,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 2.dp).semantics { heading() },
    )
}

@Composable
internal fun HomeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.opens(CardShape, onClick) else Modifier.clip(CardShape))
            .background(LookStore.colors.card)
            .padding(padding),
        content = content,
    )
}

/** Rows in one card with a thin line between them. */
@Composable
internal fun HomeRows(rows: List<@Composable () -> Unit>) {
    HomeCard {
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = LookStore.colors.line)
            row()
        }
    }
}

@Composable
internal fun HomeRow(
    title: String,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LookStore.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 62.dp)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = HomeType.strong, color = c.ink)
            if (detail != null) Text(detail, style = HomeType.small, color = c.dim)
        }
        trailing?.invoke()
    }
}

/** The round marker at the start of a row: an icon, or a number in the headline font. */
@Composable
internal fun RowIcon(icon: ImageVector, description: String? = null) {
    val c = LookStore.colors
    Box(Modifier.size(34.dp).background(c.track, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = c.ink, modifier = Modifier.size(19.dp))
    }
}

@Composable
internal fun RowNumber(number: Int) {
    val c = LookStore.colors
    Box(Modifier.size(34.dp).background(c.track, CircleShape), contentAlignment = Alignment.Center) {
        Text("$number", style = HomeType.title(17).copy(lineHeight = 1.em), color = c.ink)
    }
}

@Composable
internal fun HomeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, quiet: Boolean = false, enabled: Boolean = true) {
    val c = LookStore.colors
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(27.dp))
            .background(if (!enabled) c.track else if (quiet) c.card else c.ink)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = HomeType.strong, color = if (!enabled) c.dim else if (quiet) c.ink else c.card, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun HomeLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LookStore.colors
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = HomeType.strong,
            color = c.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(c.usual, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
            }.padding(bottom = 3.dp),
        )
    }
}

/** A row of choices where exactly one is on. */
@Composable
internal fun <T> HomeChoice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    val c = LookStore.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.track).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) c.ink else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 46.dp)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = HomeType.strong, color = if (on) c.card else c.ink, textAlign = TextAlign.Center)
            }
        }
    }
}

internal data class BandColors(val base: Color, val fill: Color, val ink: Color)

@Composable
internal fun bandColors(band: HomeBand): BandColors = with(LookStore.colors) {
    when (band) {
        HomeBand.SLEEP -> BandColors(sleep, sleepFill, sleepInk)
        HomeBand.RECOVERY -> BandColors(recovery, recoveryFill, recoveryInk)
        HomeBand.ACTIVITY -> BandColors(activity, activityFill, activityInk)
    }
}

/** Colour fills it from the start edge to the end. Full means the goal is met, and only then is there a tick. */
@Composable
internal fun GoalBand(
    icon: ImageVector,
    title: String,
    value: String,
    detail: String,
    progress: Float,
    colors: BandColors,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    done: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    // Read only while drawing, so filling up repaints the colour without laying the text out again.
    val fill = riseOnce(progress.coerceIn(0f, 1f))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.opens(CardShape, onClick) else Modifier.clip(CardShape))
            .background(colors.base)
            .drawBehind {
                val width = size.width * fill.value
                drawRect(colors.fill, topLeft = Offset(if (rtl) size.width - width else 0f, 0f), size = Size(width, size.height))
            }
            .heightIn(min = if (big) 150.dp else 128.dp)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        CardHead(icon, title, opens = onClick != null, colors.ink)
        Column(Modifier.padding(top = 10.dp)) {
            // The tick sits by the number, where there is always room. Up by the title it cut the title in two.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(value, style = HomeType.title(if (big) 54 else 30).copy(lineHeight = 1.1.em), color = colors.ink)
                if (done) TickBadge(if (big) 32.dp else 24.dp)
            }
            Text(detail, style = HomeType.small, color = colors.ink)
        }
    }
}

/** One line that gets a little smaller instead of breaking a word in half. Some languages have long names for things. */
@Composable
internal fun OneLine(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var shrink by remember(text, style) { mutableStateOf(1f) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * shrink),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && shrink > 0.65f) shrink *= 0.94f },
        modifier = modifier,
    )
}

@Composable
internal fun TickBadge(size: Dp = 28.dp) {
    val c = LookStore.colors
    Box(Modifier.size(size).background(c.ink, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = c.card, modifier = Modifier.size(size * 0.66f))
    }
}

/** Grows from nothing the first time it is seen, then follows [target]. Jumps straight there with reduced motion. */
@Composable
private fun riseOnce(target: Float): State<Float> {
    val still = rememberReduceMotion()
    var seen by rememberSaveable { mutableStateOf(false) }
    val anim = remember { Animatable(if (seen || still) target else 0f) }
    LaunchedEffect(target, still) {
        seen = true
        if (still) anim.snapTo(target) else anim.animateTo(target, tween(900, easing = Motion.interactive))
    }
    return anim.asState()
}

/**
 * The morning picture. The sky and the height of the sun follow recovery and the hills follow the night, but
 * it is only a picture: everything it hints at is said in words next to it.
 */
@Composable
internal fun Sunrise(recovery: Double?, roughness: Float, modifier: Modifier = Modifier, height: Dp = 150.dp, seed: Int = 3) {
    val c = LookStore.colors
    val sky = when {
        recovery == null -> c.skyNone
        recovery < 34 -> c.skyLow
        recovery < 67 -> c.skyOkay
        else -> c.skyGood
    }
    val rise = riseOnce(((recovery ?: 0.0) / 100).toFloat())
    Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.72f
        val radius = h * 0.17f
        drawRect(sky)
        if (recovery != null) {
            drawCircle(c.sun, radius, Offset(w * 0.66f, horizon + radius * 0.35f - (horizon - radius * 0.9f) * rise.value))
        }
        val bumps = 4 + (roughness * 4).toInt()
        val swing = h * (0.035f + 0.06f * roughness)
        drawPath(hill(w, h, horizon, swing, seed, bumps), c.hill)
        drawPath(hill(w, h, horizon + h * 0.13f, swing * 0.8f, seed + 4, bumps), c.card)
    }
}

/** The evening picture: the same hills after dark, in the theme's own night colours. */
@Composable
internal fun NightSky(modifier: Modifier = Modifier, height: Dp = 150.dp) {
    val night = LookStore.look.dark
    val card = LookStore.colors.card
    Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.72f
        val radius = h * 0.17f
        drawRect(night.sleep)
        NIGHT_STARS.forEachIndexed { i, (x, y) -> drawCircle(night.dim, (if (i % 3 == 0) 2f else 1.3f).dp.toPx(), Offset(w * x, h * y)) }
        val moon = Offset(w * 0.66f, h * 0.32f)
        drawCircle(night.ink, radius, moon)
        drawCircle(night.sleep, radius * 0.86f, moon + Offset(radius * 0.52f, -radius * 0.22f))
        drawPath(hill(w, h, horizon, h * 0.055f, 3, 5), night.hill)
        drawPath(hill(w, h, horizon + h * 0.13f, h * 0.045f, 7, 5), card)
    }
}

private val NIGHT_STARS = listOf(
    0.08f to 0.22f, 0.16f to 0.46f, 0.24f to 0.14f, 0.33f to 0.36f, 0.42f to 0.18f, 0.49f to 0.44f, 0.55f to 0.1f, 0.8f to 0.16f, 0.86f to 0.42f, 0.94f to 0.24f,
)

/** A smooth line of bumps from edge to edge, closed along the bottom. The same [seed] always gives the same hill. */
private fun hill(w: Float, h: Float, base: Float, swing: Float, seed: Int, bumps: Int) = Path().apply {
    var random = seed * 9301L
    val points = (0..bumps).map { i ->
        random = (random * 9301 + 49297) % 233280
        val side = if (i % 2 == 1) 1 else -1
        Offset(w * i / bumps, base + side * swing * (0.45f + 0.55f * random / 233280f))
    }
    moveTo(points[0].x, points[0].y)
    points.zipWithNext { a, b ->
        val middle = (a.x + b.x) / 2
        cubicTo(middle, a.y, middle, b.y, b.x, b.y)
    }
    lineTo(w, h)
    lineTo(0f, h)
    close()
}

/** A small sun that beats at [bpm]. Holds still with no reading, reduced motion or battery saver. */
@Composable
internal fun BeatingSun(bpm: Int?, size: Dp) {
    val c = LookStore.colors
    val still = rememberPoseStill() || bpm == null || bpm <= 0
    // Rounded, so the beat is not restarted by every small change in heart rate.
    val period = if (still) 0L else 60_000L / ((bpm!! + 2) / 5 * 5).coerceIn(30, 220)
    val beat = remember { Animatable(1f) }
    LaunchedEffect(period) {
        beat.snapTo(1f)
        // Rests between beats instead of animating all the time, so the phone draws nothing most of the time.
        while (period > 0) {
            beat.animateTo(1.18f, tween((period * 10 / 100).toInt()))
            beat.animateTo(1f, tween((period * 20 / 100).toInt()))
            delay(period * 70 / 100)
        }
    }
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = beat.value; scaleY = beat.value }
            .background(if (bpm == null) c.usual else c.sun, CircleShape),
    )
}

/** Says which way is good. Never colour alone: every verdict is a word. */
@Composable
internal fun VerdictTag(verdict: Verdict) {
    val c = LookStore.colors
    val (base, ink) = when (verdict) {
        Verdict.BETTER -> c.sleep to c.sleepInk
        Verdict.WORSE, Verdict.UNUSUAL -> c.recovery to c.recoveryInk
        else -> Color.Transparent to c.dim
    }
    Text(
        stringResource(verdictRes(verdict)),
        style = HomeType.small.copy(fontWeight = if (base == Color.Transparent) FontWeight.Normal else FontWeight.SemiBold),
        color = ink,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(base)
            .padding(horizontal = if (base == Color.Transparent) 0.dp else 10.dp, vertical = 4.dp),
    )
}

@StringRes
internal fun verdictRes(verdict: Verdict): Int = when (verdict) {
    Verdict.BETTER -> R.string.verdict_better
    Verdict.NORMAL -> R.string.verdict_normal
    Verdict.WORSE -> R.string.verdict_worse
    Verdict.UNUSUAL -> R.string.verdict_unusual
    Verdict.LEARNING -> R.string.verdict_learning
    Verdict.NO_DATA -> R.string.verdict_none
}

/** Two bands side by side, or stacked when large text would squash them. */
@Composable
internal fun SideBySide(items: List<@Composable (Modifier) -> Unit>) {
    if (LocalDensity.current.fontScale > 1.25f || items.size == 1) {
        items.forEach { it(Modifier) }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}
