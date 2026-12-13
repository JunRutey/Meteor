package com.meteor.memory.core.index

import com.meteor.memory.core.storage.RecordStamp

/**
 * Decides which records an incremental rebuild has to touch.
 *
 * Pure on purpose: `MeteorIndex` needs a `Context` and a real SQLite file, so the
 * comparison rules — the part that can silently index stale text — would
 * otherwise have no test at all.
 *
 * The three answers are "re-read this file", "drop this row" and "leave it
 * alone". Getting the third wrong is the expensive one (every launch re-decrypts
 * the archive, which is exactly what the stamp columns exist to stop); getting
 * the second wrong leaves a deleted diary searchable forever.
 */
internal object IndexRebuildPlan {

    /** What one rebuild has to do. Both lists are archive-relative paths. */
    data class Plan(
        /** Files whose size or mtime moved since they were indexed. */
        val changed: List<RecordStamp>,
        /** Indexed paths with no file behind them any more. */
        val removed: List<String>,
    ) {
        /** True when the index already matches the archive. */
        val isEmpty: Boolean get() = changed.isEmpty() && removed.isEmpty()
    }

    /**
     * Compares the archive's current stamps against what the index remembers.
     *
     * [known] maps an archive-relative path to the `(size, mtime)` pair stored
     * when that row was written.
     */
    fun plan(
        stamps: List<RecordStamp>,
        known: Map<String, Pair<Long, Long>>,
    ): Plan {
        val changed = stamps.filter { stamp ->
            val previous = known[stamp.sourcePath]
            previous == null ||
                previous.first != stamp.sizeBytes ||
                previous.second != stamp.modifiedAtMillis
        }
        val present = stamps.mapTo(HashSet(stamps.size)) { it.sourcePath }
        val removed = known.keys.filterNot { it in present }
        return Plan(changed = changed, removed = removed)
    }
}
