package com.meteor.memory.ui.about

import android.content.Context
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteor.memory.R
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorEmptyState
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.LocalAccents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Second-level changelog page: one clickable row per version, newest first as
 * ordered in `changelog.md`.
 */
@Composable
fun ChangelogScreen(
    onOpenVersion: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accents = LocalAccents.current
    val versions = rememberChangelog(context)

    AboutPage(
        title = stringResource(R.string.about_changelog),
        onBack = onBack,
        modifier = modifier,
    ) {
        if (versions.isEmpty()) {
            item {
                MeteorEmptyState(
                    title = stringResource(R.string.about_changelog_empty),
                    body = stringResource(R.string.about_changelog_empty_body),
                    accent = accents.iris,
                )
            }
        } else {
            itemsIndexed(versions, key = { _, version -> version.number }) { index, version ->
                // One card per version rather than one card around the whole list:
                // each row is its own surface, so the divider can never be left
                // dangling under the last entry.
                MeteorCard(contentPadding = MeteorSpacing.xs) {
                    AboutLinkRow(
                        text = version.number,
                        accent = accents.at(index),
                        onClick = { onOpenVersion(version.number) },
                    )
                }
            }
        }
    }
}

/** Third-level page: the log lines of one version. */
@Composable
fun ChangelogVersionScreen(
    versionNumber: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accents = LocalAccents.current
    // The whole changelog is parsed once and shared by both screens; picking one
    // version out of the parsed list is cheap and stays on the main thread.
    val version = rememberChangelog(context).firstOrNull { it.number == versionNumber }

    AboutPage(
        title = stringResource(R.string.about_changelog_version_title, versionNumber),
        onBack = onBack,
        modifier = modifier,
    ) {
        if (version == null || version.lines.isEmpty()) {
            item {
                MeteorEmptyState(
                    title = stringResource(R.string.about_changelog_version_empty),
                    body = stringResource(R.string.about_changelog_version_empty_body),
                    accent = accents.iris,
                )
            }
        } else {
            item {
                MeteorCard(accent = accents.amber, contentPadding = MeteorSpacing.lg) {
                    version.lines.forEach { line -> DocsLine(line) }
                }
            }
        }
    }
}

/**
 * The parsed changelog, read and parsed off the main thread.
 *
 * `changelog.md` is an asset read plus a full markdown parse on every visit to
 * either changelog screen; doing that inside `remember` stalled the first frame.
 * Returns an empty list until the work lands, which both screens already render
 * as their empty state for one composition.
 */
@Composable
private fun rememberChangelog(context: Context): List<ChangelogVersion> {
    var versions by remember { mutableStateOf<List<ChangelogVersion>>(emptyList()) }
    LaunchedEffect(context) {
        versions = withContext(Dispatchers.IO) {
            runCatching { ChangelogParser.parse(readAsset(context, "changelog.md").orEmpty()) }
                .getOrDefault(emptyList())
        }
    }
    return versions
}
