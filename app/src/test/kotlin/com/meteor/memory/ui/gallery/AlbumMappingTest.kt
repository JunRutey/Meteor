package com.meteor.memory.ui.gallery

import com.meteor.memory.core.storage.AlbumEntry
import com.meteor.memory.core.storage.AlbumKind
import com.meteor.memory.core.storage.AlbumSortMode
import com.meteor.memory.feature.gallery.GalleryFilter
import com.meteor.memory.feature.gallery.GalleryKind
import com.meteor.memory.feature.gallery.GallerySortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * `AlbumMapping` is the only place `core-storage` types become the album's UI
 * model, so a wrong branch here shows up as a mislabelled tile or an empty filter
 * rather than as a crash. ADR-052 §6 asked for these tests explicitly and the
 * archive listed them as an open gap; ADR-078's chip row made the counts rule
 * load-bearing, so it is covered too.
 */
class AlbumMappingTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun entry(
        ref: String,
        kind: AlbumKind,
        day: String,
        fileName: String? = null,
        durationMs: Long? = null,
        sizeBytes: Long? = null,
    ) = AlbumEntry(
        ref = ref,
        kind = kind,
        personId = null,
        fileName = fileName,
        mimeType = null,
        sourceDate = null,
        importedAt = LocalDate.parse(day).atStartOfDay(zone).toInstant(),
        width = null,
        height = null,
        durationMs = durationMs,
        hasThumbnail = false,
        sizeBytes = sizeBytes,
    )

    @Test
    fun `every storage kind maps onto a UI kind`() {
        assertEquals(GalleryKind.IMAGE, AlbumMapping.toUiKind(AlbumKind.IMAGE))
        assertEquals(GalleryKind.VIDEO, AlbumMapping.toUiKind(AlbumKind.VIDEO))
        assertEquals(GalleryKind.AUDIO, AlbumMapping.toUiKind(AlbumKind.AUDIO))
        assertEquals(GalleryKind.FILE, AlbumMapping.toUiKind(AlbumKind.FILE))
    }

    @Test
    fun `sort modes round trip`() {
        assertEquals(AlbumSortMode.SOURCE_DATE, AlbumMapping.toStorageSort(GallerySortMode.SOURCE_DATE))
        assertEquals(AlbumSortMode.IMPORT_DATE, AlbumMapping.toStorageSort(GallerySortMode.IMPORT_DATE))
    }

    @Test
    fun `filters narrow to the storage kinds they name`() {
        assertNull(AlbumMapping.toKinds(GalleryFilter.ALL))
        assertEquals(setOf(AlbumKind.IMAGE), AlbumMapping.toKinds(GalleryFilter.IMAGES))
        assertEquals(setOf(AlbumKind.VIDEO), AlbumMapping.toKinds(GalleryFilter.VIDEOS))
        assertEquals(setOf(AlbumKind.AUDIO), AlbumMapping.toKinds(GalleryFilter.AUDIO))
        assertEquals(setOf(AlbumKind.FILE), AlbumMapping.toKinds(GalleryFilter.FILES))
    }

    @Test
    fun `entry fields survive the mapping`() {
        val item = AlbumMapping.toItem(
            entry(
                ref = "meteor://media/abc",
                kind = AlbumKind.VIDEO,
                day = "2026-03-04",
                fileName = "clip.mp4",
                durationMs = 12_000,
            ),
        )
        assertEquals("meteor://media/abc", item.ref)
        assertEquals(GalleryKind.VIDEO, item.kind)
        assertEquals("clip.mp4", item.fileName)
        assertEquals(12_000L, item.durationMs)
    }

    @Test
    fun `counts tally each kind and ignore the others`() {
        val counts = AlbumMapping.counts(
            listOf(
                entry("a", AlbumKind.IMAGE, "2026-01-01"),
                entry("b", AlbumKind.IMAGE, "2026-01-02"),
                entry("c", AlbumKind.VIDEO, "2026-01-02"),
                entry("d", AlbumKind.FILE, "2026-01-03", sizeBytes = 10),
            ),
        )
        assertEquals(2, counts.images)
        assertEquals(1, counts.videos)
        assertEquals(0, counts.audio)
        assertEquals(1, counts.files)
        assertEquals(4, counts.total)
    }

    @Test
    fun `counts of an empty archive are all zero`() {
        val counts = AlbumMapping.counts(emptyList())
        assertEquals(0, counts.total)
        assertEquals(listOf(GalleryFilter.ALL), counts.available)
    }

    @Test
    fun `days are grouped newest first and keep the repository order inside`() {
        val days = AlbumMapping.groupByDay(
            listOf(
                entry("new-1", AlbumKind.IMAGE, "2026-05-02"),
                entry("new-2", AlbumKind.IMAGE, "2026-05-02"),
                entry("old-1", AlbumKind.IMAGE, "2026-04-30"),
            ),
            dayLabel = { it.toString() },
            zone = zone,
        )
        assertEquals(listOf("2026-05-02", "2026-04-30"), days.map { it.label })
        assertEquals(listOf("new-1", "new-2"), days.first().items.map { it.ref })
        assertEquals(1, days.last().items.size)
    }

    @Test
    fun `grouping an empty list yields no days`() {
        assertTrue(
            AlbumMapping.groupByDay(emptyList(), dayLabel = { it.toString() }, zone = zone).isEmpty(),
        )
    }

    @Test
    fun `a late entry on the same day lands in that day only`() {
        val days = AlbumMapping.groupByDay(
            listOf(
                entry("evening", AlbumKind.IMAGE, "2026-06-01").copy(
                    importedAt = Instant.parse("2026-06-01T13:30:00Z"),
                ),
                entry("morning", AlbumKind.IMAGE, "2026-06-01").copy(
                    importedAt = Instant.parse("2026-06-01T01:30:00Z"),
                ),
            ),
            dayLabel = { it.toString() },
            zone = zone,
        )
        assertEquals(1, days.size)
        assertEquals(listOf("evening", "morning"), days.single().items.map { it.ref })
    }
}
