package com.meteor.memory.feature.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which filter chips the album offers (ADR-078).
 *
 * The rule was buried in a `when` inside a composable, so a wrong branch meant a
 * chip that led into an empty grid — the exact complaint that produced ADR-065 —
 * and nothing but a device could catch it. [GalleryCounts] is plain Kotlin, so the
 * rule is pinned here instead.
 */
class GalleryCountsTest {

    @Test
    fun `empty archive offers only the all chip`() {
        val counts = GalleryCounts()
        assertEquals(0, counts.total)
        assertEquals(listOf(GalleryFilter.ALL), counts.available)
    }

    @Test
    fun `chips follow the display order and skip empty kinds`() {
        // Images and files only: 视频 / 音频 must not appear between them.
        val counts = GalleryCounts(images = 3, files = 1)
        assertEquals(
            listOf(GalleryFilter.ALL, GalleryFilter.IMAGES, GalleryFilter.FILES),
            counts.available,
        )
    }

    @Test
    fun `every present kind appears in one order`() {
        val counts = GalleryCounts(images = 1, videos = 2, audio = 3, files = 4)
        assertEquals(
            listOf(
                GalleryFilter.ALL,
                GalleryFilter.IMAGES,
                GalleryFilter.VIDEOS,
                GalleryFilter.AUDIO,
                GalleryFilter.FILES,
            ),
            counts.available,
        )
        assertEquals(10, counts.total)
    }

    @Test
    fun `audio alone still offers its own chip`() {
        val counts = GalleryCounts(audio = 2)
        assertEquals(listOf(GalleryFilter.ALL, GalleryFilter.AUDIO), counts.available)
    }

    @Test
    fun `count of a filter is the number that chip would show`() {
        val counts = GalleryCounts(images = 2, videos = 5, audio = 0, files = 1)
        assertEquals(8, counts.of(GalleryFilter.ALL))
        assertEquals(2, counts.of(GalleryFilter.IMAGES))
        assertEquals(5, counts.of(GalleryFilter.VIDEOS))
        assertEquals(0, counts.of(GalleryFilter.AUDIO))
        assertEquals(1, counts.of(GalleryFilter.FILES))
    }

    @Test
    fun `a kind that is present is always offered more than zero`() {
        val counts = GalleryCounts(images = 1, videos = 1, audio = 1, files = 1)
        counts.available.filter { it != GalleryFilter.ALL }.forEach { filter ->
            assertTrue("chip $filter was offered but counts 0", counts.of(filter) > 0)
        }
    }
}
