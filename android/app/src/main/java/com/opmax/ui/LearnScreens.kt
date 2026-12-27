package com.opmax.ui

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HotTub
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KingBed
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Sick
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.R
import com.opmax.data.DailyMetric
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

// The parts of Opmax that get to know you: the diary, what helps you, the one thing worth knowing today, and
// last week. The sums are in LearnLogic.

/** What the diary asks about, and whether Today asks at all. */
internal object DiaryStore {
    private const val KEY = "noop.diaryAsks"
    private const val SEEN_RECAP = "noop.recapSeen"

    var asks by mutableStateOf<List<String>>(emptyList())
        private set

    var onToday by mutableStateOf(true)
        private set

    /** The Monday of the last weekly look back that was opened. */
    var seenRecap by mutableStateOf("")
        private set

    fun load(context: Context) {
        val prefs = OpmaxPrefs.of(context)
        asks = decode(prefs.getString(KEY, null)) ?: DiaryTag.usual.map { it.question }
        onToday = OpmaxPrefs.journalReminderEnabled(context)
        seenRecap = prefs.getString(SEEN_RECAP, "").orEmpty()
    }

    fun setAsks(context: Context, value: List<String>) {
        asks = value
        OpmaxPrefs.of(context).edit().putString(KEY, JSONArray(value).toString()).apply()
    }

    fun setOnToday(context: Context, value: Boolean) {
        onToday = value
        OpmaxPrefs.setJournalReminderEnabled(context, value)
    }

    fun setSeenRecap(context: Context, monday: LocalDate) {
        seenRecap = monday.toString()
        OpmaxPrefs.of(context).edit().putString(SEEN_RECAP, seenRecap).apply()
    }

    internal fun decode(raw: String?): List<String>? = raw?.let {
        runCatching { JSONArray(it).let { list -> List(list.length()) { i -> list.getString(i) } } }.getOrNull()
    }
}

/** Half a year: long enough to see a pattern, short enough that it is still about you now. */
private const val LEARN_DAYS = 180

/** Null while it is being worked out. */
@Composable
internal fun rememberLearned(viewModel: AppViewModel, days: List<DailyMetric>, sleepGoal: Double, saved: Int = 0): List<Learned>? {
    var learned by remember { mutableStateOf<List<Learned>?>(null) }
    LaunchedEffect(days, sleepGoal, saved) {
        if (days.isNotEmpty()) learned = withContext(Dispatchers.Default) {
            runCatching { loadLearned(viewModel, days, sleepGoal) }.getOrDefault(emptyList())
        }
    }
    return learned
}

private suspend fun loadLearned(viewModel: AppViewModel, days: List<DailyMetric>, sleepGoal: Double): List<Learned> {
    val since = LocalDate.now().minusDays(LEARN_DAYS.toLong()).toString()
    val recent = days.filter { it.day >= since }
    val zone = ZoneId.systemDefault()
    val bedtimes = consistencyNightSpans(viewModel.repo.allSleepSessionsUnion(viewModel.activeStrapId, days = LEARN_DAYS), limit = LEARN_DAYS)
        .associate { (from, to) -> localDayString(to) to minutesAfterNoon(Instant.ofEpochSecond(from).atZone(zone).toLocalTime()) }
    val answers = mergeJournalEntries(
        viewModel.repo.journal("my-whoop", since, "9999-12-31"),
        viewModel.repo.journal(JOURNAL_DEVICE_ID, since, "9999-12-31"),
    )
    val recovery = recent.mapNotNull { d -> d.recovery?.let { d.day to it } }.toMap()
    return learn(diaryCauses(answers) + automaticCauses(recent, bedtimes, sleepGoal), recovery)
}

// The one thing worth knowing

private class Said(val icon: ImageVector, val title: String, val detail: String)

@Composable
internal fun NoteCard(note: Note, onOpen: (Note) -> Unit) {
    val c = LookStore.colors
    val said = say(note)
    HomeCard(onClick = { onOpen(note) }) {
        HomeRow(
            said.title, said.detail,
            leading = {
                Box(Modifier.size(38.dp).background(c.sun, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(said.icon, contentDescription = null, tint = c.onSun, modifier = Modifier.size(22.dp))
                }
            },
            trailing = { OpenBadge() },
        )
    }
}

private fun statText(stat: NoteStat, value: Double): String = when (stat) {
    NoteStat.RECOVERY -> percentText(value)
    NoteStat.SLEEP -> homeDuration(value)
    NoteStat.HEART_VARIABILITY -> "${value.roundToInt()} ms"
    NoteStat.RESTING_HEART -> "${value.roundToInt()} bpm"
}

@Composable
private fun say(note: Note): Said = when (note) {
    is Note.Nights -> Said(Icons.Rounded.Star, stringResource(R.string.know_nights, note.count), stringResource(R.string.know_nights_detail))
    is Note.Best -> {
        val (since, ever) = when (note.stat) {
            NoteStat.RECOVERY -> R.string.know_best_recovery to R.string.know_best_recovery_ever
            NoteStat.SLEEP -> R.string.know_best_sleep to R.string.know_best_sleep_ever
            NoteStat.HEART_VARIABILITY -> R.string.know_best_hrv to R.string.know_best_hrv_ever
            NoteStat.RESTING_HEART -> R.string.know_best_rhr to R.string.know_best_rhr_ever
        }
        Said(Icons.Rounded.EmojiEvents, if (note.ever) stringResource(ever) else stringResource(since, note.days), statText(note.stat, note.value))
    }
    is Note.Bounce -> Said(
        Icons.AutoMirrored.Rounded.TrendingUp, stringResource(R.string.know_bounce),
        stringResource(R.string.know_bounce_detail, percentText(note.from.toDouble()), percentText(note.to.toDouble())),
    )
    is Note.OnGoal -> Said(Icons.Rounded.Flag, stringResource(R.string.know_on_goal, note.met, note.of), stringResource(R.string.know_on_goal_detail))
    is Note.Moving -> {
        val up = note.to > note.from
        val title = when (note.stat) {
            NoteStat.RECOVERY -> if (up) R.string.know_recovery_up else R.string.know_recovery_down
            NoteStat.SLEEP -> if (up) R.string.know_sleep_up else R.string.know_sleep_down
            NoteStat.HEART_VARIABILITY -> if (up) R.string.know_hrv_up else R.string.know_hrv_down
            NoteStat.RESTING_HEART -> if (up) R.string.know_rhr_up else R.string.know_rhr_down
        }
        Said(
            if (up) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown, stringResource(title),
            stringResource(R.string.know_moving_detail, statText(note.stat, note.to), statText(note.stat, note.from)),
        )
    }
    is Note.Found -> Said(
        Icons.Rounded.Lightbulb,
        stringResource(if (note.learned.effect == Effect.HELPS) R.string.know_helps else R.string.know_hurts, causeName(note.learned.key)),
        stringResource(R.string.know_found_detail, percentText(note.learned.with ?: 0.0), percentText(note.learned.without ?: 0.0)),
    )
}

/** The page that shows where a note came from. Null is the sleep page. */
internal fun Note.metricKey(): String? = when (this) {
    is Note.Best -> stat.metricKey()
    is Note.Moving -> stat.metricKey()
    is Note.Bounce -> HERO_CHARGE_METRIC_KEY
    is Note.Nights, is Note.OnGoal, is Note.Found -> null
}

private fun NoteStat.metricKey(): String? = when (this) {
    NoteStat.RECOVERY -> HERO_CHARGE_METRIC_KEY
    NoteStat.SLEEP -> null
    NoteStat.HEART_VARIABILITY -> "hrv"
    NoteStat.RESTING_HEART -> "rhr"
}

// The diary

@Composable
internal fun causeName(key: String): String = when (key) {
    CAUSE_LATE_NIGHT -> stringResource(R.string.cause_late)
    CAUSE_SLEEP_GOAL -> stringResource(R.string.cause_sleep)
    CAUSE_HARD_DAY -> stringResource(R.string.cause_hard)
    CAUSE_WEEKEND -> stringResource(R.string.cause_weekend)
    else -> DiaryTag.of(key)?.let { stringResource(it.labelRes) } ?: key
}

private fun causeIcon(key: String): ImageVector = when (key) {
    CAUSE_LATE_NIGHT -> Icons.Rounded.NightsStay
    CAUSE_SLEEP_GOAL -> Icons.Rounded.Flag
    CAUSE_HARD_DAY -> Icons.AutoMirrored.Rounded.DirectionsRun
    CAUSE_WEEKEND -> Icons.Rounded.Weekend
    else -> when (DiaryTag.of(key)) {
        DiaryTag.ALCOHOL -> Icons.Rounded.LocalBar
        DiaryTag.CAFFEINE -> Icons.Rounded.Coffee
        DiaryTag.LATE_MEAL -> Icons.Rounded.Restaurant
        DiaryTag.SCREEN -> Icons.Rounded.PhoneAndroid
        DiaryTag.STRESS -> Icons.Rounded.Psychology
        DiaryTag.READ -> Icons.AutoMirrored.Rounded.MenuBook
        DiaryTag.MAGNESIUM -> Icons.Rounded.Medication
        DiaryTag.SAUNA -> Icons.Rounded.HotTub
        DiaryTag.SHARED_BED -> Icons.Rounded.KingBed
        DiaryTag.ILL -> Icons.Rounded.Sick
        null -> Icons.Rounded.EditNote
    }
}

/**
 * Yesterday in a few taps. On Today it only shows until it has been answered. [always] keeps it, filled in, for
 * changing an answer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiaryCard(viewModel: AppViewModel, day: String, always: Boolean = false, onHelps: (() -> Unit)? = null, onSaved: () -> Unit = {}) {
    val c = LookStore.colors
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val asks = DiaryStore.asks
    // Null until it is known whether today has been answered, so the card never flashes up and disappears.
    var answered by remember(day) { mutableStateOf<Boolean?>(null) }
    var picked by rememberSaveable(day) { mutableStateOf<List<String>>(emptyList()) }
    var justSaved by remember(day) { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        val saved = runCatching { viewModel.repo.journal(JOURNAL_DEVICE_ID, day, day) }.getOrDefault(emptyList())
        if (saved.isNotEmpty()) picked = saved.filter { it.answeredYes }.map { it.question }
        answered = saved.isNotEmpty()
    }
    if (choosing) DiaryChoices { choosing = false }
    if (answered == null || answered == true && !justSaved && !always) return

    fun save() {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch {
            withContext(Dispatchers.IO) { viewModel.repo.upsertJournal(diaryAnswers(asks, picked.toSet(), day)) }
            answered = true
            justSaved = true
            onSaved()
        }
    }

    HomeCard(padding = 18.dp) {
        AnimatedContent(justSaved && !always, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "diary") { done ->
            if (done) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TickBadge(34.dp)
                    Text(stringResource(R.string.diary_saved), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
                    if (onHelps != null) HomeLink(stringResource(R.string.helps_title), onHelps)
                }
                return@AnimatedContent
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.diary_title), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f).semantics { heading() })
                    Box(
                        Modifier.size(48.dp).opens(CircleShape) { choosing = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.diary_choose), tint = c.dim, modifier = Modifier.size(22.dp)) }
                }
                FlowRow(
                    Modifier.padding(top = 4.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    asks.forEach { question ->
                        DiaryChip(question, question in picked) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            justSaved = false
                            picked = if (question in picked) picked - question else picked + question
                        }
                    }
                }
                val saved = always && justSaved
                HomeButton(
                    stringResource(if (saved) R.string.diary_saved else if (picked.isEmpty()) R.string.diary_none else R.string.diary_save),
                    ::save, enabled = asks.isNotEmpty() && !saved,
                )
            }
        }
    }
}

@Composable
private fun DiaryChip(question: String, on: Boolean, onToggle: () -> Unit) {
    val c = LookStore.colors
    val base by animateColorAsState(if (on) c.ink else c.track, tween(140))
    val ink by animateColorAsState(if (on) c.card else c.ink, tween(140))
    Row(
        Modifier
            .clip(CircleShape)
            .background(base)
            .toggleable(value = on, role = Role.Checkbox) { onToggle() }
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (on) Icons.Rounded.Check else causeIcon(question), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(causeName(question), style = HomeType.body.copy(fontWeight = FontWeight.Medium), color = ink)
    }
}

/** Which things the diary asks about. Anything can be added, and nothing already answered is ever lost. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DiaryChoices(onDismiss: () -> Unit) {
    val c = LookStore.colors
    val context = LocalContext.current
    val asks = DiaryStore.asks
    var own by rememberSaveable { mutableStateOf("") }
    // Something just switched off stays in the list, so a slip can be put right.
    var shown by rememberSaveable { mutableStateOf((DiaryTag.entries.map { it.question } + asks).distinct()) }
    fun add() {
        val name = own.trim().take(40)
        if (name.isEmpty()) return
        val question = DiaryTag.of(name)?.question ?: shown.firstOrNull { normJournalKey(it) == normJournalKey(name) } ?: name
        if (question !in shown) shown = shown + question
        if (question !in asks) DiaryStore.setAsks(context, asks + question)
        own = ""
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.ink,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.diary_choose), style = HomeType.title(24), color = c.ink, modifier = Modifier.semantics { heading() })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { question ->
                    DiaryChip(question, question in asks) {
                        DiaryStore.setAsks(context, if (question in asks) asks - question else shown.filter { it in asks || it == question })
                    }
                }
            }
            OutlinedTextField(
                own, { own = it },
                label = { Text(stringResource(R.string.diary_own)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = if (own.isBlank()) null else ({ HomeLink(stringResource(R.string.setup_add), ::add) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.diary_on_today), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
                Switch(checked = DiaryStore.onToday, onCheckedChange = { DiaryStore.setOnToday(context, it) })
            }
            HomeButton(stringResource(R.string.setup_done), onDismiss)
        }
    }
}

// What helps you

/** Recovery with and without everything we know about, clearest first. */
@Composable
fun HelpsScreen(viewModel: AppViewModel, onMore: () -> Unit) {
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val row = todaysRow(latestRow, logicalDayNow().toString(), LocalDate.now().toString())
    var saved by remember { mutableStateOf(0) }
    val learned = rememberLearned(viewModel, days, rememberSleepGoal(viewModel, row, days), saved)
    val c = LookStore.colors
    HomePage {
        HomeTitle(null, stringResource(R.string.helps_title), back = true)
        val known = learned.orEmpty().filter { it.effect != Effect.LEARNING }
        val clear = known.filter { it.effect == Effect.HELPS || it.effect == Effect.HURTS }
        val learning = learned.orEmpty().filter { it.effect == Effect.LEARNING }
        if (learned != null && known.isEmpty()) {
            HomeCard(padding = 20.dp) { Text(stringResource(R.string.helps_empty), style = HomeType.body, color = c.ink) }
        }
        if (clear.isNotEmpty()) {
            Text(stringResource(R.string.helps_measure), style = HomeType.body, color = c.dim, modifier = Modifier.padding(horizontal = 8.dp))
        }
        clear.forEach { Compared(it) }
        if (clear.isNotEmpty()) {
            Text(stringResource(R.string.helps_note), style = HomeType.small, color = c.dim, modifier = Modifier.padding(horizontal = 8.dp))
        }
        DiaryCard(viewModel, row?.day ?: logicalDayNow().toString(), always = true, onSaved = { saved++ })
        val unsure = known.filter { it.effect == Effect.UNSURE }
        if (unsure.isNotEmpty()) {
            HomeSection(stringResource(R.string.effect_unsure))
            Text(stringResource(R.string.effect_unsure_detail), style = HomeType.small, color = c.dim, modifier = Modifier.padding(horizontal = 8.dp))
            Pairs(unsure)
        }
        val same = known.filter { it.effect == Effect.SAME }
        if (same.isNotEmpty()) {
            HomeSection(stringResource(R.string.effect_same))
            Pairs(same)
        }
        if (learning.isNotEmpty()) {
            HomeSection(stringResource(R.string.helps_learning))
            HomeRows(learning.map { item -> { Learning(item) } })
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { HomeLink(stringResource(R.string.more_detail), onMore) }
    }
}

/** Both numbers in words, for the ones that don't earn a drawing. */
@Composable
private fun Pairs(items: List<Learned>) {
    HomeRows(items.map { item ->
        {
            HomeRow(
                causeName(item.key),
                stringResource(R.string.know_found_detail, percentText(item.with ?: 0.0), percentText(item.without ?: 0.0)),
                leading = { RowIcon(causeIcon(item.key)) },
            )
        }
    })
}

@Composable
private fun Compared(item: Learned) {
    val c = LookStore.colors
    HomeCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowIcon(causeIcon(item.key))
            Text(causeName(item.key), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
            val helps = item.effect == Effect.HELPS
            Tag(stringResource(if (helps) R.string.effect_helps else R.string.effect_hurts), if (helps) c.sleep else c.recovery, if (helps) c.sleepInk else c.recoveryInk)
        }
        Spacer(Modifier.height(14.dp))
        val fill = if (item.effect == Effect.HELPS) c.sleepFill else c.recoveryFill
        Side(stringResource(R.string.helps_with), item.with ?: 0.0, fill)
        Spacer(Modifier.height(10.dp))
        Side(stringResource(R.string.helps_without), item.without ?: 0.0, c.usual)
    }
}

@Composable
internal fun Tag(text: String, base: Color, ink: Color) {
    Text(
        text, style = HomeType.small.copy(fontWeight = FontWeight.SemiBold), color = ink,
        modifier = Modifier.clip(CircleShape).background(base).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** One named bar, out of a hundred percent. */
@Composable
private fun Side(name: String, recovery: Double, color: Color) {
    val c = LookStore.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, style = HomeType.small, color = c.dim, modifier = Modifier.weight(0.28f))
        Box(Modifier.weight(0.52f)) { ShareBar((recovery / 100).toFloat(), color) }
        Text(percentText(recovery), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(0.2f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun Learning(item: Learned) {
    val c = LookStore.colors
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowIcon(causeIcon(item.key))
            Text(causeName(item.key), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.home_nights, item.nights, 2 * NIGHTS_NEEDED), style = HomeType.small, color = c.dim)
        }
        ShareBar(item.nights / (2f * NIGHTS_NEEDED), c.usual)
    }
}

// Last week

@Composable
internal fun rememberRecap(viewModel: AppViewModel, days: List<DailyMetric>, sleepGoal: Double, monday: LocalDate): Recap? {
    var result by remember { mutableStateOf<Recap?>(null) }
    LaunchedEffect(days, sleepGoal, monday) {
        result = withContext(Dispatchers.Default) {
            runCatching {
                val zone = ZoneId.systemDefault()
                val workouts = viewModel.repo.workoutsUnion(
                    viewModel.activeStrapId, monday.minusWeeks(1).atStartOfDay(zone).toEpochSecond(), monday.plusWeeks(1).atStartOfDay(zone).toEpochSecond(),
                )
                recap(days, workouts, monday, sleepGoal, zone)
            }.getOrNull()
        }
    }
    return result
}

@androidx.annotation.StringRes
internal fun moodRes(mood: WeekMood): Int = when (mood) {
    WeekMood.BEST -> R.string.recap_best_week
    WeekMood.STRONG -> R.string.recap_strong
    WeekMood.STEADY -> R.string.recap_steady
    WeekMood.TOUGH -> R.string.recap_tough
}

@Composable
internal fun RecapRow(recap: Recap, onClick: () -> Unit) {
    HomeCard(onClick = onClick) {
        HomeRow(
            stringResource(R.string.recap_title), stringResource(moodRes(recap.mood)),
            leading = { RowIcon(Icons.Rounded.CalendarMonth) },
            trailing = { OpenBadge() },
        )
    }
}

/** Last week on one page, and one thing to try this week. */
@Composable
fun RecapScreen(viewModel: AppViewModel) {
    val c = LookStore.colors
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val row = todaysRow(latestRow, logicalDayNow().toString(), LocalDate.now().toString())
    val monday = lastMonday(logicalDayNow())
    val recap = rememberRecap(viewModel, days, rememberSleepGoal(viewModel, row, days), monday)
    var poster by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(recap) { if (recap != null) DiaryStore.setSeenRecap(context, monday) }

    val shareTitle = stringResource(R.string.recap_share)
    HomePage {
        HomeTitle(null, stringResource(R.string.recap_title), back = true) {
            if (recap != null) RoundButton(Icons.Rounded.IosShare, shareTitle) {
                val picture = RecapShare.captureCropped(view, poster) ?: return@RoundButton
                scope.launch { RecapShare.share(context, picture, monday.toString(), shareTitle) }
            }
        }
        if (recap == null) return@HomePage
        HomeCard(Modifier.onGloballyPositioned { poster = it.boundsInRoot() }) {
            Sunrise(recap.recovery, 0.3f, height = 150.dp)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Text(listOf(dayAndMonth(monday), dayAndMonth(monday.plusDays(6))).joinToString(" – "), style = HomeType.small, color = c.dim)
                Text(stringResource(moodRes(recap.mood)), style = HomeType.title(28), color = c.ink, modifier = Modifier.semantics { heading() })
            }
            RecapLine(
                HomeBand.SLEEP.icon, stringResource(R.string.home_sleep), homeDuration(recap.sleep), stringResource(R.string.avg_night),
                recap.sleepBefore?.let { than(gap(recap.sleep, it)) { by -> homeDuration(by) } },
            )
            recap.recovery?.let { now ->
                RecapLine(
                    HomeBand.RECOVERY.icon, stringResource(R.string.home_recovery), percentText(now), stringResource(R.string.avg_average),
                    recap.recoveryBefore?.let { before ->
                        val by = gap(now, before)
                        when {
                            by > 0 -> stringResource(R.string.recap_up, percentText(before))
                            by < 0 -> stringResource(R.string.recap_down, percentText(before))
                            else -> stringResource(R.string.workout_time_same)
                        }
                    },
                )
            }
            if (recap.goalDays.second > 0) {
                RecapLine(
                    HomeBand.ACTIVITY.icon, stringResource(R.string.home_activity),
                    stringResource(R.string.recap_days, recap.goalDays.first, recap.goalDays.second), "", stringResource(R.string.recap_on_goal),
                )
            }
            if (recap.workoutMin > 0 || recap.workoutBefore > 0) {
                RecapLine(
                    Icons.Rounded.EmojiEvents, stringResource(R.string.nav_workouts), homeDuration(recap.workoutMin), "",
                    than(gap(recap.workoutMin, recap.workoutBefore)) { by -> homeDuration(by) },
                )
            }
            recap.bestDay?.let { (day, value) ->
                RecapLine(
                    Icons.Rounded.Star, stringResource(R.string.recap_best_day),
                    day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()), "", stringResource(R.string.recap_best_day_detail, percentText(value)),
                )
            }
            if (recap.goodWeeks > 1) {
                Text(
                    stringResource(R.string.recap_run, recap.goodWeeks), style = HomeType.strong, color = c.ink,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        HomeSection(stringResource(R.string.recap_next))
        HomeCard {
            HomeRow(
                when (val next = recap.next) {
                    is NextStep.SleepMore -> stringResource(R.string.next_sleep, homeDuration(next.minutes.toDouble()))
                    NextStep.MoveMore -> stringResource(R.string.next_move)
                    NextStep.KeepGoing -> stringResource(R.string.next_keep)
                },
                leading = {
                    RowIcon(
                        when (recap.next) {
                            is NextStep.SleepMore -> HomeBand.SLEEP.icon
                            NextStep.MoveMore -> HomeBand.ACTIVITY.icon
                            NextStep.KeepGoing -> Icons.Rounded.Check
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun than(by: Double, show: (Double) -> String): String = when {
    by > 0 -> stringResource(R.string.workout_time_more, show(by))
    by < 0 -> stringResource(R.string.workout_time_less, show(abs(by)))
    else -> stringResource(R.string.workout_time_same)
}

@Composable
private fun RecapLine(icon: ImageVector, name: String, value: String, unit: String, note: String?) {
    val c = LookStore.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(name, style = HomeType.small, color = c.dim)
            BigNumber(value, unit, 22)
            if (note != null) Text(note, style = HomeType.small, color = c.dim)
        }
    }
}
