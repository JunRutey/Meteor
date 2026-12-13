package com.meteor.memory.core.index

import com.meteor.memory.core.storage.RecordStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which records an incremental rebuild has to touch.
 *
 * These are the rules that decide whether a launch decrypts the whole archive or
 * none of it, and whether a deleted diary stays searchable. Both failure modes
 * are silent, which is why they are pinned here rather than left to the
 * `Context`-bound index class that cannot be unit-tested.
 */
class IndexRebuildPlanTest {

    private fun stamp(path: String, size: Long = 100L, mtime: Long = 1_000L) =
        RecordStamp(sourcePath = path, sizeBytes = size, modifiedAtMillis = mtime)

    @Test
    fun `an unchanged archive needs no work at all`() {
        val stamps = listOf(stamp("a.md"), stamp("b.md"))
        val known = mapOf("a.md" to (100L to 1_000L), "b.md" to (100L to 1_000L))

        val plan = IndexRebuildPlan.plan(stamps, known)

        assertTrue(plan.isEmpty)
    }

    @Test
    fun `a file the index has never seen is re-read`() {
        val plan = IndexRebuildPlan.plan(
            stamps = listOf(stamp("new.md")),
            known = emptyMap(),
        )

        assertEquals(listOf("new.md"), plan.changed.map { it.sourcePath })
        assertTrue(plan.removed.isEmpty())
    }

    @Test
    fun `a size change is enough to re-read`() {
        val plan = IndexRebuildPlan.plan(
            stamps = listOf(stamp("a.md", size = 200L)),
            known = mapOf("a.md" to (100L to 1_000L)),
        )

        assertEquals(listOf("a.md"), plan.changed.map { it.sourcePath })
    }

    @Test
    fun `a mtime change alone is enough to re-read`() {
        val plan = IndexRebuildPlan.plan(
            stamps = listOf(stamp("a.md", mtime = 2_000L)),
            known = mapOf("a.md" to (100L to 1_000L)),
        )

        assertEquals(listOf("a.md"), plan.changed.map { it.sourcePath })
    }

    @Test
    fun `a path with no file behind it is dropped`() {
        val plan = IndexRebuildPlan.plan(
            stamps = emptyList(),
            known = mapOf("gone.md" to (100L to 1_000L)),
        )

        assertEquals(listOf("gone.md"), plan.removed)
        assertTrue(plan.changed.isEmpty())
    }

    @Test
    fun `changed and removed are reported together`() {
        val plan = IndexRebuildPlan.plan(
            stamps = listOf(stamp("kept.md"), stamp("touched.md", size = 5L)),
            known = mapOf(
                "kept.md" to (100L to 1_000L),
                "touched.md" to (100L to 1_000L),
                "deleted.md" to (100L to 1_000L),
            ),
        )

        assertEquals(listOf("touched.md"), plan.changed.map { it.sourcePath })
        assertEquals(listOf("deleted.md"), plan.removed)
    }

    /**
     * The index is derived data: an empty archive must clear every row rather
     * than leaving stale hits behind.
     */
    @Test
    fun `an emptied archive drops everything`() {
        val plan = IndexRebuildPlan.plan(
            stamps = emptyList(),
            known = mapOf("a.md" to (1L to 1L), "b.md" to (1L to 1L)),
        )

        assertEquals(setOf("a.md", "b.md"), plan.removed.toSet())
    }

    @Test
    fun `a first run over a populated archive re-reads all of it`() {
        val stamps = listOf(stamp("a.md"), stamp("b.md"), stamp("c.md"))

        val plan = IndexRebuildPlan.plan(stamps, known = emptyMap())

        assertEquals(3, plan.changed.size)
        assertTrue(plan.removed.isEmpty())
    }
}
