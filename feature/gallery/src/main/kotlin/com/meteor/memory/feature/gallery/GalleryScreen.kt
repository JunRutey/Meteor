package com.meteor.memory.feature.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.media.MediaGlyph
import com.meteor.memory.feature.media.MediaGlyphKind
import com.meteor.memory.feature.media.MediaThumb
import com.meteor.memory.feature.media.formatMediaDuration
import com.meteor.memory.feature.media.mediaGlyphRole

/**
 * UI-side album kind; `:app` maps `core-storage.AlbumKind` onto this.
 *
 * [FILE] is an imported document (ADR-065): the former 记录 page merged into the
 * album, so one grid holds pictures, videos, audio and files. A file is not
 * playable — opening it shows the text extracted at import time.
 */
enum class GalleryKind { IMAGE, VIDEO, AUDIO, FILE }

/** UI-side sort switch; `:app` maps `core-storage.AlbumSortMode` onto this. */
enum class GallerySortMode { SOURCE_DATE, IMPORT_DATE }

/** Filter chips shown above the grid. */
enum class GalleryFilter { ALL, IMAGES, VIDEOS, AUDIO, FILES }

/**
 * Which picker an import came from (ADR-078).
 *
 * The album has exactly one import entry, but it leads to two different device
 * pickers with different pipelines; the source is only needed so progress and
 * summary wording can mention what was imported. It is *not* two independent
 * state channels — the album shows one banner at a time.
 */
enum class GalleryImportSource { MEDIA, FILES }

/** One album entry: enough to render the grid and open the viewer. */
data class GalleryItem(
    val ref: String,
    val kind: GalleryKind,
    val durationMs: Long? = null,
    val fileName: String? = null,
    val hasThumbnail: Boolean = false,
    /** Imported file size; null for media and legacy images. */
    val sizeBytes: Long? = null,
)

/** One album page: a localized date and every item stored that day. */
data class GalleryDay(
    val label: String,
    val items: List<GalleryItem>,
)

/**
 * How many entries the archive holds per kind, across every date and filter.
 *
 * The filter row only offers a chip for a kind that actually exists (ADR-078):
 * offering 「文件」 to someone who never imported a document leads straight into
 * an empty grid, which used to be exactly the complaint that produced ADR-065.
 */
data class GalleryCounts(
    val images: Int = 0,
    val videos: Int = 0,
    val audio: Int = 0,
    val files: Int = 0,
) {
    val total: Int get() = images + videos + audio + files

    fun of(filter: GalleryFilter): Int = when (filter) {
        GalleryFilter.ALL -> total
        GalleryFilter.IMAGES -> images
        GalleryFilter.VIDEOS -> videos
        GalleryFilter.AUDIO -> audio
        GalleryFilter.FILES -> files
    }

    /** The chips to render, in display order, skipping empty kinds. */
    val available: List<GalleryFilter>
        get() = listOfNotNull(
            GalleryFilter.ALL,
            GalleryFilter.IMAGES.takeIf { images > 0 },
            GalleryFilter.VIDEOS.takeIf { videos > 0 },
            GalleryFilter.AUDIO.takeIf { audio > 0 },
            GalleryFilter.FILES.takeIf { files > 0 },
        )
}

/**
 * Outcome of the last import, as one album banner reports it.
 *
 * Merged from the two summaries the album used to carry (ADR-078): `skipped` and
 * `indexFailed` only ever applied to document imports and stay at their defaults
 * for media, so one type covers both without either one overwriting the other's
 * message. Defined here rather than imported from `:app` because
 * `:feature-gallery` must not know the storage or import types (ADR-052 §5 C).
 */
data class GalleryImportSummary(
    val source: GalleryImportSource,
    val imported: Int,
    val failed: Int,
    val skipped: Int = 0,
    val indexFailed: Boolean = false,
)

/**
 * The album: pictures, videos, audio and imported files grouped by day, the date
 * printed once per group, three per row.
 *
 * One import entry (ADR-078) instead of a separate 「添加媒体」 and 「导入文件」:
 * the header's ＋ opens a sheet that asks *where from*, which is the choice the
 * user actually has. One banner reports progress and the outcome of either.
 *
 * Long-press starts a selection; while anything is selected a bar at the bottom
 * offers 删除. Deleting removes the encrypted file, so a diary that referenced it
 * will show a missing media — the confirm dialog says so.
 */
@Composable
fun GalleryScreen(
    days: List<GalleryDay>,
    loading: Boolean,
    sortMode: GallerySortMode,
    onSortModeChange: (GallerySortMode) -> Unit,
    filter: GalleryFilter,
    onFilterChange: (GalleryFilter) -> Unit,
    counts: GalleryCounts,
    onOpen: (String) -> Unit,
    onDelete: (List<String>) -> Unit,
    onBack: () -> Unit,
    title: String? = null,
    /** Localized day the grid is narrowed to, or null for the whole album. */
    dateLabel: String? = null,
    onClearDate: () -> Unit = {},
    /** True when the grid stopped at the item cap and older entries exist. */
    truncated: Boolean = false,
    truncatedLimit: Int = 0,
    animationsEnabled: Boolean = true,
    /**
     * Opens the device media picker (图片 / 视频 / 音频); the import runs through
     * the shared MediaStore pipeline (ADR-068).
     *
     * Which picker appears is the **host's** decision and follows the user's
     * `MediaPickerMode` setting (ADR-059) — the album does not choose, it only
     * reports the intent. Null hides the sheet row.
     */
    onImportMedia: (() -> Unit)? = null,
    /**
     * Opens the document picker (ADR-065). Null hides the sheet row.
     *
     * Deliberately **not** tied to `MediaPickerMode`: the in-app picker only lists
     * what `MediaStore` indexes (pictures, video, audio), and a document is not in
     * it. The host therefore always uses the system document picker here.
     */
    onImportFiles: (() -> Unit)? = null,
    /** Non-null while an import is running; disables the import entry. */
    importing: GalleryImportSource? = null,
    importProgress: Pair<Int, Int>? = null,
    importSummary: GalleryImportSummary? = null,
    onDismissImportSummary: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirming by remember { mutableStateOf(false) }
    var importSheetOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GalleryHeader(
            title = title ?: stringResource(R.string.gallery_title),
            subtitle = subtitleText(
                loading = loading,
                total = counts.total,
                selectionCount = selection.size,
            ),
            sortMode = sortMode,
            onSortModeChange = onSortModeChange,
            onBack = onBack,
            onImport = if (onImportMedia != null || onImportFiles != null) {
                { importSheetOpen = true }
            } else {
                null
            },
            importing = importing,
        )

        // The filter row is not worth a line of its own when there is nothing to
        // filter: an empty album only needs the empty state.
        if (counts.total > 0) {
            FilterRow(
                counts = counts,
                filter = filter,
                onFilterChange = onFilterChange,
                dateLabel = dateLabel,
                onClearDate = onClearDate,
                animationsEnabled = animationsEnabled,
            )
        }

        ImportStatus(
            importing = importing,
            progress = importProgress,
            summary = importSummary,
            onDismiss = onDismissImportSummary,
        )

        when {
            loading -> PlaceholderCard(text = stringResource(R.string.gallery_loading))

            // Nothing at all in the archive: the one case that deserves a call to
            // action, and the only one where the filter row is not drawn.
            counts.total == 0 -> EmptyState(
                title = stringResource(R.string.gallery_empty_title),
                body = stringResource(R.string.gallery_empty_body),
                ctaLabel = stringResource(R.string.gallery_empty_cta)
                    .takeIf { onImportMedia != null || onImportFiles != null },
                onCta = { importSheetOpen = true },
                modifier = Modifier.weight(1f),
            )

            // Something exists, but not under the active kind or date narrowing.
            days.isEmpty() -> PlaceholderCard(text = stringResource(R.string.gallery_empty_filtered))

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(COLUMNS),
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(TILE_GAP),
                    horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                ) {
                    days.forEach { day ->
                        item(
                            // The label alone identifies a day group; including the
                            // index would change the key of every following header
                            // whenever one day is added or removed.
                            key = "day-${day.label}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            DayHeader(label = day.label, count = day.items.size)
                        }
                        items(day.items, key = { it.ref }) { item ->
                            GalleryTile(
                                item = item,
                                selected = item.ref in selection,
                                selecting = selection.isNotEmpty(),
                                onTap = {
                                    if (selection.isNotEmpty()) {
                                        selection = selection.toggle(item.ref)
                                    } else {
                                        onOpen(item.ref)
                                    }
                                },
                                onLongPress = { selection = selection.toggle(item.ref) },
                                animationsEnabled = animationsEnabled,
                                // The key is `it.ref`, never an index. Placement
                                // is a move, so it settles on the spring; the
                                // fades around it stay tweens (docs §15.2).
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
                    }
                    if (truncated && truncatedLimit > 0) {
                        item(key = "truncated", span = { GridItemSpan(maxLineSpan) }) {
                            HintRow(text = stringResource(R.string.gallery_truncated, truncatedLimit))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selection.isNotEmpty(),
            enter = if (animationsEnabled) {
                fadeIn(tween(durationMillis = ENTER_MS, easing = FastOutSlowInEasing)) +
                    slideInVertically(
                        initialOffsetY = { it / 2 },
                        // The bar travels, so its offset is a spring; only the
                        // opacity around it stays a tween.
                        animationSpec = soft(),
                    )
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(durationMillis = EXIT_MS, easing = FastOutLinearInEasing)) +
                    slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = tween(durationMillis = EXIT_MS, easing = FastOutLinearInEasing),
                    )
            } else {
                ExitTransition.None
            },
        ) {
            SelectionBar(
                count = selection.size,
                onCancel = { selection = emptySet() },
                onDelete = { confirming = true },
            )
        }
    }

    if (importSheetOpen) {
        ImportSourceSheet(
            onDismiss = { importSheetOpen = false },
            onPickMedia = onImportMedia?.let { open ->
                {
                    importSheetOpen = false
                    open()
                }
            },
            onPickFiles = onImportFiles?.let { open ->
                {
                    importSheetOpen = false
                    open()
                }
            },
        )
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(text = stringResource(R.string.gallery_delete_title)) },
            text = { Text(text = stringResource(R.string.gallery_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        val refs = selection.toList()
                        selection = emptySet()
                        onDelete(refs)
                    },
                ) {
                    Text(text = stringResource(R.string.gallery_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(text = stringResource(R.string.gallery_cancel))
                }
            },
        )
    }
}

/**
 * Header: back, title, and one supporting line that carries the count.
 *
 * The line replaces the two separate hints the album used to stack (a permanent
 * 「长按媒体可选择」 and the per-mode count): one line, only what is true right now.
 */
@Composable
private fun GalleryHeader(
    title: String,
    subtitle: String?,
    sortMode: GallerySortMode,
    onSortModeChange: (GallerySortMode) -> Unit,
    onBack: () -> Unit,
    onImport: (() -> Unit)?,
    importing: GalleryImportSource?,
) {
    val backLabel = stringResource(R.string.gallery_back)
    var sortMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onBack)
                .semantics { contentDescription = backLabel },
            contentAlignment = Alignment.Center,
        ) {
            MediaGlyph(
                kind = MediaGlyphKind.Back,
                iconSize = 22.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onImport != null) {
            // One text entry for both sources; the choice moved into the sheet, so
            // the header no longer competes with itself for horizontal space.
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clickable(enabled = importing == null, onClick = onImport)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MediaGlyph(
                        kind = MediaGlyphKind.Plus,
                        iconSize = 16.dp,
                        // An action, not a category: it wears the neutral pair
                        // and only the label carries the hue (see below).
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.gallery_import),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (importing == null) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        Box {
            val sortLabel = stringResource(R.string.gallery_sort_title)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { sortMenuExpanded = true }
                    .semantics { contentDescription = sortLabel },
                contentAlignment = Alignment.Center,
            ) {
                MediaGlyph(
                    kind = MediaGlyphKind.Sort,
                    iconSize = 21.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    // `DropdownMenuItem` hard-codes a bounded ripple and does not
                    // clip, so its press feedback is a rectangle. Clipping to the
                    // same shape the menu uses keeps it inside the panel.
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                    text = {
                        Text(
                            text = stringResource(R.string.gallery_sort_source),
                            fontWeight = if (sortMode == GallerySortMode.SOURCE_DATE) {
                                FontWeight.SemiBold
                            } else {
                                null
                            },
                        )
                    },
                    onClick = {
                        sortMenuExpanded = false
                        onSortModeChange(GallerySortMode.SOURCE_DATE)
                    },
                )
                DropdownMenuItem(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                    text = {
                        Text(
                            text = stringResource(R.string.gallery_sort_import),
                            fontWeight = if (sortMode == GallerySortMode.IMPORT_DATE) {
                                FontWeight.SemiBold
                            } else {
                                null
                            },
                        )
                    },
                    onClick = {
                        sortMenuExpanded = false
                        onSortModeChange(GallerySortMode.IMPORT_DATE)
                    },
                )
            }
        }
    }
}

/**
 * The one place an import starts (ADR-078).
 *
 * Two rows instead of two header buttons: the user's real decision is 「照片还是
 * 文件」, not 「我要点哪个按钮」. Media leads because it is by far the common case.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSourceSheet(
    onDismiss: () -> Unit,
    onPickMedia: (() -> Unit)?,
    onPickFiles: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Text(
                text = stringResource(R.string.gallery_import_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
            if (onPickMedia != null) {
                ImportSourceRow(
                    glyph = MediaGlyphKind.Image,
                    label = stringResource(R.string.gallery_import_media),
                    hint = stringResource(R.string.gallery_import_media_hint),
                    onClick = onPickMedia,
                )
            }
            if (onPickFiles != null) {
                ImportSourceRow(
                    glyph = MediaGlyphKind.File,
                    label = stringResource(R.string.gallery_import_files),
                    hint = stringResource(R.string.gallery_import_files_hint),
                    onClick = onPickFiles,
                )
            }
        }
    }
}

@Composable
private fun ImportSourceRow(
    glyph: MediaGlyphKind,
    label: String,
    hint: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                // The glyph's own role decides the fill: media → the app's own
                // hue, a document → the neutral pair. Each row reads as the kind
                // it imports instead of two identical blue squares.
                .background(mediaGlyphRole(glyph).container),
            contentAlignment = Alignment.Center,
        ) {
            MediaGlyph(
                kind = glyph,
                iconSize = 20.dp,
                tint = mediaGlyphRole(glyph).onContainer,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Horizontal, scrollable chip row plus the active date narrowing.
 *
 * Chips come from [GalleryCounts.available], so a kind with nothing in it is not
 * offered; the count is appended to the selected chip only, to keep the row quiet.
 */
@Composable
private fun FilterRow(
    counts: GalleryCounts,
    filter: GalleryFilter,
    onFilterChange: (GalleryFilter) -> Unit,
    dateLabel: String?,
    onClearDate: () -> Unit,
    animationsEnabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Scrollable rather than clipped: five kinds plus an active date chip
            // no longer fits on a narrow screen, and the old fixed row simply cut
            // the last chip off with no way to reach it.
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        counts.available.forEach { option ->
            FilterChip(
                label = stringResource(labelRes(option)),
                selected = filter == option,
                onClick = { onFilterChange(option) },
                tone = ChipTone.KIND,
                animationsEnabled = animationsEnabled,
            )
        }
        if (dateLabel != null) {
            // The date narrowing is a filter too, so it lives beside the kind
            // chips and carries its own clear action instead of being a title.
            FilterChip(
                label = stringResource(R.string.gallery_date_filter, dateLabel),
                selected = true,
                onClick = onClearDate,
                tone = ChipTone.DATE,
                animationsEnabled = animationsEnabled,
            )
        }
    }
}

/**
 * Which hue a chip wears.
 *
 * A kind chip and the date narrowing ask two different questions — 「哪种」 and
 * 「哪一天」 — so they no longer wear the same clothes: when every chip was
 * filled with `primary`, the date chip was indistinguishable from the kind chip
 * sitting next to it, and the row read as one undifferentiated strip.
 */
private enum class ChipTone { KIND, DATE }

/** Local chip, mirroring SearchScreen: no Material experimental icon dependency. */
@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tone: ChipTone,
    animationsEnabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val base = if (tone == ChipTone.KIND) scheme.secondary else scheme.tertiary
    val onBase = if (tone == ChipTone.KIND) scheme.onSecondary else scheme.onTertiary
    val container = if (tone == ChipTone.KIND) scheme.secondaryContainer else scheme.tertiaryContainer
    val onContainer = if (tone == ChipTone.KIND) scheme.onSecondaryContainer else scheme.onTertiaryContainer

    // Colour is a tween, never a spring — an overshooting colour reads as a
    // rendering bug (docs §15.2). `snap` is the "no animation" case, so the
    // flag needs no extra branch at the call site.
    val fill by animateColorAsState(
        targetValue = if (selected) base else container,
        animationSpec = if (animationsEnabled) state() else snap(),
        label = "chipFill",
    )
    val ink by animateColorAsState(
        targetValue = if (selected) onBase else onContainer,
        animationSpec = if (animationsEnabled) state() else snap(),
        label = "chipInk",
    )

    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            // Same rule as the app's own chips: only the active filter is lifted,
            // so a row of six filters does not turn into six floating pills.
            .meteorDepth(
                level = if (selected) MeteorDepthLevel.Control else MeteorDepthLevel.Flat,
                shape = RoundedCornerShape(18.dp),
                tint = base,
            )
            .background(color = fill, shape = RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
            maxLines = 1,
        )
    }
}

/**
 * Progress and outcome of an import (either source).
 *
 * One banner, one source of truth: the album is a grid, so the banner sits above
 * it and disappears once the result is acknowledged. A running import always wins
 * over a stale summary — the two can never be shown at the same time because the
 * album only ever runs one import (ADR-078).
 */
@Composable
private fun ImportStatus(
    importing: GalleryImportSource?,
    progress: Pair<Int, Int>?,
    summary: GalleryImportSummary?,
    onDismiss: () -> Unit,
) {
    if (importing != null) {
        val (done, total) = progress ?: (0 to 0)
        StatusCard(
            text = stringResource(R.string.gallery_import_progress, done, total),
            error = false,
            onDismiss = null,
        )
        return
    }
    if (summary == null) return

    val messages = buildList {
        when {
            summary.imported > 0 && summary.failed > 0 ->
                add(stringResource(R.string.gallery_import_summary, summary.imported, summary.failed))

            summary.imported > 0 ->
                add(stringResource(R.string.gallery_import_summary_ok, summary.imported))

            else -> add(stringResource(R.string.gallery_import_failed))
        }
        if (summary.skipped > 0) add(stringResource(R.string.gallery_import_skipped, summary.skipped))
        if (summary.indexFailed) add(stringResource(R.string.gallery_index_failed))
    }
    StatusCard(
        text = messages.joinToString("\n"),
        error = summary.imported == 0 || summary.indexFailed,
        onDismiss = onDismiss,
    )
}

@Composable
private fun StatusCard(text: String, error: Boolean, onDismiss: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    // A running or successful import is the app's own hue; only a failure earns
    // `error`, which is the one thing that must stay the same colour everywhere.
    val fill = if (error) scheme.errorContainer else scheme.primaryContainer
    val ink = if (error) scheme.onErrorContainer else scheme.onPrimaryContainer
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = RoundedCornerShape(16.dp),
                tint = if (error) scheme.error else scheme.primary,
            ),
        shape = RoundedCornerShape(16.dp),
        color = fill,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = ink,
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.gallery_dismiss))
                }
            }
        }
    }
}

@Composable
private fun PlaceholderCard(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

/**
 * The empty album, with the import entry repeated where the eye already is.
 *
 * A plain sentence was the old empty state; it named the import button but sat
 * below a header whose two buttons were the actual problem (ADR-078).
 *
 * The card also carries a little geometry behind the text — three overlapping
 * rounded tiles in the three scheme containers at low alpha, the same "stack of
 * media" the grid would show if it were not empty. It is decoration only
 * (docs/DEVELOPMENT.md §15.1.3): no semantics node, no information, and the
 * alpha is low enough that the text's contrast is still decided by the surface
 * alone.
 */
@Composable
private fun EmptyState(
    title: String,
    body: String,
    ctaLabel: String?,
    onCta: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(20.dp),
                tint = scheme.primary,
            ),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box {
                // No semantics, no contentDescription: a screen reader must not
                // announce it, because it says nothing the text below does not.
                // Three small tiles clustered in the top-left corner, where the
                // card has room: the same "stack of media" the grid would show.
                Canvas(modifier = Modifier.matchParentSize()) {
                    val unit = size.minDimension / 11f
                    val corner = unit * 0.35f
                    val centers = listOf(
                        Offset(size.width * 0.13f, size.height * 0.20f) to scheme.primaryContainer,
                        Offset(size.width * 0.25f, size.height * 0.13f) to scheme.secondaryContainer,
                        Offset(size.width * 0.20f, size.height * 0.32f) to scheme.tertiaryContainer,
                    )
                    centers.forEach { (center, color) ->
                        drawRoundRect(
                            color = color.copy(alpha = DECOR_ALPHA),
                            topLeft = Offset(center.x - unit, center.y - unit),
                            size = Size(unit * 2f, unit * 2f),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (ctaLabel != null) {
                        Button(
                            onClick = onCta,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            Text(text = ctaLabel)
                        }
                    }
                }
            }
        }
    }
}

/**
 * A day separator: the date on the left, how many items it holds on the right.
 *
 * A filled capsule was the old shape, and it read as a chip identical to the
 * filter row directly above it — two different things wearing the same clothes.
 *
 * The date itself wears the warm hue (`tertiary`) as plain ink: it is the
 * album's own structure, not a control, so it takes no fill and no chip shape,
 * and the neutral count beside it stays quiet.
 */
@Composable
private fun DayHeader(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.gallery_day_count, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HintRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun GalleryTile(
    item: GalleryItem,
    selected: Boolean,
    selecting: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            // pointerInput instead of combinedClickable: no experimental opt-in.
            .pointerInput(item.ref, selecting) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        when (item.kind) {
            GalleryKind.IMAGE -> MediaThumb(
                ref = item.ref,
                modifier = Modifier.fillMaxSize(),
                contentDescription = null,
            )

            GalleryKind.VIDEO -> {
                MediaThumb(
                    ref = item.ref,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                )
                KindBadge(
                    kind = MediaGlyphKind.Video,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                item.durationMs?.let { duration ->
                    DurationBadge(
                        durationMs = duration,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }

            GalleryKind.AUDIO -> AudioCard(item)

            GalleryKind.FILE -> FileCard(item)
        }

        AnimatedVisibility(
            visible = selected,
            enter = if (animationsEnabled) {
                fadeIn(tween(durationMillis = ENTER_MS)) +
                    // Scale is a resize, so it gets the spring; the fade around
                    // it stays a tween (docs §15.2).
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
            Box(modifier = Modifier.fillMaxSize().background(SELECTED_SCRIM))
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    // Selection is the app's own hue; the date uses the warm one
                    // and the chips the cool one, so the three never collide.
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                MediaGlyph(
                    kind = MediaGlyphKind.Check,
                    iconSize = 12.dp,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun KindBadge(kind: MediaGlyphKind, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(6.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(Color(0x88000000)),
        contentAlignment = Alignment.Center,
    ) {
        MediaGlyph(kind = kind, iconSize = 14.dp, tint = Color.White)
    }
}

@Composable
private fun DurationBadge(durationMs: Long, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(6.dp),
        shape = RoundedCornerShape(8.dp),
        color = Color(0x88000000),
    ) {
        Text(
            text = formatMediaDuration(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun AudioCard(item: GalleryItem) {
    // An audio tile carries the warm hue, matching `mediaGlyphRole(Audio)`: a
    // tile with no thumbnail needs its glyph to say which kind it is.
    val role = mediaGlyphRole(MediaGlyphKind.Audio)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MediaGlyph(MediaGlyphKind.Audio, iconSize = 28.dp, tint = role.base)
        Text(
            text = item.fileName ?: stringResource(R.string.gallery_kind_audio),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun SelectionBar(count: Int, onCancel: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Floating,
                shape = RoundedCornerShape(24.dp),
                tint = scheme.primary,
            ),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.gallery_selected, count),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.gallery_cancel))
                }
                Button(
                    onClick = onDelete,
                    // Deleting is destructive, so the button takes the error
                    // hue: the one destructive action on this screen should
                    // not look like an ordinary primary button.
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                ) {
                    Text(text = stringResource(R.string.gallery_delete))
                }
            }
        }
    }
}

private fun Set<String>.toggle(ref: String): Set<String> =
    if (ref in this) this - ref else this + ref

private fun labelRes(filter: GalleryFilter): Int = when (filter) {
    GalleryFilter.ALL -> R.string.gallery_filter_all
    GalleryFilter.IMAGES -> R.string.gallery_filter_images
    GalleryFilter.VIDEOS -> R.string.gallery_filter_videos
    GalleryFilter.AUDIO -> R.string.gallery_filter_audio
    GalleryFilter.FILES -> R.string.gallery_filter_files
}

/**
 * The header's supporting line: the one fact that matters right now.
 *
 * Order of precedence: a running selection, then loading / empty (no line at all),
 * then the total with the long-press hint.
 */
@Composable
private fun subtitleText(
    loading: Boolean,
    total: Int,
    selectionCount: Int,
): String? = when {
    selectionCount > 0 -> stringResource(R.string.gallery_selected, selectionCount)
    loading -> null
    total <= 0 -> null
    else -> stringResource(R.string.gallery_count_hint, total)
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

/** List item fade-in, matching `MotionTokens.item()` (250 ms). */
private const val ITEM_MS = 250

/**
 * Alpha for the empty-state decoration. Low on purpose: decoration must never
 * decide the text's contrast (docs/DEVELOPMENT.md §15.1.3).
 */
private const val DECOR_ALPHA = 0.35f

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

/** `MotionTokens.bouncy()` — a chip or check mark reacting to a tap. */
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

private const val COLUMNS = 3
private val TILE_GAP = 8.dp
private val SELECTED_SCRIM = Color(0x66000000)
