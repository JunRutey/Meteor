package com.meteor.memory.feature.media

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.meteor.memory.core.storage.MediaKind
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * In-app media picker (ADR-052 §4).
 *
 * Lists the device's photos/videos/audio from `MediaStore`, grouped by the month
 * the file was taken, in a multi-select thumbnail grid. Requesting read access is
 * the screen's own job: Android 13+ needs one permission per media type, API 32
 * and below a single storage read. A refusal is explained with a retry entry
 * instead of an empty grid, and the continue button reports the selection.
 *
 * The screen only *returns* selections; importing and encrypting them is the
 * caller's job through [MediaImporter].
 */
@Composable
fun MediaPickerScreen(
    kinds: Set<MediaKind>,
    onConfirm: (List<PickedMedia>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Global motion switch (docs/DEVELOPMENT.md §15.3). The host passes
     * `AppSettings.animationsEnabled`; it defaults to true so a preview or a
     * caller that predates the switch keeps the shipped behaviour.
     */
    animationsEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val permissions = remember(kinds) { MediaPermissions.required(kinds) }

    var granted by remember(permissions) {
        mutableStateOf(permissions.all { isGranted(context, it) })
    }
    var askedOnce by remember { mutableStateOf(false) }
    var months by remember { mutableStateOf<List<DeviceMediaMonth>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<List<PickedMedia>>(emptyList()) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        askedOnce = true
        granted = permissions.all { permission ->
            result[permission] ?: isGranted(context, permission)
        }
    }

    // Ask on first entry, but never in a loop: a denial falls through to the
    // explanation card with its own retry button.
    LaunchedEffect(permissions) {
        if (!granted && !askedOnce) launcher.launch(permissions.toTypedArray())
    }

    LaunchedEffect(granted, kinds) {
        if (!granted) {
            months = emptyList()
            return@LaunchedEffect
        }
        loading = true
        val query = DeviceMediaQuery(context.contentResolver)
        val zone = ZoneId.systemDefault()
        months = withContext(Dispatchers.IO) {
            query.months(query.query(kinds), zone)
        }
        loading = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        PickerHeader(
            onBack = onBack,
            showHint = selection.isEmpty() && months.isNotEmpty(),
        )

        when {
            !granted -> PermissionGate(
                askedOnce = askedOnce,
                onRequest = { launcher.launch(permissions.toTypedArray()) },
                onOpenSettings = { openAppSettings(context) },
                modifier = Modifier.weight(1f),
            )

            loading -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.media_picker_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            months.isEmpty() -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.media_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                // Audio has no thumbnail worth showing, so it is listed as
                // name + duration + size instead of a grid tile (ADR-059).
                val toggle: (PickedMedia) -> Unit = { item ->
                    selection = if (selection.any { it.uri == item.uri }) {
                        selection.filterNot { it.uri == item.uri }
                    } else {
                        selection + item
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(GRID_COLUMNS),
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(TILE_GAP),
                    horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    months.forEach { month ->
                        item(
                            key = "month-${month.yearMonth}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            MonthHeader(month.yearMonth)
                        }
                        val visual = month.items.filter { it.kind != MediaKind.AUDIO }
                        val audio = month.items.filter { it.kind == MediaKind.AUDIO }
                        items(visual, key = { it.uri.toString() }) { item ->
                            PickerTile(
                                item = item,
                                selected = selection.any { it.uri == item.uri },
                                animationsEnabled = animationsEnabled,
                                onClick = { toggle(item) },
                                // The key is `it.uri`, never an index. Placement is
                                // a move, so it settles on the spring; the fades
                                // around it stay tweens (docs §15.2).
                                modifier = if (animationsEnabled) {
                                    Modifier.animateItem(
                                        fadeInSpec = tween(
                                            durationMillis = ITEM_MS,
                                            easing = FastOutSlowInEasing,
                                        ),
                                        placementSpec = glide(),
                                        fadeOutSpec = tween(
                                            durationMillis = EXIT_MS,
                                            easing = FastOutLinearInEasing,
                                        ),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                        }
                        if (audio.isNotEmpty()) {
                            item(
                                key = "audio-${month.yearMonth}",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(AUDIO_ROW_GAP),
                                ) {
                                    audio.forEach { track ->
                                        AudioPickerRow(
                                            item = track,
                                            selected = selection.any { it.uri == track.uri },
                                            animationsEnabled = animationsEnabled,
                                            onClick = { toggle(track) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // The bar is never toggled afterwards, so `visible = true` would
                // never play: the transition state starts hidden and is flipped
                // once, which gives the bar its spring entrance on first show
                // (the same trick the question screens use for their appear
                // container).
                val barState = remember { MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(
                    visibleState = barState,
                    enter = if (animationsEnabled) {
                        fadeIn(tween(durationMillis = ENTER_MS, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                initialOffsetY = { it / 2 },
                                // The bar travels, so its offset is a spring; only
                                // the opacity around it stays a tween.
                                animationSpec = soft(),
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit = if (animationsEnabled) {
                        fadeOut(tween(durationMillis = EXIT_MS, easing = FastOutLinearInEasing)) +
                            slideOutVertically(
                                targetOffsetY = { it / 2 },
                                animationSpec = tween(
                                    durationMillis = EXIT_MS,
                                    easing = FastOutLinearInEasing,
                                ),
                            )
                    } else {
                        ExitTransition.None
                    },
                ) {
                    ConfirmBar(
                        count = selection.size,
                        onCancel = onBack,
                        onConfirm = { onConfirm(selection) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(onBack: () -> Unit, showHint: Boolean) {
    val backLabel = stringResource(R.string.media_picker_back)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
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
            MediaGlyph(MediaGlyphKind.Back, iconSize = 22.dp)
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.media_picker_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showHint) {
                Text(
                    text = stringResource(R.string.media_picker_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MonthHeader(yearMonth: YearMonth) {
    val pattern = stringResource(R.string.media_picker_month_pattern)
    val unknownLabel = stringResource(R.string.media_picker_month_unknown)
    val label = if (yearMonth.year <= 0) {
        unknownLabel
    } else {
        runCatching {
            DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
                .format(yearMonth.atDay(1))
        }.getOrDefault(yearMonth.toString())
    }
    Surface(
        // The month is the list's own structure, not a control: it takes the warm
        // hue's pastel so a header never looks like the chip or the selection it
        // sits among (docs/DEVELOPMENT.md §15.1.1 — feature modules colour with
        // `colorScheme` roles, never with `:app`'s accent types).
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PickerTile(
    item: PickedMedia,
    selected: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kindLabel = when (item.kind) {
        MediaKind.IMAGE -> stringResource(R.string.media_picker_kind_image)
        MediaKind.VIDEO -> stringResource(R.string.media_picker_kind_video)
        MediaKind.AUDIO -> stringResource(R.string.media_picker_kind_audio)
    }
    // The kind decides the hue, exactly as it does in the album grid
    // (`mediaGlyphRole`): a tile with no thumbnail still says what it is.
    val role = mediaGlyphRole(
        when (item.kind) {
            MediaKind.IMAGE -> MediaGlyphKind.Image
            MediaKind.VIDEO -> MediaGlyphKind.Video
            MediaKind.AUDIO -> MediaGlyphKind.Audio
        },
    )
    // Colour is a tween, never a spring — an overshooting colour reads as a
    // rendering bug (docs §15.2).
    val ring by animateColorAsState(
        targetValue = if (selected) role.base else Color.Transparent,
        animationSpec = if (animationsEnabled) state() else snap(),
        label = "tileRing",
    )
    val scrim by animateColorAsState(
        targetValue = if (selected) SELECTED_SCRIM else Color.Transparent,
        animationSpec = if (animationsEnabled) state() else snap(),
        label = "tileScrim",
    )
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            // The ring is drawn inside the clip so it rounds with the tile: the
            // selected tile's border is the only thing that changes shape, so it
            // gets the kind's own hue rather than the confirm button's.
            .border(BORDER_WIDTH, ring, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "${item.displayName} $kindLabel" },
    ) {
        when (item.kind) {
            MediaKind.IMAGE -> DeviceMediaThumb(uri = item.uri, modifier = Modifier.fillMaxSize())
            MediaKind.VIDEO -> {
                DeviceMediaThumb(uri = item.uri, modifier = Modifier.fillMaxSize())
                KindGlyph(MediaGlyphKind.Video, Modifier.align(Alignment.BottomStart))
            }

            MediaKind.AUDIO -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                MediaGlyph(
                    MediaGlyphKind.Audio,
                    iconSize = 34.dp,
                    tint = role.base,
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize().background(scrim))

        // The count badge only exists while the tile is selected, so it enters on
        // a spring: a check mark reacting to a tap is the `bouncy()` case.
        //
        // The alignment lives on a full-size box *inside* the transition: the
        // transition's own layout places its children at the top start, so an
        // `align` from the outer Box scope would be ignored and the badge would
        // end up in the wrong corner.
        AnimatedVisibility(
            visible = selected,
            enter = if (animationsEnabled) {
                fadeIn(tween(durationMillis = ENTER_MS)) +
                    scaleIn(initialScale = 0.92f, animationSpec = bouncy())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(durationMillis = EXIT_MS)) +
                    scaleOut(targetScale = 0.96f, animationSpec = tween(durationMillis = EXIT_MS))
            } else {
                ExitTransition.None
            },
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        // `container` fill with `base` ink is the pairing
                        // `mediaGlyphRole` guarantees contrast for; the tile's own
                        // kind decides which hue it is.
                        .background(role.container),
                    contentAlignment = Alignment.Center,
                ) {
                    MediaGlyph(
                        MediaGlyphKind.Check,
                        iconSize = 12.dp,
                        tint = role.base,
                    )
                }
            }
        }
    }
}

/**
 * One audio track as a list row: the name is the only way to tell recordings
 * apart, so the grid (a cover thumbnail) is the wrong shape here (ADR-059).
 */
@Composable
private fun AudioPickerRow(
    item: PickedMedia,
    selected: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val sizeLabel = remember(item.sizeBytes) {
        android.text.format.Formatter.formatShortFileSize(context, item.sizeBytes)
    }
    // Audio is the only kind that reaches this row, so it wears the warm hue —
    // the same role `mediaGlyphRole(Audio)` gives an audio tile in the album grid.
    val role = mediaGlyphRole(MediaGlyphKind.Audio)
    val fill by animateColorAsState(
        targetValue = if (selected) role.container else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = if (animationsEnabled) state() else snap(),
        label = "rowFill",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(role.container),
            contentAlignment = Alignment.Center,
        ) {
            MediaGlyph(
                kind = MediaGlyphKind.Audio,
                iconSize = 20.dp,
                tint = role.base,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.durationMs?.takeIf { it > 0L }?.let { duration ->
                    Text(
                        text = MediaImportLogic.formatDuration(duration),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // The check only exists while the row is selected, so it enters on a
        // spring: a check mark reacting to a tap is the `bouncy()` case.
        AnimatedVisibility(
            visible = selected,
            enter = if (animationsEnabled) {
                fadeIn(tween(durationMillis = ENTER_MS)) +
                    scaleIn(initialScale = 0.92f, animationSpec = bouncy())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(durationMillis = EXIT_MS)) +
                    scaleOut(targetScale = 0.96f, animationSpec = tween(durationMillis = EXIT_MS))
            } else {
                ExitTransition.None
            },
        ) {
            MediaGlyph(
                kind = MediaGlyphKind.Check,
                iconSize = 20.dp,
                tint = role.base,
            )
        }
    }
}

@Composable
private fun KindGlyph(kind: MediaGlyphKind, modifier: Modifier = Modifier) {
    val role = mediaGlyphRole(kind)
    Box(
        modifier = modifier
            .padding(6.dp)
            .size(22.dp)
            .clip(CircleShape)
            // The type label is the kind's pastel with the kind's own ink, so it
            // says *which* kind it is instead of being one more blue dot. The dark
            // hairline is what keeps a pastel disc separated from a bright
            // thumbnail underneath it.
            .background(role.container)
            .border(1.dp, KIND_SCRIM, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        MediaGlyph(kind, iconSize = 13.dp, tint = role.base)
    }
}

@Composable
private fun PermissionGate(
    askedOnce: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.media_picker_permission_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.media_picker_permission_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (askedOnce) {
                    Text(
                        text = stringResource(R.string.media_picker_permission_denied),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRequest, shape = RoundedCornerShape(18.dp)) {
                        Text(text = stringResource(R.string.media_picker_permission_retry))
                    }
                    // After a permanent denial the system stops showing the
                    // dialog, so the only way forward is the app settings page.
                    if (askedOnce) {
                        TextButton(onClick = onOpenSettings) {
                            Text(text = stringResource(R.string.media_picker_permission_settings))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmBar(count: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.media_picker_selected, count),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.media_picker_cancel))
                }
                Button(
                    onClick = onConfirm,
                    enabled = count > 0,
                    shape = RoundedCornerShape(18.dp),
                    // Confirming is the picker's one commitment, so it wears the
                    // app's own hue; the kind hues stay with the content and the
                    // selection state, so nothing on the bar competes with it.
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Text(text = stringResource(R.string.media_picker_confirm))
                }
            }
        }
    }
}

private fun isGranted(context: android.content.Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: android.content.Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private const val GRID_COLUMNS = 3
private val TILE_GAP = 6.dp
private val AUDIO_ROW_GAP = 6.dp
private val SELECTED_SCRIM = Color(0x66000000)
private val KIND_SCRIM = Color(0x99000000)

/** Selected-tile ring; drawn inside the clip so it rounds with the tile. */
private val BORDER_WIDTH = 3.dp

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

/** List item fade-in, matching `MotionTokens.item()` (250 ms). */
private const val ITEM_MS = 250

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

/** `MotionTokens.bouncy()` — a check mark reacting to a tap. */
private fun <T> bouncy(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)

/** `MotionTokens.glide()` — a value that travels; critically damped, no wobble. */
private fun <T> glide(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

/** `MotionTokens.soft()` — a large surface, softer and slower than [glide]. */
private fun <T> soft(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

/** `MotionTokens.state()` — colour change of a widget that stays on screen. */
private fun <T> state(): TweenSpec<T> =
    tween(durationMillis = ENTER_MS, easing = FastOutSlowInEasing)
