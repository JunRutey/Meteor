package com.meteor.memory.feature.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.media.AudioPlayerCard
import com.meteor.memory.feature.media.MediaGlyph
import com.meteor.memory.feature.media.MediaGlyphKind
import com.meteor.memory.feature.media.VideoPlayerCard

/** What the viewer should say when one of its actions failed. */
enum class ImageViewerError {
    None,
    DeleteFailed,
    ShareFailed,
}

@Composable
private fun ViewerHeader(caption: String, onBack: () -> Unit) {
    val backLabel = stringResource(R.string.gallery_back)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onBack)
                .semantics { contentDescription = backLabel },
            contentAlignment = Alignment.Center,
        ) {
            // An action, not a category, so it wears the neutral ink; the caption
            // beside it carries the hue (see below).
            MediaGlyph(MediaGlyphKind.Back, iconSize = 22.dp, tint = scheme.onSurfaceVariant)
        }
        Text(
            text = caption,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            // The caption names *what* is being viewed, so it wears the app's own
            // hue rather than the plain ink the album header uses: the viewer is
            // the one screen whose chrome sits directly over media.
            color = scheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MissingImageCard() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.meteorDepth(
            level = MeteorDepthLevel.Card,
            shape = RoundedCornerShape(20.dp),
            tint = scheme.error,
        ),
        shape = RoundedCornerShape(20.dp),
        // The one failure state on this screen: `errorContainer` says "this is
        // broken" without the alarm `error` would add to a body of text.
        color = scheme.errorContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MediaGlyph(
                kind = MediaGlyphKind.Missing,
                iconSize = 28.dp,
                tint = scheme.onErrorContainer,
            )
            Text(
                text = stringResource(R.string.gallery_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun ViewerActionBar(
    dateLabel: String?,
    error: ImageViewerError,
    enabled: Boolean,
    deleting: Boolean,
    sharing: Boolean,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    animationsEnabled: Boolean,
    shareLabel: Int = R.string.gallery_share,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            // The bar floats over the photo, so it takes the top rung: the
            // viewer is the one screen where a control sits on top of content
            // instead of beside it.
            .meteorDepth(
                level = MeteorDepthLevel.Floating,
                shape = RoundedCornerShape(24.dp),
                tint = scheme.primary,
            ),
        color = scheme.surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dateLabel != null) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    // The date is the archive's own structure, so it wears the warm
                    // hue — the same role the album's day headers use, so a date
                    // reads the same on both screens.
                    color = scheme.tertiary,
                )
            }

            // The error line is the one part of this bar that appears and
            // disappears, so the bar's height changes with it: the expand gets the
            // spring and only the opacity around it stays a tween (docs §15.2).
            AnimatedVisibility(
                visible = error != ImageViewerError.None,
                enter = if (animationsEnabled) {
                    fadeIn(tween(durationMillis = ENTER_MS, easing = FastOutSlowInEasing)) +
                        expandVertically(animationSpec = soft<IntSize>())
                } else {
                    EnterTransition.None
                },
                exit = if (animationsEnabled) {
                    fadeOut(tween(durationMillis = EXIT_MS, easing = FastOutLinearInEasing)) +
                        shrinkVertically(animationSpec = tween<IntSize>(durationMillis = EXIT_MS))
                } else {
                    ExitTransition.None
                },
            ) {
                Text(
                    text = stringResource(
                        when (error) {
                            ImageViewerError.DeleteFailed -> R.string.gallery_delete_failed
                            ImageViewerError.ShareFailed -> R.string.gallery_share_failed
                            ImageViewerError.None -> R.string.gallery_share_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onShare,
                    enabled = enabled && !deleting && !sharing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    // Sharing is an ordinary, non-destructive action: it wears the
                    // cool partner hue, so the destructive button beside it does
                    // not look like "the same button, but red".
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.secondary),
                    border = BorderStroke(1.dp, scheme.secondary.copy(alpha = OUTLINE_ALPHA)),
                ) {
                    MediaGlyph(MediaGlyphKind.Share, iconSize = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(shareLabel))
                }
                Button(
                    onClick = onDelete,
                    enabled = enabled && !deleting && !sharing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                ) {
                    MediaGlyph(MediaGlyphKind.Delete, iconSize = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (deleting) R.string.gallery_deleting else R.string.gallery_delete,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Media viewer reached from the `media/{ref}` route (ADR-054).
 *
 * Dispatches on [kind]: images keep the existing full-screen zoom / share /
 * delete behaviour, videos play full-screen through [VideoPlayerCard], and
 * audio renders [AudioPlayerCard] above the same share / delete bar.
 *
 * [GalleryKind.FILE] is an imported document (ADR-065): the body shows [fileText],
 * the plaintext extracted at import, and the share action is hidden because a
 * file has no media payload a player or share sheet could present.
 *
 * [bitmap], [share], [delete] and the state flags stay image-only; when [kind]
 * is VIDEO or AUDIO the bottom bar is enabled as soon as [hasContent] is true,
 * so a video can be shared or deleted without an in-memory bitmap.
 */
@Composable
fun MediaViewerScreen(
    ref: String,
    kind: GalleryKind,
    fileName: String?,
    bitmap: ImageBitmap?,
    caption: String,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    loading: Boolean = false,
    animationsEnabled: Boolean = true,
    deleting: Boolean = false,
    sharing: Boolean = false,
    dateLabel: String? = null,
    error: ImageViewerError = ImageViewerError.None,
    hasContent: Boolean = false,
    fileText: String? = null,
    modifier: Modifier = Modifier,
) {
    var confirmingDelete by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ViewerHeader(caption = caption, onBack = onBack)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> {
                    if (animationsEnabled) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    } else {
                        Text(
                            text = stringResource(R.string.gallery_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                kind == GalleryKind.IMAGE && bitmap == null -> MissingImageCard()

                else -> when (kind) {
                    GalleryKind.IMAGE -> Image(
                        bitmap = bitmap!!,
                        contentDescription = caption,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )

                    GalleryKind.VIDEO -> VideoPlayerCard(
                        ref = ref,
                        // fillMaxWidth, not fillMaxSize: the card carries its own
                        // 16:9 aspectRatio, but a caller that pins both width and
                        // height wins — the modifier resolves the fixed height
                        // first, so the card stretched to the whole viewer area
                        // and the 16:9 video sat letterboxed inside it.
                        modifier = Modifier.fillMaxWidth(),
                    )

                    GalleryKind.AUDIO -> AudioPlayerCard(
                        ref = ref,
                        modifier = Modifier.fillMaxWidth(),
                        title = fileName,
                    )

                    GalleryKind.FILE -> FileTextPane(
                        fileName = fileName,
                        text = fileText,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        ViewerActionBar(
            dateLabel = dateLabel,
            error = error,
            enabled = when (kind) {
                GalleryKind.IMAGE -> bitmap != null
                else -> hasContent
            },
            deleting = deleting,
            sharing = sharing,
            onShare = onShare,
            onDelete = { confirmingDelete = true },
            animationsEnabled = animationsEnabled,
            // Sharing an imported file *is* its export path: the chooser hands the
            // decrypted original to any app the user picks (ADR-065).
            shareLabel = if (kind == GalleryKind.FILE) {
                R.string.gallery_export_file
            } else {
                R.string.gallery_share
            },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.gallery_delete_confirm_title)) },
            text = { Text(stringResource(R.string.gallery_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.gallery_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(R.string.gallery_cancel))
                }
            },
        )
    }
}

/**
 * Panel enter/exit, matching the app-wide MotionTokens scale.
 *
 * Duplicated rather than imported: MotionTokens lives in :app, and feature
 * modules may not depend on it (R1 keeps dependencies one-directional). These
 * two values are the same 200/150 pair used everywhere else, so a panel on this
 * screen moves like a panel on any other.
 */
private const val ENTER_MS = 200
private const val EXIT_MS = 150

/**
 * Alpha for the share button's hairline.
 *
 * The stock outline is the neutral `outline`; sharing is the cool partner hue,
 * so its hairline is that hue at reduced alpha rather than a second solid colour.
 */
private const val OUTLINE_ALPHA = 0.5f

/**
 * Spring and tween specs with the same values as `:app`'s
 * `ui/theme/MotionTokens.kt`.
 *
 * `MotionTokens` lives in `:app` and a feature module must not depend on it
 * (docs/DEVELOPMENT.md §15.2: 「feature 内需要同样的时长时，用同值常量并在
 * 注释里说明来源，不要 import」). Retune `:app`'s tokens and these must follow.
 *
 * The rule the app follows: opacity and colour get a tween, because an
 * overshooting alpha or colour looks like a rendering bug; anything that moves
 * or resizes gets a spring, because the settle is what gives it mass.
 */

/** `MotionTokens.soft()` — a large surface, softer and slower than a glide. */
private fun <T> soft(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
