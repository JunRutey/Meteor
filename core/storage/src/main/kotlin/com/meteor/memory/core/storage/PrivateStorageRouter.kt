package com.meteor.memory.core.storage

import android.content.Context
import android.net.Uri
import com.meteor.memory.core.crypto.FileCrypto
import com.meteor.memory.core.time.TimeModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Filesystem-backed implementation of the frozen [StorageRouter] contract.
 *
 * Encryption is transparent to callers: [read] hands back plaintext, [write]
 * encrypts on the way out. Nothing above this class ever sees ciphertext.
 *
 * Backups are deliberately plaintext (ADR-004): the Keystore key is device
 * bound, so a ciphertext backup would be unreadable on a new device.
 */
class PrivateStorageRouter(
    private val context: Context,
    private val crypto: FileCrypto,
    private val time: TimeModule,
    /**
     * Payload key for images written by this build (ADR-067). Defaults to
     * [crypto] so a router built without it keeps the pre-ADR-067 behaviour.
     */
    private val mediaKeyCrypto: FileCrypto = crypto,
) : StorageRouter {

    private val layout = StorageLayout(File(context.filesDir, StorageLayout.ROOT_NAME))
    private val attachmentStore = EncryptedAttachmentStore(layout.rootDir(), crypto, mediaKeyCrypto)
    private val imageStore = EncryptedImageStore(layout.rootDir(), crypto, mediaKeyCrypto)

    override fun route(personId: String?, type: RecordType, date: LocalDate): File =
        layout.fileFor(personId, type, date)

    override fun read(file: File): Document {
        if (!file.exists()) throw StorageException("missing file: ${file.name}")
        return DocumentCodec.decode(file, file.readBytes(), crypto, time)
    }

    override fun write(file: File, doc: Document) {
        file.parentFile?.mkdirs()
        val header = DocumentHeader(
            personId = doc.personId,
            type = doc.type,
            timestamp = doc.timestamp,
            source = doc.source,
        )
        val stamped = time.stamp(doc.body, doc.timestamp)
        file.writeBytes(DocumentCodec.encode(header, stamped, crypto))
    }

    override suspend fun exportTo(zipUri: Uri) = withContext(Dispatchers.IO) {
        val root = layout.rootDir()
        if (!root.exists()) throw StorageException("nothing to export yet")

        val stream = context.contentResolver.openOutputStream(zipUri)
            ?: throw StorageException("cannot open export destination")

        stream.use { raw ->
            ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
                exportDirectory(root, root, zip)
            }
        }
        Unit
    }

    override suspend fun importFrom(zipUri: Uri) = withContext(Dispatchers.IO) {
        val root = layout.rootDir()
        val stream = context.contentResolver.openInputStream(zipUri)
            ?: throw StorageException("cannot open backup archive")

        // Attachment id → chunk count of the payload this import wrote. Local to
        // the call (never a field) so two imports cannot corrupt each other, and
        // flushed only once the zip is exhausted: the sidecar entry can arrive
        // before its payload, so re-stamping inline would race the entry order.
        val restoredChunkCounts = LinkedHashMap<String, Int>()
        try {
            stream.use { raw ->
                ZipInputStream(raw).use { zip ->
                    var entry: ZipEntry? = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) importEntry(root, entry, zip, restoredChunkCounts)
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        } finally {
            // Also on a failed import: whatever payloads already reached the disk
            // must not be left with a sidecar that disagrees with them. One bad
            // re-stamp must not hide the original failure either.
            restoredChunkCounts.forEach { (id, chunkCount) ->
                runCatching { attachmentStore.rewriteChunkCount(id, chunkCount) }
            }
        }
        Unit
    }

    // --- export ------------------------------------------------------------

    private fun exportDirectory(root: File, dir: File, zip: ZipOutputStream) {
        val children = dir.listFiles() ?: return
        for (child in children.sortedBy { it.name }) {
            if (child.isDirectory) {
                exportDirectory(root, child, zip)
                continue
            }
            val relative = child.relativeTo(root).invariantSeparatorsPath
            val entryName = "${root.name}/$relative"
            zip.putNextEntry(ZipEntry(entryName))
            exportEntry(relative, child, zip)
            zip.closeEntry()
        }
    }

    /**
     * Writes one archive entry, streaming whenever the payload can be large.
     *
     * Every binary family is decrypted through its own store so the plaintext is
     * produced chunk by chunk. The `else` branch is text, sidecars and unknown
     * files — all of them small by construction, so a whole-file read there
     * cannot exhaust the heap. The one family that could was media, and it now
     * has its own streaming branch (see [copyMediaPlaintext]).
     */
    private fun exportEntry(relative: String, file: File, zip: ZipOutputStream) {
        when (val kind = ArchiveEntryKind.of(relative)) {
            is ArchiveEntryKind.Attachment -> attachmentStore.copyDecrypted(kind.id, zip)
            is ArchiveEntryKind.Media -> copyMediaPlaintext(kind, file, zip)
            // An image written after ADR-067 is a chunked frame, which the
            // whole-file decrypt in plaintextOf() cannot open.
            is ArchiveEntryKind.Image -> zip.write(imagePlaintext(kind.token, file))
            ArchiveEntryKind.Unknown -> zip.write(plaintextOf(file))
        }
    }

    /**
     * Streams one media file to the archive.
     *
     * A `.data.enc` payload is a v3 chunked frame that may be a multi-gigabyte
     * video, so it is decrypted through [ChunkedEncryptedFile] straight into the
     * zip. The whole point of ADR-062/ADR-067 is that such a file never sits in
     * the heap; reading it whole here aborted the export with an OOM long before
     * `MediaArchiveExporter` got a chance to replace the entry.
     *
     * The sidecars (`.meta.enc`, `.thumb.enc`) are small and are written as
     * whole-file ciphertext under the Keystore key, not the media data key
     * (ADR-067 §三.2), so they take [crypto] and a bounded read.
     */
    private fun copyMediaPlaintext(payload: ArchiveEntryKind.Media, file: File, zip: ZipOutputStream) {
        if (payload.isPayload) {
            ChunkedEncryptedFile.copyDecrypted(
                source = file,
                magic = MEDIA_DATA_MAGIC,
                cryptoFor = ::mediaCryptoFor,
                output = zip,
            )
            return
        }
        val bytes = file.readBytes()
        zip.write(runCatching { crypto.decrypt(bytes) }.getOrDefault(bytes))
    }

    /**
     * Payload key for a chunked frame, chosen by its on-disk version (ADR-067).
     *
     * v1/v2 frames were written with the Keystore key, v3 with the in-process
     * media data key; this mirrors `EncryptedMediaStore.cryptoFor`.
     */
    private fun mediaCryptoFor(version: Int): FileCrypto =
        if (version >= ChunkedEncryptedFile.FORMAT_VERSION_MEDIA_KEY) mediaKeyCrypto else crypto

    /**
     * Decrypted bytes of one stored image.
     *
     * Buffered on purpose: an unreadable image used to be copied through as raw
     * bytes rather than aborting the whole export, so the failure has to be
     * detected before anything reaches the zip. Images are small (the editor
     * compresses to a 1568 px longest edge), so this costs no more than the
     * whole-file read it replaces.
     */
    private fun imagePlaintext(token: String, file: File): ByteArray =
        imageStore.load(token) ?: plaintextOf(file)

    /**
     * Readable Markdown for records, decrypted bytes for anything small.
     *
     * Only reached for entries no store above claimed: text, sidecars and
     * unknown files. Media payloads never arrive here — they are streamed by
     * [copyMediaPlaintext] — so the whole-file read below is bounded by the
     * small-file guarantee those callers already provide.
     */
    private fun plaintextOf(file: File): ByteArray {
        val bytes = file.readBytes()
        if (file.extension.equals("md", ignoreCase = true)) {
            val doc = runCatching { DocumentCodec.decode(file, bytes, crypto, time) }.getOrNull()
            if (doc != null) {
                val header = DocumentHeader(doc.personId, doc.type, doc.timestamp, doc.source)
                return DocumentCodec.encodePlaintext(header, time.stamp(doc.body, doc.timestamp))
            }
            return bytes
        }
        return runCatching { crypto.decrypt(bytes) }.getOrDefault(bytes)
    }

    // --- import ------------------------------------------------------------

    private fun importEntry(
        root: File,
        entry: ZipEntry,
        input: InputStream,
        restoredChunkCounts: MutableMap<String, Int>,
    ) {
        val relative = safeRelativePath(entry.name) ?: throw StorageException("illegal entry: ${entry.name}")
        val target = File(root, relative)

        val rootPath = root.canonicalPath
        if (!target.canonicalPath.startsWith(rootPath + File.separator)) {
            throw StorageException("entry escapes archive root: ${entry.name}")
        }

        target.parentFile?.mkdirs()
        val kind = ArchiveEntryKind.of(relative)
        if (kind is ArchiveEntryKind.Attachment) {
            // The payload is re-framed with this build's chunk size, so the
            // sidecar's chunk count is re-stamped after the whole zip is read.
            restoredChunkCounts[kind.id] = attachmentStore.restorePayload(
                id = kind.id,
                personId = kind.personId,
                input = input,
            )
            return
        }

        val bytes = input.readBytes()
        if (target.extension.equals("md", ignoreCase = true)) {
            val plain = DocumentCodec.decodePlaintext(bytes)
            if (plain != null) {
                val (header, body) = plain
                target.writeBytes(DocumentCodec.encode(header, body, crypto))
                return
            }
        }
        // An image re-enters through the image store so it lands as a chunked
        // frame under the key this build uses, and its token still resolves
        // (ADR-067). The bytes in the archive are already plaintext. A store that
        // cannot honour the fixed token returns null, and the fallback below then
        // keeps the image rather than dropping it.
        if (kind is ArchiveEntryKind.Image) {
            val restored = runCatching { imageStore.restore(kind.token, bytes) }.getOrNull()
            if (restored != null) return
        }
        // Anything else unrecognised: re-encrypt whole bytes with this device's key.
        target.writeBytes(crypto.encrypt(bytes))
    }

    /**
     * Strips the leading `我的人生/` prefix and rejects traversal, absolute
     * paths and drive letters before anything touches the filesystem.
     */
    private fun safeRelativePath(entryName: String): String? {
        val normalized = entryName.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.contains("..") || normalized.contains(':')) return null
        if (normalized == StorageLayout.ROOT_NAME) return null

        val prefix = "${StorageLayout.ROOT_NAME}/"
        val relative = if (normalized.startsWith(prefix)) normalized.removePrefix(prefix) else normalized
        return relative.takeIf { it.isNotBlank() }
    }

    private companion object {
        /** Chunked-frame magic for media payloads; `MEDI` (`EncryptedMediaStore`). */
        const val MEDIA_DATA_MAGIC = 0x4D454449
    }
}
