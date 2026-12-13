package com.meteor.memory.core.storage

import java.io.File

/**
 * Enumerates every stored record as a decrypted [Document].
 *
 * Additive companion to the frozen `StorageRouter`: routing alone cannot walk
 * the tree, and `:core-index` needs the same decryption path so it never has to
 * know about keys (archive R6).
 */
fun interface RecordScanner {
    fun scan(): List<Document>
}

/**
 * Decrypts one record file on demand.
 *
 * Separate from [RecordScanner] rather than a method on it: `RecordScanner` is a
 * `fun interface`, and adding a second method would break every lambda that
 * builds one (`IndexSearchService`, the AI tests). A new interface keeps the R2
 * rule — extend by adding, never by changing — and lets the index ask for
 * single-file reads only when the implementation actually offers them.
 */
fun interface RecordReader {
    /** The decoded record, or null when the file is gone or unreadable. */
    fun read(file: File): Document?
}

class PrivateRecordScanner(
    private val rootDir: File,
    private val router: StorageRouter,
) : RecordScanner, RecordReader {

    override fun scan(): List<Document> {
        if (!rootDir.isDirectory) return emptyList()
        return rootDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("md", ignoreCase = true) }
            .mapNotNull { file -> runCatching { router.read(file) }.getOrNull() }
            .toList()
    }

    override fun read(file: File): Document? =
        runCatching { router.read(file) }.getOrNull()
}
