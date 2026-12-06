package com.meteor.memory.ui.about

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteor.memory.R
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorEmptyState
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.LocalAccents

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
    val versions = remember {
        ChangelogParser.parse(readAsset(context, "changelog.md").orEmpty())
    }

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
    val version = remember(versionNumber) {
        ChangelogParser.parse(readAsset(context, "changelog.md").orEmpty())
            .firstOrNull { it.number == versionNumber }
    }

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
