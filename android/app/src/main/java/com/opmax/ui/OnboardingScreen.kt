package com.opmax.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.BuildConfig
import com.opmax.R
import com.opmax.analytics.Baselines
import com.opmax.ble.BackgroundHealth
import com.opmax.ble.LiveState
import com.opmax.data.DataBackup
import com.opmax.ingest.WhoopCsvImporter
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SetupStep { WELCOME, STRAP, GOALS, YOU, OVERNIGHT, READY }

/** First run: six short steps. Everything except the welcome can be skipped and changed later. */
@Composable
fun OnboardingScreen(viewModel: AppViewModel, onFinished: () -> Unit) {
    // Saved, so turning the phone does not send anyone back to the start.
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = SetupStep.entries[index]
    val next = { index = (index + 1).coerceAtMost(SetupStep.entries.lastIndex) }
    val back = { index = (index - 1).coerceAtLeast(0) }
    BackHandler(enabled = index > 0, onBack = back)

    Column(
        Modifier.fillMaxSize().background(LookStore.colors.bg).statusBarsPadding().navigationBarsPadding(),
    ) {
        Progress(index, onBack = back)
        key(step) {
            when (step) {
                SetupStep.WELCOME -> WelcomeStep(next)
                SetupStep.STRAP -> StrapStep(viewModel, next)
                SetupStep.GOALS -> GoalStep(next)
                SetupStep.YOU -> YouStep(next)
                SetupStep.OVERNIGHT -> OvernightStep(next)
                SetupStep.READY -> ReadyStep(viewModel) {
                    // The strap may have connected during setup. Only now does it get its ongoing notification.
                    viewModel.promoteBackgroundConnectionIfActive()
                    onFinished()
                }
            }
        }
    }
}

@Composable
private fun Progress(index: Int, onBack: () -> Unit) {
    val c = LookStore.colors
    val total = SetupStep.entries.size
    val label = stringResource(R.string.setup_progress, index + 1, total)
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index > 0) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.setup_back), onBack)
        else Spacer(Modifier.size(width = 6.dp, height = 48.dp))
        Row(
            Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(total) {
                Box(Modifier.weight(1f).height(6.dp).background(if (it <= index) c.ink else c.track, RoundedCornerShape(3.dp)))
            }
        }
    }
}

/** A title, the step itself, and its buttons kept in reach at the bottom. */
@Composable
private fun StepPage(
    title: String,
    primary: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                title,
                style = HomeType.title(30),
                color = LookStore.colors.ink,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).semantics { heading() },
            )
            content()
        }
        HomeButton(primary, onPrimary, Modifier.padding(top = 8.dp), enabled = primaryEnabled)
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
            if (secondary != null) HomeLink(secondary, onSecondary)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = HomeType.body, color = LookStore.colors.dim, modifier = Modifier.padding(horizontal = 8.dp))
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    StepPage(stringResource(R.string.setup_welcome), stringResource(R.string.setup_start), onNext) {
        HomeCard {
            Sunrise(80.0, 0.35f, height = 230.dp)
            Text(
                stringResource(R.string.setup_promise),
                style = HomeType.title(28),
                color = LookStore.colors.ink,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            )
        }
        HomeRows(
            listOf(
                {
                    HomeRow(
                        stringResource(R.string.setup_private), stringResource(R.string.setup_private_detail),
                        leading = { RowIcon(Icons.Rounded.Lock) },
                    )
                },
                {
                    HomeRow(
                        stringResource(R.string.setup_own_strap), stringResource(R.string.setup_own_strap_detail),
                        leading = { RowIcon(Icons.Rounded.Watch) },
                    )
                },
            ),
        )
    }
}

internal enum class StrapSetup { IDLE, LOOKING, PAIRING, NOT_PAIRED, LIVE_ONLY, READY }

/** [LiveState.bonded] alone can mean live heart rate without the pairing that lets saved nights copy across. */
internal fun strapSetup(live: LiveState): StrapSetup = when {
    live.encryptedBond -> StrapSetup.READY
    live.bonded -> StrapSetup.LIVE_ONLY
    live.connected -> StrapSetup.PAIRING
    live.scanning || live.connecting -> StrapSetup.LOOKING
    live.reconnectGuide != null -> StrapSetup.NOT_PAIRED
    else -> StrapSetup.IDLE
}

@Composable
private fun StrapStep(viewModel: AppViewModel, onNext: () -> Unit) {
    val live by viewModel.live.collectAsStateWithLifecycle()
    val state = strapSetup(live)
    val find = rememberRequestScan { viewModel.connect(promoteService = false) }
    val linked = state == StrapSetup.READY || state == StrapSetup.LIVE_ONLY
    val demo = BuildConfig.ENABLE_DEMO
    val canGoOn = linked || demo
    val canLook = state == StrapSetup.IDLE || state == StrapSetup.NOT_PAIRED

    StepPage(
        title = stringResource(R.string.setup_strap),
        primary = stringResource(
            when {
                canGoOn -> R.string.setup_continue
                canLook -> R.string.setup_strap_find
                else -> R.string.setup_strap_looking
            },
        ),
        onPrimary = if (canGoOn) onNext else find,
        primaryEnabled = canGoOn || canLook,
        secondary = when {
            canGoOn -> null
            canLook -> stringResource(R.string.setup_strap_skip)
            else -> stringResource(R.string.setup_strap_later)
        },
        onSecondary = onNext,
    ) {
        HomeRows(
            listOf(
                R.string.setup_strap_wear to R.string.setup_strap_wear_detail,
                R.string.setup_strap_close to R.string.setup_strap_close_detail,
                R.string.setup_strap_bluetooth to R.string.setup_strap_bluetooth_detail,
            ).mapIndexed { i, (title, detail) ->
                { HomeRow(stringResource(title), stringResource(detail), leading = { RowNumber(i + 1) }) }
            },
        )
        val (title, detail) = when {
            demo -> R.string.setup_strap_demo to R.string.setup_strap_demo_detail
            linked && live.strapShared -> R.string.trouble_shared to R.string.trouble_shared_detail
            state == StrapSetup.READY -> R.string.setup_strap_ready to R.string.setup_strap_ready_detail
            state == StrapSetup.LIVE_ONLY -> R.string.setup_strap_partial to R.string.setup_strap_partial_detail
            state == StrapSetup.PAIRING -> R.string.setup_strap_pairing to R.string.setup_strap_pairing_detail
            state == StrapSetup.NOT_PAIRED -> R.string.setup_strap_not_paired to R.string.setup_strap_not_paired_detail
            state == StrapSetup.LOOKING -> R.string.setup_strap_searching to R.string.setup_strap_searching_detail
            else -> null to null
        }
        if (title != null && detail != null) {
            HomeCard {
                HomeRow(
                    stringResource(title),
                    stringResource(detail),
                    onClick = if (linked && live.strapShared) viewModel.ble::restartSync else null,
                    trailing = when {
                        linked && live.strapShared -> ({ OpenBadge() })
                        state == StrapSetup.READY -> ({ TickBadge() })
                        else -> null
                    },
                )
            }
        } else {
            // Bluetooth being off, or a phone without it, is explained here.
            live.statusNote?.let { HomeCard { HomeRow(it) } }
        }
    }
}

@Composable
private fun GoalStep(onNext: () -> Unit) {
    val context = LocalContext.current
    StepPage(
        title = stringResource(R.string.setup_goals),
        primary = stringResource(R.string.setup_continue),
        onPrimary = onNext,
        primaryEnabled = HomeGoalStore.goals.isNotEmpty(),
        secondary = stringResource(R.string.setup_goals_basics),
        onSecondary = {
            HomeGoalStore.set(context, listOf(HomeGoal.WATCH))
            onNext()
        },
    ) {
        GoalPicker { HomeGoalStore.set(context, it) }
    }
}

@Composable
private fun YouStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val profile = remember { ProfileStore.from(context.applicationContext) }
    // What has been answered so far. Until then the row says "Add", not the average the app would assume.
    var answered by rememberSaveable { mutableStateOf("") }
    var units by remember { mutableStateOf(UnitPrefs.system(context)) }
    val ages = remember { (13..100).toList() }
    val heights = remember { (120..230).toList() }
    val weights = remember { (60..500).map { it / 2.0 } }
    val sexes = listOf(
        "male" to stringResource(R.string.onboarding_male),
        "female" to stringResource(R.string.onboarding_female),
        "nonbinary" to stringResource(R.string.onboarding_other),
    )

    @Composable
    fun row(key: String, title: String, detail: String, value: () -> String, options: List<String>, selected: Int, save: (Int) -> Unit) {
        HomeRow(title, detail, trailing = {
            WheelPickerField(
                value = if (key in answered) value() else stringResource(R.string.setup_add),
                accessibility = title,
                options = options,
                selectedIndex = selected.coerceAtLeast(0),
                dialogTitle = title,
                onSelected = {
                    save(it)
                    answered = answered.replace(key, "") + key
                },
            )
        })
    }

    StepPage(
        title = stringResource(R.string.setup_you),
        primary = stringResource(R.string.setup_continue),
        onPrimary = onNext,
        secondary = stringResource(R.string.setup_skip),
        onSecondary = onNext,
    ) {
        HomeChoice(
            options = listOf(UnitSystem.METRIC, UnitSystem.IMPERIAL),
            selected = units,
            label = { stringResource(if (it == UnitSystem.METRIC) R.string.onboarding_metric else R.string.onboarding_imperial) },
            onSelect = {
                units = it
                OpmaxPrefs.setUnitSystem(context, it)
            },
        )
        HomeRows(
            listOf(
                {
                    row(
                        "a", stringResource(R.string.setup_age), stringResource(R.string.setup_age_detail),
                        { profile.age.toString() }, ages.map { "$it" }, ages.indexOf(profile.age),
                    ) { profile.setAge(ages[it]) }
                },
                {
                    row(
                        "h", stringResource(R.string.setup_height), stringResource(R.string.setup_calories_detail),
                        { UnitFormatter.heightFromCentimeters(profile.heightCm, units) },
                        heights.map { UnitFormatter.heightFromCentimeters(it.toDouble(), units) },
                        heights.indices.minBy { abs(heights[it] - profile.heightCm) },
                    ) { profile.heightCm = heights[it].toDouble() }
                },
                {
                    row(
                        "w", stringResource(R.string.setup_weight), stringResource(R.string.setup_calories_detail),
                        { UnitFormatter.massFromKilograms(profile.weightKg, units) },
                        weights.map { UnitFormatter.massFromKilograms(it, units) },
                        weights.indices.minBy { abs(weights[it] - profile.weightKg) },
                    ) { profile.weightKg = weights[it] }
                },
                {
                    row(
                        "s", stringResource(R.string.setup_sex), stringResource(R.string.setup_calories_detail),
                        { sexes.firstOrNull { it.first == profile.sex }?.second.orEmpty() },
                        sexes.map { it.second }, sexes.indexOfFirst { it.first == profile.sex },
                    ) { profile.sex = sexes[it].first }
                },
            ),
        )
        Hint(stringResource(R.string.setup_you_private))
    }
}

@Composable
private fun OvernightStep(onNext: () -> Unit) {
    val context = LocalContext.current
    var exempt by remember { mutableStateOf(BackgroundHealth.isBatteryExempt(context)) }
    LifecycleResumeEffect(Unit) {
        exempt = BackgroundHealth.isBatteryExempt(context)
        onPauseOrDispose { }
    }
    val strict = remember { BackgroundHealth.isAggressiveVendor() }
    val autostart = remember { BackgroundHealth.oemAutostartIntent(context) }
    var morning by rememberSaveable { mutableStateOf(true) }
    fun finish() {
        OpmaxPrefs.setMorningReportEnabled(context, morning)
        onNext()
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }

    StepPage(
        title = stringResource(R.string.setup_overnight),
        primary = stringResource(R.string.setup_continue),
        onPrimary = {
            val ask = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (ask) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else finish()
        },
    ) {
        Hint(
            if (strict) stringResource(R.string.setup_overnight_strict, Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
            else stringResource(R.string.setup_overnight_normal),
        )
        HomeRows(
            buildList<@Composable () -> Unit> {
                add {
                    HomeRow(
                        stringResource(R.string.setup_battery),
                        if (exempt) stringResource(R.string.setup_done) else null,
                        trailing = {
                            if (exempt) TickBadge()
                            else HomeLink(stringResource(R.string.setup_allow), {
                                openFirst(
                                    context,
                                    BackgroundHealth.batteryExemptionIntent(context),
                                    BackgroundHealth.appBatterySettingsIntent(context),
                                )
                            })
                        },
                    )
                }
                if (strict) {
                    // Android gives apps no way to check these two, so they never claim to be done.
                    add {
                        HomeRow(
                            stringResource(R.string.setup_autostart),
                            stringResource(R.string.setup_autostart_detail),
                            trailing = {
                                HomeLink(stringResource(R.string.setup_open), {
                                    openFirst(context, autostart, BackgroundHealth.appBatterySettingsIntent(context))
                                })
                            },
                        )
                    }
                    add { HomeRow(stringResource(R.string.setup_lock), stringResource(R.string.setup_lock_detail)) }
                }
            },
        )
        HomeCard {
            HomeRow(
                stringResource(R.string.setup_morning),
                stringResource(R.string.setup_morning_detail),
                trailing = { Switch(checked = morning, onCheckedChange = { morning = it }) },
            )
        }
    }
}

/** Phone makers move and lock these pages, so try each one until something opens. */
internal fun openFirst(context: Context, vararg intents: Intent?) {
    for (intent in intents.filterNotNull()) if (runCatching { context.startActivity(intent) }.isSuccess) return
}

@Composable
private fun ReadyStep(viewModel: AppViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.setup_import_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                result = if (withContext(Dispatchers.IO) { DataBackup.isBackup(context, uri) }) {
                    // They picked this file themselves, so its size is no reason to refuse it.
                    when (val restored = restoreBackup(context, uri, allowOversize = true) { OpmaxPrefs.setOnboarded(context) }) {
                        is DataBackup.ImportResult.Failed -> restored.message
                        is DataBackup.ImportResult.TooLarge -> restored.message
                        is DataBackup.ImportResult.NeedsRestart -> null
                    }
                } else {
                    val summary = withContext(Dispatchers.IO) {
                        runCatching { WhoopCsvImporter.importZip(context, uri, viewModel.repo) }.getOrNull()
                    }
                    if (summary != null) emitImportTrace(context, viewModel, summary)
                    // An empty result is a file that was neither, so say which files do work.
                    summary?.takeIf { it.counts.isNotEmpty() }?.message ?: failed
                }
                busy = false
            }
        }
    }

    StepPage(
        title = stringResource(R.string.setup_ready),
        primary = stringResource(if (busy) R.string.setup_importing else R.string.setup_finish),
        onPrimary = onDone,
        primaryEnabled = !busy,
        secondary = if (busy) null else stringResource(R.string.setup_import),
        onSecondary = { picker.launch(arrayOf("*/*")) },
    ) {
        HomeCard {
            Sunrise(20.0, 0.3f, height = 160.dp)
            Text(
                stringResource(R.string.setup_ready_line),
                style = HomeType.title(26),
                color = LookStore.colors.ink,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            )
        }
        HomeRows(
            listOf(
                {
                    HomeRow(
                        stringResource(R.string.setup_tomorrow), stringResource(R.string.setup_tomorrow_detail),
                        leading = { RowNumber(1) },
                    )
                },
                {
                    val nights = Baselines.minNightsSeed
                    HomeRow(
                        pluralStringResource(R.plurals.setup_after_nights, nights, nights),
                        stringResource(R.string.setup_after_nights_detail),
                        leading = { RowNumber(nights) },
                    )
                },
                {
                    val nights = Baselines.minNightsTrust
                    HomeRow(
                        pluralStringResource(R.plurals.setup_after_nights, nights, nights),
                        stringResource(R.string.setup_after_weeks_detail),
                        leading = { RowNumber(nights) },
                    )
                },
            ),
        )
        result?.let { HomeCard { HomeRow(it) } }
    }
}
