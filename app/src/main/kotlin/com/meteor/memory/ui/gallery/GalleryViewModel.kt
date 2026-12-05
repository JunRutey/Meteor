package com.meteor.memory.ui.gallery

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteor.memory.core.log.AppLog
import com.meteor.memory.core.storage.AlbumRepository
import com.meteor.memory.core.storage.AlbumSortMode
import com.meteor.memory.core.storage.MediaStore
import com.meteor.memory.feature.gallery.GalleryCounts
import com.meteor.memory.feature.gallery.GalleryDay
import com.meteor.memory.feature.gallery.GalleryFilter
import com.meteor.memory.feature.gallery.GalleryImportSource
import com.meteor.memory.feature.gallery.GalleryImportSummary
import com.meteor.memory.feature.gallery.GallerySortMode
import com.meteor.memory.feature.media.MediaImporter
import com.meteor.memory.feature.settings.SettingsRepository
import com.meteor.memory.ui.attachments.AttachmentImportCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

/**
 * The album's state.
 *
 * Media and document imports used to publish **two** parallel banner channels
 * (ADR-078): `importingFile`/`importProgress`/`importSummary` plus
 * `addingMedia`/`addMediaProgress`/`addMediaSummary`, six flows for one idea, and
 * [GalleryScreen] drew two banners that could be on screen at the same time. They
 * are now one channel with a [GalleryImportSource] tag, because the album runs one
 * import at a time — a second entry point is refused while one is running.
 */
@HiltViewModel
class GalleryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val albumRepository: AlbumRepository,
    private val settingsRepository: SettingsRepository,
    private val importCoordinator: AttachmentImportCoordinator,
    private val mediaStore: MediaStore,
    private val appLog: AppLog,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /**
     * Date narrowing from the calendar entry. Mutable so the album can lift it
     * itself: the old header title was the only place it appeared, and there was
     * no way back to the whole album without leaving the screen.
     */
    private val filterDate = MutableStateFlow(
        savedStateHandle.get<String>(ARG_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    )

    private val _days = MutableStateFlow(emptyList<GalleryDay>())
    val days: StateFlow<List<GalleryDay>> = _days.asStateFlow()

    private val _counts = MutableStateFlow(GalleryCounts())
    val counts: StateFlow<GalleryCounts> = _counts.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _dateLabel = MutableStateFlow<String?>(null)
    val dateLabel: StateFlow<String?> = _dateLabel.asStateFlow()

    private val _filter = MutableStateFlow(GalleryFilter.ALL)
    val filter: StateFlow<GalleryFilter> = _filter.asStateFlow()

    private val _sortMode = MutableStateFlow(GallerySortMode.IMPORT_DATE)
    val sortMode: StateFlow<GallerySortMode> = _sortMode.asStateFlow()

    /** Non-null while a batch is being encrypted into the archive. */
    private val _importing = MutableStateFlow<GalleryImportSource?>(null)
    val importing: StateFlow<GalleryImportSource?> = _importing.asStateFlow()

    private val _importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val importProgress: StateFlow<Pair<Int, Int>?> = _importProgress.asStateFlow()

    private val _importSummary = MutableStateFlow<GalleryImportSummary?>(null)
    val importSummary: StateFlow<GalleryImportSummary?> = _importSummary.asStateFlow()

    /** True when the grid stopped at [MAX_ITEMS] and older entries exist. */
    private val _truncated = MutableStateFlow(false)
    val truncated: StateFlow<Boolean> = _truncated.asStateFlow()

    private var refreshInProgress = false
    private var refreshPending = false

    init {
        // Load the persisted sort choice, then scan.
        viewModelScope.launch {
            runCatching { settingsRepository.settings.first() }
                .onSuccess { settings ->
                    _sortMode.value = when (settings.albumSortMode) {
                        AlbumSortMode.SOURCE_DATE.name -> GallerySortMode.SOURCE_DATE
                        else -> GallerySortMode.IMPORT_DATE
                    }
                }
                .onFailure { error -> appLog.warn(TAG, "album sort preference unreadable", error) }
            refresh()
        }
    }

    fun setFilter(filter: GalleryFilter) {
        if (_filter.value == filter) return
        _filter.value = filter
        refresh()
    }

    /** Drops the calendar's date narrowing and shows the whole album again. */
    fun clearDateFilter() {
        if (filterDate.value == null) return
        filterDate.value = null
        refresh()
    }

    fun setSortMode(mode: GallerySortMode) {
        if (_sortMode.value == mode) return
        _sortMode.value = mode
        viewModelScope.launch {
            runCatching {
                settingsRepository.setAlbumSortMode(AlbumMapping.toStorageSort(mode).name)
            }.onFailure { error -> appLog.warn(TAG, "album sort preference write failed", error) }
            refresh()
        }
    }

    /** Deletes the encrypted files behind [refs], then rebuilds the album. */
    fun delete(refs: List<String>) {
        if (refs.isEmpty()) return
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) {
                refs.count { ref -> runCatching { albumRepository.delete(ref) }.getOrDefault(false) }
            }
            appLog.info(TAG, "deleted $removed/${refs.size} media")
            refresh()
        }
    }

    /**
     * Imports picked documents into the archive (ADR-065).
     *
     * Files land unowned (`personId = null`); the person detail page imports
     * under its own person instead. The text index is refreshed by the
     * coordinator so search sees the new content immediately.
     */
    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _importing.value != null) return
        viewModelScope.launch {
            _importing.value = GalleryImportSource.FILES
            _importProgress.value = 0 to uris.size
            _importSummary.value = null
            val summary = try {
                importCoordinator.importAll(
                    uris = uris,
                    personId = null,
                ) { done, total ->
                    _importProgress.value = done to total
                }
            } finally {
                _importing.value = null
                _importProgress.value = null
            }
            _importSummary.value = GalleryImportSummary(
                source = GalleryImportSource.FILES,
                imported = summary.imported,
                failed = summary.failed,
                skipped = summary.skipped,
                indexFailed = summary.indexFailed,
            )
            refresh()
        }
    }

    /**
     * Imports device media (images / video / audio) into the archive (ADR-068).
     *
     * The files come from the system picker and land unowned (`personId = null`).
     * [MediaImporter] already skips a file whose hash is in the archive, so
     * re-picking a photo is not a duplicate.
     *
     * **Serial on purpose**: several large videos imported at once fight for IO
     * and for the media payload key, and the progress banner could not say how
     * far along a parallel batch is. One at a time also keeps peak memory at one
     * file. [MediaImporter.import] returns null per unreadable/unwanted file
     * instead of throwing, so one rejection does not abandon the rest of the batch.
     */
    fun importMedia(uris: List<Uri>) {
        if (uris.isEmpty() || _importing.value != null) return
        viewModelScope.launch {
            _importing.value = GalleryImportSource.MEDIA
            _importSummary.value = null
            _importProgress.value = 0 to uris.size
            var imported = 0
            var failed = 0
            val completed = try {
                withContext(Dispatchers.IO) {
                    val importer = MediaImporter(context.contentResolver, mediaStore)
                    for ((index, uri) in uris.withIndex()) {
                        val stored = runCatching { importer.import(uri, personId = null) }
                            .onFailure { appLog.warn(TAG, "media import failed: $uri", it) }
                            .getOrNull()
                        if (stored != null) imported++ else failed++
                        _importProgress.value = (index + 1) to uris.size
                    }
                }
                true
            } catch (cancelled: CancellationException) {
                // 页面被销毁时 viewModelScope 一起取消：批量导入到此为止，
                // 不再对外报告一个没跑完的结果。
                throw cancelled
            } catch (error: Exception) {
                appLog.warn(TAG, "media import batch failed", error)
                false
            } finally {
                _importing.value = null
                _importProgress.value = null
            }

            if (completed) {
                _importSummary.value = GalleryImportSummary(
                    source = GalleryImportSource.MEDIA,
                    imported = imported,
                    failed = failed,
                )
                appLog.info(TAG, "media import finished: $imported ok, $failed failed")
            }
            refresh()
        }
    }

    /** Clears the last import result once the banner was dismissed. */
    fun clearImportSummary() {
        _importSummary.value = null
    }

    fun refresh() {
        if (refreshInProgress) {
            refreshPending = true
            return
        }
        refreshInProgress = true
        viewModelScope.launch {
            if (_days.value.isEmpty()) _loading.value = true
            try {
                val locale = Locale.getDefault()
                val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(locale)
                    .withZone(ZoneId.systemDefault())
                val zone = ZoneId.systemDefault()
                val requestedDate = filterDate.value
                _dateLabel.value = requestedDate?.let { date ->
                    dayFormat.format(date.atStartOfDay(zone).toInstant())
                }
                val mode = AlbumMapping.toStorageSort(_sortMode.value)
                val kinds = AlbumMapping.toKinds(_filter.value)
                val loaded = withContext(Dispatchers.IO) {
                    // Read every kind once: the chip row needs counts over the whole
                    // archive, while the grid needs the narrowed list. Two narrow
                    // reads would scan the stores twice for the same information.
                    val all = albumRepository.entries()
                    val counts = AlbumMapping.counts(all)
                    // Narrow by kind in the repository's model, then cap: taking the
                    // first MAX_ITEMS before the kind filter emptied the grid once the
                    // archive grew past the cap (the newest 120 items could all be
                    // images, leaving the 「文件」 chip with nothing to show).
                    val narrowed = if (kinds == null) all else all.filter { it.kind in kinds }
                    val sorted = albumRepository.sorted(narrowed, mode)
                    val byDate = if (requestedDate == null) {
                        sorted
                    } else {
                        sorted.filter { entry ->
                            entry.importedAt.atZone(zone).toLocalDate() == requestedDate
                        }
                    }
                    Loaded(
                        days = AlbumMapping.groupByDay(
                            byDate.take(MAX_ITEMS),
                            { date -> dayFormat.format(date) },
                            zone,
                        ),
                        counts = counts,
                        truncated = byDate.size > MAX_ITEMS,
                    )
                }
                _days.value = loaded.days
                _counts.value = loaded.counts
                _truncated.value = loaded.truncated
                // A chip disappears when its kind runs out (the last file was
                // deleted). Leaving the filter on a kind that is no longer offered
                // would show an empty grid with no selected chip and no way back,
                // so fall back to 全部 — one refresh, not a loop.
                if (_filter.value !in loaded.counts.available) {
                    _filter.value = GalleryFilter.ALL
                    if (loaded.counts.total > 0) refreshPending = true
                }
                appLog.debug(TAG, "album loaded ${loaded.days.sumOf { it.items.size }} media")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                appLog.warn(TAG, "album refresh failed", error)
            } finally {
                refreshInProgress = false
                _loading.value = false
                if (refreshPending) {
                    refreshPending = false
                    refresh()
                }
            }
        }
    }

    private class Loaded(
        val days: List<GalleryDay>,
        val counts: GalleryCounts,
        val truncated: Boolean,
    )

    companion object {
        const val ARG_DATE = "date"
        const val TAG = "Gallery"
        const val MAX_ITEMS = 120
    }
}
