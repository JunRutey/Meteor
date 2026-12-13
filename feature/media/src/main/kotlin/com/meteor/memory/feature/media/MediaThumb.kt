package com.meteor.memory.feature.media

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.storage.MediaKind
import com.meteor.memory.core.storage.MediaRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

/**
 * Async thumbnail of a stored media reference (ADR-052 §4).
 *
 * The PNG sidecar written at import time is preferred; a legacy `meteor://image/`
 * reference without one is decrypted and downsampled on the fly, so old entries
 * render with no migration and no rewritten Markdown. A spinner shows while the
 * decrypt runs, and an unavailable file degrades to a kind glyph instead of a
 * broken image — one missing file must never break a whole grid.
 */
@Composable
fun MediaThumb(
    ref: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val host = LocalMediaHost.current
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val label = contentDescription ?: stringResource(R.string.media_thumb_description)
    // Seed from the cache so a tile scrolled back into view paints immediately
    // instead of decrypting again.
    var state by remember(ref, host) {
        mutableStateOf(host?.let { ThumbCache.get(it, ref) } ?: ThumbState.Loading)
    }

    LaunchedEffect(ref, host) {
        if (host == null) {
            state = ThumbState.Unavailable(MediaKind.IMAGE)
            return@LaunchedEffect
        }
        val cached = ThumbCache.get(host, ref)
        if (cached != null) {
            state = cached
            return@LaunchedEffect
        }
        state = ThumbState.Loading
        // Shares one decrypt+decode across every tile that shows the same ref.
        // Without this the album grid, a video cover and the detail page each ran
        // their own Keystore decrypt for the same file whenever they composed at
        // the same time.
        state = ThumbCache.load(scope = this, host = host, ref = ref)
    }

    Box(
        modifier = modifier.background(placeholderColor),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            is ThumbState.Ready -> Image(
                bitmap = current.bitmap,
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )

            ThumbState.Loading -> CircularProgressIndicator(
                modifier = Modifier.fillMaxSize(FRACTION_PLACEHOLDER_ICON),
                strokeWidth = 2.dp,
                color = iconTint,
            )

            is ThumbState.Unavailable -> MediaGlyph(
                kind = when (current.kind) {
                    MediaKind.IMAGE -> MediaGlyphKind.Missing
                    MediaKind.VIDEO -> MediaGlyphKind.Video
                    MediaKind.AUDIO -> MediaGlyphKind.Audio
                },
                tint = iconTint,
                modifier = Modifier.fillMaxSize(FRACTION_PLACEHOLDER_ICON),
            )

            ThumbState.Document -> MediaGlyph(
                kind = MediaGlyphKind.File,
                tint = iconTint,
                modifier = Modifier.fillMaxSize(FRACTION_PLACEHOLDER_ICON),
            )
        }
    }
}

/** Internal render state of a [MediaThumb]; not part of the public surface. */
internal sealed interface ThumbState {
    data object Loading : ThumbState

    /** No thumbnail exists and the original cannot be decoded either. */
    data class Unavailable(val kind: MediaKind) : ThumbState

    data class Ready(val bitmap: ImageBitmap) : ThumbState

    /**
     * An imported document (`meteor://file/<id>`, ADR-065). It has no pixels at
     * all, so it draws the file glyph rather than the "missing media" one.
     */
    data object Document : ThumbState
}

/**
 * Runs on `Dispatchers.IO`.
 *
 * Sidecar first, legacy lazy decode second. Legacy images are decrypted whole by
 * [com.meteor.memory.core.storage.ImageStore], which is acceptable: they are
 * photos the gallery already showed, and the decode is downsampled to
 * [MediaBitmaps.THUMBNAIL_MAX_EDGE].
 */
internal fun loadThumbnail(host: MediaHost, ref: String): ThumbState {
    val parsed = MediaRef.parse(ref) ?: return ThumbState.Unavailable(MediaKind.IMAGE)
    return when (parsed) {
        is MediaRef.Media -> {
            val kind = runCatching { host.mediaStore.find(parsed.id)?.kind }.getOrNull()
                ?: MediaKind.IMAGE
            val sidecar = runCatching { host.mediaStore.loadThumbnail(parsed.id) }.getOrNull()
            if (sidecar != null) {
                val decoded = MediaBitmaps.decode(sidecar, MediaBitmaps.THUMBNAIL_MAX_EDGE)
                if (decoded != null) return ThumbState.Ready(decoded.asImageBitmap())
            }
            // Only images may fall back to the original payload: load(id) reads
            // the whole file into memory, which a multi-gigabyte video must never
            // do (ADR-052 §4 forbids exactly that). Video/audio without a
            // thumbnail show their kind glyph instead.
            if (kind != MediaKind.IMAGE) return ThumbState.Unavailable(kind)
            val original = runCatching { host.mediaStore.load(parsed.id) }.getOrNull()
            val decoded = original?.let { MediaBitmaps.decode(it, MediaBitmaps.THUMBNAIL_MAX_EDGE) }
            if (decoded != null && original != null) {
                val upright = MediaBitmaps.applyExifOrientation(original, decoded)
                ThumbState.Ready(upright.asImageBitmap())
            } else {
                ThumbState.Unavailable(kind)
            }
        }

        is MediaRef.LegacyImage -> {
            val bytes = runCatching { host.imageStore.load(parsed.token) }.getOrNull()
            val decoded = bytes?.let { MediaBitmaps.decode(it, MediaBitmaps.THUMBNAIL_MAX_EDGE) }
            if (decoded != null && bytes != null) {
                // Legacy images have no sidecar: decode and apply the EXIF
                // rotation on the fly, no migration needed.
                ThumbState.Ready(MediaBitmaps.applyExifOrientation(bytes, decoded).asImageBitmap())
            } else {
                ThumbState.Unavailable(MediaKind.IMAGE)
            }
        }

        is MediaRef.File -> ThumbState.Document
    }
}

private const val FRACTION_PLACEHOLDER_ICON = 0.28f

/**
 * Process-wide thumbnail cache.
 *
 * Without it every scroll of the album grid re-decrypted and re-decoded the same
 * tiles: `loadThumbnail` does a store lookup, a Keystore-backed decrypt and a
 * bitmap decode per tile, and a 3-column grid recycles roughly a screenful of
 * them on each pass. `Unavailable`/`Document` are cached too — a missing file
 * would otherwise be retried on every recomposition.
 *
 * Sized in bytes, not entries, so a grid of large thumbnails cannot exhaust the
 * heap. Keyed by host identity as well as ref: a different archive root (a
 * restored backup, a test host) must not read another host's pixels.
 */
private object ThumbCache {
    private val cache = object : LruCache<String, ThumbState>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ThumbState): Int = when (value) {
            is ThumbState.Ready -> value.bitmap.height * value.bitmap.width * 4
            else -> 1
        }
    }

    /**
     * Decodes that are already running, keyed the same way as [cache].
     *
     * The album grid, a video cover and the detail page routinely show the same
     * file at the same moment; each used to start its own Keystore decrypt because
     * the cache was still empty when they all composed. Joining the in-flight
     * deferred instead means one decrypt and one decode for the whole batch.
     *
     * Guarded by its own lock rather than being a `ConcurrentHashMap`: the
     * check-then-insert has to be atomic, or two compositions could both miss and
     * both start work.
     */
    private val inFlight = HashMap<String, Deferred<ThumbState>>()
    private val inFlightLock = Any()

    private fun key(host: MediaHost, ref: String): String =
        "${System.identityHashCode(host)}|$ref"

    fun get(host: MediaHost, ref: String): ThumbState? =
        runCatching { cache.get(key(host, ref)) }.getOrNull()

    fun put(host: MediaHost, ref: String, state: ThumbState) {
        runCatching { cache.put(key(host, ref), state) }
    }

    /**
     * Returns the thumbnail for [ref], starting or joining the decode.
     *
     * The deferred runs in [scope], which belongs to the composition that started
     * it — so when that tile leaves the screen the work is cancelled with it, and
     * no orphan scope outlives the UI. A joiner that is cancelled only stops
     * waiting; the shared work continues for the others.
     */
    suspend fun load(
        scope: CoroutineScope,
        host: MediaHost,
        ref: String,
    ): ThumbState {
        get(host, ref)?.let { return it }

        val mapKey = key(host, ref)
        val mine: Deferred<ThumbState>
        val owner: Boolean
        synchronized(inFlightLock) {
            val existing = inFlight[mapKey]
            if (existing != null) {
                mine = existing
                owner = false
            } else {
                // `Dispatchers.IO` explicitly: the caller's scope is a
                // `LaunchedEffect`, which runs on Main.
                mine = scope.async(Dispatchers.IO) {
                    loadThumbnail(host, ref).also { put(host, ref, it) }
                }
                inFlight[mapKey] = mine
                owner = true
            }
        }

        try {
            return mine.await()
        } finally {
            // Only the creator clears the slot; a joiner must not remove an entry
            // another tile is still waiting on.
            if (owner) {
                synchronized(inFlightLock) { inFlight.remove(mapKey) }
            }
        }
    }

    private const val CACHE_BYTES = 16 * 1024 * 1024
}
