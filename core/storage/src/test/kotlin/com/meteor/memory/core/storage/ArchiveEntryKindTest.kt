package com.meteor.memory.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Classification of archive paths for the export/import dispatcher.
 *
 * The rule this file exists for: a media `.data.enc` payload must be recognised
 * as [ArchiveEntryKind.Media] with `isPayload = true`, because that is what makes
 * the router stream it instead of reading the whole (potentially multi-gigabyte)
 * frame into memory. Before this classifier existed the media branch was missing
 * entirely, so every media payload fell through to the generic path, was read
 * whole and — since a chunked frame cannot be opened by a whole-file decrypt —
 * was copied back out as ciphertext after paying for the full read.
 */
class ArchiveEntryKindTest {

    private val id = "0123456789abcdef0123456789abcdef"
    private val personId = "3f2a9c1e8b7d4a5f6c0e9d8b7a6f5e4d"

    // --- media ------------------------------------------------------------

    @Test
    fun `media payload is recognised as the streamable kind`() {
        val kind = ArchiveEntryKind.of("数字遗产/媒体/_self/$id.data.enc")

        assertEquals(ArchiveEntryKind.Media(id, personId = null, isPayload = true), kind)
    }

    @Test
    fun `media payload under a person keeps that owner`() {
        val kind = ArchiveEntryKind.of("数字遗产/媒体/$personId/$id.data.enc")

        assertEquals(ArchiveEntryKind.Media(id, personId = personId, isPayload = true), kind)
    }

    @Test
    fun `media sidecars are media but not payloads`() {
        val metadata = ArchiveEntryKind.of("数字遗产/媒体/_self/$id.meta.enc")
        val thumbnail = ArchiveEntryKind.of("数字遗产/媒体/_self/$id.thumb.enc")

        assertEquals(ArchiveEntryKind.Media(id, personId = null, isPayload = false), metadata)
        assertEquals(ArchiveEntryKind.Media(id, personId = null, isPayload = false), thumbnail)
    }

    @Test
    fun `media rejects an id that is not 32 lowercase hex`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/媒体/_self/short.data.enc"))
        assertEquals(
            ArchiveEntryKind.Unknown,
            ArchiveEntryKind.of("数字遗产/媒体/_self/0123456789ABCDEF0123456789ABCDEF.data.enc"),
        )
    }

    @Test
    fun `media rejects an owner that is not self or a person id`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/媒体/../$id.data.enc"))
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/媒体/$id.data.enc"))
    }

    @Test
    fun `media rejects an unknown suffix`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/媒体/_self/$id.txt"))
    }

    // --- attachment -------------------------------------------------------

    @Test
    fun `attachment payload is recognised with its owner`() {
        assertEquals(
            ArchiveEntryKind.Attachment(id, personId = null),
            ArchiveEntryKind.of("数字遗产/附件/_self/$id.data.enc"),
        )
        assertEquals(
            ArchiveEntryKind.Attachment(id, personId = personId),
            ArchiveEntryKind.of("数字遗产/附件/$personId/$id.data.enc"),
        )
    }

    @Test
    fun `attachment sidecars are not attachments`() {
        // The dispatcher only routes the payload through the store; sidecars take
        // the generic path, exactly as before.
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/附件/_self/$id.meta.enc"))
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/附件/_self/$id.text.enc"))
    }

    // --- image ------------------------------------------------------------

    @Test
    fun `image keeps the whole relative path as its token`() {
        val path = "数字遗产/图片/_self/0b7c2f4e-1a2b-4c3d-8e9f-0123456789ab.enc"

        assertEquals(ArchiveEntryKind.Image(path), ArchiveEntryKind.of(path))
    }

    @Test
    fun `image rejects a bare extension and a bad owner`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/图片/_self/.enc"))
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/图片/../x.enc"))
    }

    // --- everything else --------------------------------------------------

    @Test
    fun `records and unknown trees take the generic path`() {
        assertEquals(
            ArchiveEntryKind.Unknown,
            ArchiveEntryKind.of("时光轴/心情/日记/2026/2026-11-15.md"),
        )
        assertEquals(
            ArchiveEntryKind.Unknown,
            ArchiveEntryKind.of("记忆档案/人际关系/$personId/profile.md"),
        )
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("设置/backup-settings.json"))
    }

    @Test
    fun `a nested path deeper than the store layout is not a store entry`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/媒体/_self/extra/$id.data.enc"))
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("数字遗产/图片/_self/extra/x.enc"))
    }

    @Test
    fun `a path outside the archive legacy tree is not a store entry`() {
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("我的人生/数字遗产/媒体/_self/$id.data.enc"))
        assertEquals(ArchiveEntryKind.Unknown, ArchiveEntryKind.of("$id.data.enc"))
    }

    /**
     * The one invariant the export dispatcher relies on: only a media payload is
     * streamed, so every other classification must be safe to read whole.
     */
    @Test
    fun `only the media payload claims to be streamable`() {
        val kinds = listOf(
            ArchiveEntryKind.of("数字遗产/媒体/_self/$id.data.enc"),
            ArchiveEntryKind.of("数字遗产/媒体/_self/$id.meta.enc"),
            ArchiveEntryKind.of("数字遗产/附件/_self/$id.data.enc"),
            ArchiveEntryKind.of("数字遗产/图片/_self/x.enc"),
            ArchiveEntryKind.of("时光轴/心情/2026-11-15.md"),
        )

        val streamable = kinds.filterIsInstance<ArchiveEntryKind.Media>().filter { it.isPayload }
        assertEquals(1, streamable.size)
        assertTrue(streamable.single().isPayload)
    }
}
