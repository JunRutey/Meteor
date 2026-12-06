package com.meteor.memory.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteor.memory.R
import com.meteor.memory.ui.about.DocsLine
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.theme.LocalAccents

/**
 * 「发现新版本，要不要现在下载」prompt (ADR-072).
 *
 * Shown by the app shell the moment the update check lands on a newer release,
 * and only above the unlocked, onboarded UI — the shell composes it inside the
 * same branch as the NavHost, so it can never sit over the lock gate.
 *
 * Three answers: download now, decide later (default dismissal, asked again on
 * the next check), or skip this version persistently.
 */
@Composable
internal fun UpdatePromptDialog(
    versionName: String,
    notes: String,
    isPrerelease: Boolean,
    isRollback: Boolean,
    isGraduation: Boolean = false,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    val accents = LocalAccents.current
    // The three answers are not equally important, and the old dialog made them
    // look it was a tie: 「立即更新」 was a bare text button next to two others.
    // The accent follows what the prompt actually is — a rollback and a
    // graduation are both "a different kind of offer", so they do not wear the
    // same sky blue as a plain upgrade.
    val accent = when {
        isRollback -> accents.amber
        isGraduation -> accents.sage
        else -> accents.sky
    }
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(
                text = when {
                    isGraduation ->
                        stringResource(R.string.update_prompt_graduation_title, versionName)
                    isRollback ->
                        stringResource(R.string.update_prompt_rollback_title, versionName)
                    else -> stringResource(R.string.update_prompt_title, versionName)
                },
            )
        },
        text = {
            Column {
                Text(
                    text = when {
                        isGraduation ->
                            stringResource(R.string.update_prompt_graduation_body, versionName)
                        isRollback ->
                            stringResource(R.string.update_prompt_rollback_body, versionName)
                        else -> stringResource(R.string.update_prompt_body, versionName)
                    },
                )
                // A prerelease build replaces the installed stable app under the
                // same package name (ADR-079). Saying so before the download is
                // the difference between "trying a build" and "silently opting
                // out of releases".
                if (isPrerelease) {
                    Text(
                        text = stringResource(R.string.update_prompt_prerelease_note),
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = accents.coral.base,
                    )
                }
                // Fixed-height scroll area: a long release note must not turn
                // the confirmation into a full-screen wall of text, and the
                // dialog must stay short enough to keep all three answers
                // visible. Notes are rendered as plain lines, never HTML.
                Text(
                    text = stringResource(R.string.update_prompt_notes_title),
                    modifier = Modifier.padding(top = 14.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (notes.isBlank()) {
                    Text(
                        text = stringResource(R.string.update_prompt_notes_empty),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .padding(top = 6.dp)
                            .background(
                                accent.container.copy(alpha = 0.5f),
                                RoundedCornerShape(MeteorRadii.card),
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        notes.lineSequence().forEach { line -> DocsLine(line) }
                    }
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.padding(top = 4.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Text(text = stringResource(R.string.update_prompt_skip))
                }
            }
        },
        confirmButton = {
            // The one action the dialog exists for: a filled pill, so the eye
            // lands on it without reading the three choices first.
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(MeteorRadii.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.base,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(text = stringResource(R.string.update_prompt_download))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(text = stringResource(R.string.update_prompt_later))
            }
        },
    )
}

/**
 * Foreground download progress (1.7.1).
 *
 * Replaces the confirmation dialog in place after 「立即更新」. The same
 * download keeps running as a notification if the person sends it to the
 * background with the button, back or by leaving the app; if the dialog is
 * still in front when the bytes finish, [RootViewModel] opens the installer.
 */
@Composable
internal fun UpdateProgressDialog(
    progress: UpdateDownloadProgress,
    onDismiss: () -> Unit,
) {
    val accents = LocalAccents.current
    val determinate = progress.totalBytes > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.update_progress_title, progress.versionName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (determinate) {
                    LinearProgressIndicator(
                        progress = { progress.percent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = accents.sky.base,
                    )
                    Text(
                        text = stringResource(R.string.update_progress_percent, progress.percent),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = accents.sky.base,
                    )
                    Text(
                        text = stringResource(R.string.update_progress_preparing),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.update_progress_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            // Sending the download to the background is not the same as backing
            // out of it, so it stays a text button — but tinted, so it still
            // belongs to the app's palette rather than to Material's default.
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = accents.teal.base),
            ) {
                Text(text = stringResource(R.string.update_progress_background))
            }
        },
    )
}
