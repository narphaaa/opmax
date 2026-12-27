package com.opmax.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.opmax.R

/** What changed, newest first and nothing above it. Drawn over the app one time after an update, and from Settings, About. */
@Composable
fun WhatsNewPage(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var earlier by rememberSaveable { mutableStateOf(false) }
    // A Surface, so taps don't fall through to the app underneath.
    Surface(Modifier.fillMaxSize(), color = LookStore.colors.bg) {
        Column(Modifier.systemBarsPadding()) {
            Column(Modifier.weight(1f)) {
                HomePage {
                    val newest = AppChangelog.releases.first()
                    HomeTitle(newest.name(), newest.title)
                    ReleaseCard(newest)
                    if (earlier) {
                        AppChangelog.releases.drop(1).forEach {
                            HomeSection(it.title)
                            ReleaseCard(it)
                        }
                    } else {
                        HomeLink(stringResource(R.string.l10n_updates_inbox_screen_earlier_13f7aee7), onClick = { earlier = true })
                    }
                }
            }
            HomeButton(
                stringResource(R.string.l10n_whats_new_sheet_got_it_5b8027fa),
                onClick = onClose,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
private fun AppChangelog.Release.name(): String =
    stringResource(R.string.l10n_whats_new_sheet_opmax_appchangelog_current_version_05dae27c, version)

@Composable
private fun ReleaseCard(release: AppChangelog.Release) = HomeRows(
    release.items.map { item ->
        {
            val (title, detail) = headline(item)
            HomeRow(title, detail, leading = { RowIcon(Icons.Rounded.Check) })
        }
    },
)

/** "New widgets: in your theme." is a title and a line under it. One without a colon is only a title. */
internal fun headline(item: String): Pair<String, String?> {
    val at = item.indexOf(": ")
    return if (at < 0) item to null else item.take(at) to item.drop(at + 2)
}
