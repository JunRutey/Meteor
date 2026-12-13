package com.meteor.memory.core.storage

/**
 * What one archive-relative path is, for the export/import dispatcher.
 *
 * Kept as a pure classifier rather than three private predicates on
 * `PrivateStorageRouter` because that class needs a `Context` and therefore
 * cannot be unit-tested. The classification is the part that actually has rules
 * — a wrong answer silently decides whether a payload is streamed or read whole
 * — so it is the part worth pinning down with tests.
 *
 * Every rule mirrors the store that writes the file:
 *
 * | kind | written by | layout |
 * |---|---|---|
 * | [Image] | `EncryptedImageStore` | `数字遗产/图片/<owner>/<file>.enc` |
 * | [Attachment] | `EncryptedAttachmentStore` | `数字遗产/附件/<owner>/<id>.data.enc` |
 * | [Media] | `EncryptedMediaStore` | `数字遗产/媒体/<owner>/<id><suffix>` |
 *
 * Anything else is [Unknown] and takes the generic text path.
 */
sealed interface ArchiveEntryKind {

    /** `数字遗产/图片/<owner>/<file>.enc`; the token is the whole relative path. */
    data class Image(val token: String) : ArchiveEntryKind

    /** `数字遗产/附件/<owner>/<id>.data.enc`; the payload is a chunked frame. */
    data class Attachment(val id: String, val personId: String?) : ArchiveEntryKind

    /**
     * One file of a media entry.
     *
     * [isPayload] separates `.data.enc` — the chunked frame that may be a
     * multi-gigabyte video and must therefore be streamed — from the small
     * whole-file-encrypted sidecars.
     */
    data class Media(
        val id: String,
        val personId: String?,
        val isPayload: Boolean,
    ) : ArchiveEntryKind

    /** A record, a sidecar, or something this build does not recognise. */
    data object Unknown : ArchiveEntryKind

    companion object {

        /** Archive-relative path split into at most `parts` meaningful segments. */
        private const val PATH_SEGMENTS = 4

        /**
         * Classifies one archive-relative path (no leading `我的人生/`).
         *
         * Returns [Unknown] for anything that does not match a store exactly —
         * an unexpected segment count, a bad owner, a malformed id. Being strict
         * here is what stops a crafted path from reaching a store's decoder.
         */
        fun of(relative: String): ArchiveEntryKind {
            val parts = relative.split('/')
            if (parts.size != PATH_SEGMENTS || parts[0] != StorageLayout.LEGACY) return Unknown
            return when (parts[1]) {
                StorageLayout.IMAGES -> image(relative, parts[2], parts[3])
                StorageLayout.ATTACHMENTS -> attachment(parts[2], parts[3])
                StorageLayout.MEDIA -> media(parts[2], parts[3])
                else -> Unknown
            }
        }

        private fun image(relative: String, owner: String, fileName: String): ArchiveEntryKind {
            if (!isOwnerSegment(owner)) return Unknown
            if (fileName.length <= EncryptedImageStore.EXTENSION.length) return Unknown
            if (!fileName.endsWith(EncryptedImageStore.EXTENSION)) return Unknown
            return Image(relative)
        }

        private fun attachment(owner: String, fileName: String): ArchiveEntryKind {
            if (!isOwnerSegment(owner)) return Unknown
            if (!fileName.endsWith(EncryptedAttachmentStore.ATTACHMENT_DATA_SUFFIX)) return Unknown
            val id = fileName.removeSuffix(EncryptedAttachmentStore.ATTACHMENT_DATA_SUFFIX)
            if (!MediaStore.MEDIA_ID_PATTERN.matches(id)) return Unknown
            return Attachment(id = id, personId = personIdOf(owner))
        }

        private fun media(owner: String, fileName: String): ArchiveEntryKind {
            if (!isOwnerSegment(owner)) return Unknown
            val suffix = MEDIA_SUFFIXES.firstOrNull { fileName.endsWith(it) } ?: return Unknown
            val id = fileName.removeSuffix(suffix)
            if (!MediaStore.MEDIA_ID_PATTERN.matches(id)) return Unknown
            return Media(
                id = id,
                personId = personIdOf(owner),
                isPayload = suffix == EncryptedMediaStore.DATA_SUFFIX,
            )
        }

        /**
         * The archive owner is `_self`; every other owner is a `person_id`.
         *
         * Both are spelled the same way across the three stores, so one check
         * covers images, attachments and media.
         */
        private fun isOwnerSegment(owner: String): Boolean =
            owner == SELF_DIR || StorageLayout.PERSON_ID_PATTERN.matches(owner)

        /** `_self` means "the archive owner", which the callers model as null. */
        private fun personIdOf(owner: String): String? = owner.takeUnless { it == SELF_DIR }

        private const val SELF_DIR = EncryptedAttachmentStore.SELF_DIR_NAME

        /**
         * The suffixes `EncryptedMediaStore` writes.
         *
         * None is a suffix of another, so the order carries no meaning; the list
         * exists so the strings are not hardcoded a second time.
         */
        private val MEDIA_SUFFIXES = listOf(
            EncryptedMediaStore.THUMBNAIL_SUFFIX,
            EncryptedMediaStore.METADATA_SUFFIX,
            EncryptedMediaStore.DATA_SUFFIX,
        )
    }
}
