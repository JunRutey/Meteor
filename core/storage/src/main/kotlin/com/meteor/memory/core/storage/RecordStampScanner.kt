package com.meteor.memory.core.storage

import java.io.File

/**
 * A record file as it sits on disk, before decryption.
 *
 * Incremental indexing needs to answer "did this file change?" without paying
 * for a decrypt, and the only cheap signal is the filesystem's own: size plus
 * last-modified time. Both are recorded in the index and compared on the next
 * pass, so an unchanged record is never read again.
 */
data class RecordStamp(
    /** Archive-relative path with `/` separators, matching what the index stores. */
    val sourcePath: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
)

/**
 * Filesystem view of the archive, without decrypting anything.
 *
 * Additive companion to [RecordScanner], following the same R2 rule the rest of
 * this module uses: a new interface rather than a method on a frozen one.
 * `:core-index` consumes this to decide which records to re-read, then decrypts
 * only those through [RecordScanner]-equivalent calls.
 *
 * Implementations must return every record file — the index cannot tell "deleted"
 * from "not listed" otherwise.
 */
fun interface RecordStampScanner {
    fun stamps(): List<RecordStamp>
}

class PrivateRecordStampScanner(
    private val rootDir: File,
) : RecordStampScanner {

    override fun stamps(): List<RecordStamp> {
        if (!rootDir.isDirectory) return emptyList()
        return rootDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("md", ignoreCase = true) }
            .mapNotNull { file ->
                val relative = runCatching { file.relativeTo(rootDir) }.getOrNull() ?: return@mapNotNull null
                RecordStamp(
                    sourcePath = relative.invariantSeparatorsPath,
                    sizeBytes = file.length(),
                    modifiedAtMillis = file.lastModified(),
                )
            }
            .toList()
    }
}
