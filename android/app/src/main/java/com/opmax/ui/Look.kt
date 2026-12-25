package com.opmax.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.opmax.R

/** One theme in one brightness. Every colour on our own screens comes from here. */
data class LookColors(
    val bg: Color,
    val ink: Color,
    val dim: Color,
    val card: Color,
    val line: Color,
    val track: Color,
    val usual: Color,
    val sleep: Color,
    val sleepFill: Color,
    val sleepInk: Color,
    val recovery: Color,
    val recoveryFill: Color,
    val recoveryInk: Color,
    val activity: Color,
    val activityFill: Color,
    val activityInk: Color,
    val stageLight: Color,
    val stageDeep: Color,
    val stageDream: Color,
    val awake: Color,
    val heart: Color,
    val heartSoft: Color,
    val bad: Color,
    val skyGood: Color,
    val skyOkay: Color,
    val skyLow: Color,
    val skyNone: Color,
    val sun: Color,
    val hill: Color,
    /** Links, switches and icons on the older screens. */
    val accent: Color,
    val onAccent: Color,
    val dark: Boolean,
) {
    /** Text on [sun]. Black reads on both the gold and the lighter dark-mode red, white on the deep red. */
    val onSun: Color get() = if (sun.luminance() > 0.24f) Color(0xFF1A1206) else Color.White

    /** The same theme in the older screens' vocabulary, so they change colour along with ours. */
    internal val tokens: PaletteTokens by lazy { toTokens(this) }
}

private val GreenLight = LookColors(
    bg = Color(0xFFEDF5EE), ink = Color(0xFF12362B), dim = Color(0xFF48655A),
    card = Color(0xFFFFFFFF), line = Color(0xFFD9E7DC), track = Color(0xFFDCEBE0),
    usual = Color(0xFFA5CCB2), sleep = Color(0xFFC9E6D0), sleepFill = Color(0xFF8FCAA2),
    sleepInk = Color(0xFF0B2E23), recovery = Color(0xFFFFD9D1), recoveryFill = Color(0xFFFFA796),
    recoveryInk = Color(0xFF3D0B03), activity = Color(0xFFFFEAC4), activityFill = Color(0xFFFFCB66),
    activityInk = Color(0xFF382300), stageLight = Color(0xFF7DBD92), stageDeep = Color(0xFF1F6B4C),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFE93F27),
    heartSoft = Color(0xFFFFB3A4), bad = Color(0xFFD63520), skyGood = Color(0xFFFFC0CB),
    skyOkay = Color(0xFFFFD3A1), skyLow = Color(0xFFCFB3CC), skyNone = Color(0xFFB9CBBF),
    sun = Color(0xFFE93F27), hill = Color(0xFF2F7D5B), accent = Color(0xFF1F6B4C),
    onAccent = Color(0xFFFFFFFF), dark = false,
)

private val GreenDark = LookColors(
    bg = Color(0xFF0A1A14), ink = Color(0xFFECF6EF), dim = Color(0xFFA2BDAE),
    card = Color(0xFF132A21), line = Color(0xFF24443A), track = Color(0xFF24443A),
    usual = Color(0xFF477F65), sleep = Color(0xFF18412F), sleepFill = Color(0xFF2E6D4E),
    sleepInk = Color(0xFFE0F4E6), recovery = Color(0xFF43201F), recoveryFill = Color(0xFF8A3628),
    recoveryInk = Color(0xFFFFE6E0), activity = Color(0xFF40300A), activityFill = Color(0xFF8A6508),
    activityInk = Color(0xFFFFF3DA), stageLight = Color(0xFFA6DCB5), stageDeep = Color(0xFF4A9A70),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFFF836C),
    heartSoft = Color(0xFF82402F), bad = Color(0xFFFF836C), skyGood = Color(0xFF86405F),
    skyOkay = Color(0xFF9A5340), skyLow = Color(0xFF51446C), skyNone = Color(0xFF31493F),
    sun = Color(0xFFFF5B3E), hill = Color(0xFF2C6F52), accent = Color(0xFFA6DCB5),
    onAccent = Color(0xFF0A1A14), dark = true,
)

private val PlumLight = LookColors(
    bg = Color(0xFFFBF0F3), ink = Color(0xFF3A1531), dim = Color(0xFF76506B),
    card = Color(0xFFFFFFFF), line = Color(0xFFF0DDE4), track = Color(0xFFF3E0E7),
    usual = Color(0xFFDCAEC4), sleep = Color(0xFFEAD3EA), sleepFill = Color(0xFFCFA6D2),
    sleepInk = Color(0xFF35122F), recovery = Color(0xFFFFD9D1), recoveryFill = Color(0xFFFFA796),
    recoveryInk = Color(0xFF3D0B03), activity = Color(0xFFFFEAC4), activityFill = Color(0xFFFFCB66),
    activityInk = Color(0xFF382300), stageLight = Color(0xFFC08FC4), stageDeep = Color(0xFF74357A),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFE93F27),
    heartSoft = Color(0xFFFFB3A4), bad = Color(0xFFD63520), skyGood = Color(0xFFFFB9C6),
    skyOkay = Color(0xFFFFD3A1), skyLow = Color(0xFFC9B4DC), skyNone = Color(0xFFCDBDCB),
    sun = Color(0xFFE93F27), hill = Color(0xFF8B4A86), accent = Color(0xFF74357A),
    onAccent = Color(0xFFFFFFFF), dark = false,
)

private val PlumDark = LookColors(
    bg = Color(0xFF1B0C1A), ink = Color(0xFFFBEEF4), dim = Color(0xFFC7A9BD),
    card = Color(0xFF2C162A), line = Color(0xFF472942), track = Color(0xFF472942),
    usual = Color(0xFF855075), sleep = Color(0xFF45234A), sleepFill = Color(0xFF74437A),
    sleepInk = Color(0xFFF8E6F8), recovery = Color(0xFF43201F), recoveryFill = Color(0xFF8A3628),
    recoveryInk = Color(0xFFFFE6E0), activity = Color(0xFF40300A), activityFill = Color(0xFF8A6508),
    activityInk = Color(0xFFFFF3DA), stageLight = Color(0xFFDEB5E0), stageDeep = Color(0xFFA165A8),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFFF836C),
    heartSoft = Color(0xFF82402F), bad = Color(0xFFFF836C), skyGood = Color(0xFF86405F),
    skyOkay = Color(0xFF9A5340), skyLow = Color(0xFF4A406E), skyNone = Color(0xFF4B3A4A),
    sun = Color(0xFFFF5B3E), hill = Color(0xFF74407A), accent = Color(0xFFDEB5E0),
    onAccent = Color(0xFF1B0C1A), dark = true,
)

private val BlueLight = LookColors(
    bg = Color(0xFFF1F5FB), ink = Color(0xFF142C4F), dim = Color(0xFF4D6385),
    card = Color(0xFFFFFFFF), line = Color(0xFFDFE7F2), track = Color(0xFFE3EBF6),
    usual = Color(0xFFB3C9E8), sleep = Color(0xFFCFDFF4), sleepFill = Color(0xFF9CBFE9),
    sleepInk = Color(0xFF0D2140), recovery = Color(0xFFFFD9D1), recoveryFill = Color(0xFFFFA796),
    recoveryInk = Color(0xFF3D0B03), activity = Color(0xFFFFEAC4), activityFill = Color(0xFFFFCB66),
    activityInk = Color(0xFF382300), stageLight = Color(0xFF84AEE2), stageDeep = Color(0xFF3563A8),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFE93F27),
    heartSoft = Color(0xFFFFB3A4), bad = Color(0xFFD63520), skyGood = Color(0xFFFFC0CB),
    skyOkay = Color(0xFFFFD3A1), skyLow = Color(0xFFCFB3CC), skyNone = Color(0xFFB4C3D8),
    sun = Color(0xFFE93F27), hill = Color(0xFF3B72AC), accent = Color(0xFF3563A8),
    onAccent = Color(0xFFFFFFFF), dark = false,
)

private val BlueDark = LookColors(
    bg = Color(0xFF0A1424), ink = Color(0xFFEDF3FC), dim = Color(0xFFA3B5D0),
    card = Color(0xFF14233B), line = Color(0xFF263A5A), track = Color(0xFF263A5A),
    usual = Color(0xFF4A6B9C), sleep = Color(0xFF1A3459), sleepFill = Color(0xFF365C94),
    sleepInk = Color(0xFFE3EEFC), recovery = Color(0xFF43201F), recoveryFill = Color(0xFF8A3628),
    recoveryInk = Color(0xFFFFE6E0), activity = Color(0xFF40300A), activityFill = Color(0xFF8A6508),
    activityInk = Color(0xFFFFF3DA), stageLight = Color(0xFFA9C8EF), stageDeep = Color(0xFF5585CF),
    stageDream = Color(0xFFFF836C), awake = Color(0xFFFFC04F), heart = Color(0xFFFF836C),
    heartSoft = Color(0xFF82402F), bad = Color(0xFFFF836C), skyGood = Color(0xFF86405F),
    skyOkay = Color(0xFF9A5340), skyLow = Color(0xFF51446C), skyNone = Color(0xFF2F425F),
    sun = Color(0xFFFF5B3E), hill = Color(0xFF2F5F97), accent = Color(0xFFA9C8EF),
    onAccent = Color(0xFF0A1424), dark = true,
)

private val GoldLight = LookColors(
    bg = Color(0xFFF1F1F3), ink = Color(0xFF1B1C1F), dim = Color(0xFF5F6168),
    card = Color(0xFFFFFFFF), line = Color(0xFFE2E2E6), track = Color(0xFFE6E6EA),
    usual = Color(0xFFBCBDC5), sleep = Color(0xFFDFE0E4), sleepFill = Color(0xFFB9BCC4),
    sleepInk = Color(0xFF1B1C1F), recovery = Color(0xFFF5E8C8), recoveryFill = Color(0xFFE0C075),
    recoveryInk = Color(0xFF33260A), activity = Color(0xFFF4DFD3), activityFill = Color(0xFFDFA98C),
    activityInk = Color(0xFF3A1D0E), stageLight = Color(0xFFA5A9B2), stageDeep = Color(0xFF4A4E56),
    stageDream = Color(0xFFCC9C3A), awake = Color(0xFFB3663B), heart = Color(0xFFA67A1E),
    heartSoft = Color(0xFFE0C075), bad = Color(0xFFB3663B), skyGood = Color(0xFFF3DFB0),
    skyOkay = Color(0xFFE2DFD8), skyLow = Color(0xFFCDCED5), skyNone = Color(0xFFD9DADD),
    sun = Color(0xFFC48C1F), hill = Color(0xFF55585F), accent = Color(0xFF8A6417),
    onAccent = Color(0xFFFFFFFF), dark = false,
)

private val GoldDark = LookColors(
    bg = Color(0xFF0B0B0C), ink = Color(0xFFF5F3EE), dim = Color(0xFFAEABA4),
    card = Color(0xFF19191B), line = Color(0xFF2E2E31), track = Color(0xFF303034),
    usual = Color(0xFF626268), sleep = Color(0xFF232326), sleepFill = Color(0xFF585C65),
    sleepInk = Color(0xFFF1F2F4), recovery = Color(0xFF232326), recoveryFill = Color(0xFF6E5019),
    recoveryInk = Color(0xFFFDF0CF), activity = Color(0xFF232326), activityFill = Color(0xFF70422A),
    activityInk = Color(0xFFFFE9DD), stageLight = Color(0xFFCED1D7), stageDeep = Color(0xFF80858F),
    stageDream = Color(0xFFE0B95F), awake = Color(0xFFC9764A), heart = Color(0xFFE0B95F),
    heartSoft = Color(0xFF6E5019), bad = Color(0xFFC9764A), skyGood = Color(0xFF38332A),
    skyOkay = Color(0xFF2E2D2D), skyLow = Color(0xFF26282E), skyNone = Color(0xFF202022),
    sun = Color(0xFFE6BD5E), hill = Color(0xFF5B5C62), accent = Color(0xFFE0B95F),
    onAccent = Color(0xFF1D1503), dark = true,
)

/** The colour themes people can pick, each with a light and a dark version. */
enum class Look(
    val storageValue: String,
    @StringRes val labelRes: Int,
    val light: LookColors,
    val dark: LookColors,
) {
    GREEN("green", R.string.look_green, GreenLight, GreenDark),
    PLUM("plum", R.string.look_plum, PlumLight, PlumDark),
    BLUE("blue", R.string.look_blue, BlueLight, BlueDark),
    GOLD("gold", R.string.look_gold, GoldLight, GoldDark);

    fun colors(dark: Boolean): LookColors = if (dark) this.dark else light

    companion object {
        fun fromStorage(raw: String?): Look = entries.firstOrNull { it.storageValue == raw } ?: GREEN
    }
}

/** The chosen theme, and the colours on screen right now. [OpmaxTheme] keeps [colors] up to date. */
object LookStore {
    private const val KEY = "noop.look"

    var look by mutableStateOf(Look.GREEN)
        private set

    var colors by mutableStateOf(GreenLight)
        internal set

    fun load(context: Context) {
        look = Look.fromStorage(OpmaxPrefs.of(context).getString(KEY, null))
    }

    fun set(context: Context, value: Look) {
        look = value
        OpmaxPrefs.of(context).edit().putString(KEY, value.storageValue).apply()
    }
}

private fun toTokens(c: LookColors): PaletteTokens {
    val base = if (c.dark) DarkTokens else LightTokens
    // Amber is unreadable as text on white, so light themes keep the older screens' darker amber.
    val amber = if (c.dark) c.awake else base.effortColor
    val sleep = if (c.dark) c.stageLight else c.stageDeep
    return base.copy(
        surfaceBase = c.bg, surfaceRaised = c.card, surfaceOverlay = c.card, surfaceInset = c.track,
        hairline = c.line, hairlineStrong = c.usual,
        textPrimary = c.ink, textSecondary = c.dim, textTertiary = c.dim,
        accent = c.accent, accentHover = c.accent, accentMuted = c.sleep, focusRing = c.accent,
        recovery000 = c.bad, recovery030 = c.bad, recovery055 = amber, recovery078 = sleep, recovery100 = sleep,
        sleepAwake = c.awake, sleepLight = c.stageLight, sleepDeep = c.stageDeep, sleepREM = c.stageDream,
        statusPositive = sleep, statusWarning = amber, statusCritical = c.bad,
        metricCyan = sleep, metricPurple = c.hill, metricAmber = amber, metricRose = c.heart,
        chargeColor = c.heart, chargeDeep = c.recoveryFill, chargeBright = c.stageDream, chargeGlow = c.heart,
        effortColor = amber, effortGlow = amber,
        restColor = sleep, restDeep = c.stageDeep, restBright = c.stageLight, restGlow = sleep,
        stressColor = amber, stressDeep = c.stageLight, stressBright = c.bad, stressGlow = amber,
        scenicCenter = c.bg, scenicEdge = c.bg, scenicStar = c.usual,
        cardFillTop = c.card, cardFillBottom = c.card,
        gold = c.accent, goldLight = c.accent, goldDeep = c.accent, goldDeepText = c.onAccent,
        heroFill = c.card, heroBorder = c.line,
    )
}
