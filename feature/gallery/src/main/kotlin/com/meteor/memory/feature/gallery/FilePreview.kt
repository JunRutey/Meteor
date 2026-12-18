package com.meteor.memory.feature.gallery

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.media.MediaGlyph
import com.meteor.memory.feature.media.MediaGlyphKind
import com.meteor.memory.feature.media.mediaGlyphRole

/**
 * Grid tile for an imported file (ADR-065).
 *
 * A file has no thumbnail, so the tile is a card: the generic file glyph plus the
 * original name and size. It occupies the same square as a media tile so the day
 * grid stays aligned.
 *
 * The glyph wears [mediaGlyphRole]'s neutral pair — a document is not one of the
 * three media kinds — but it gets its own pastel disc instead of a bare line
 * icon, so a file tile is distinguishable from an audio tile at a glance.
 */
@Composable
internal fun FileCard(item: GalleryItem) {
    val role = mediaGlyphRole(MediaGlyphKind.File)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(role.container),
            contentAlignment = Alignment.Center,
        ) {
            MediaGlyph(MediaGlyphKind.File, iconSize = 22.dp, tint = role.onContainer)
        }
        Text(
            text = item.fileName ?: stringResource(R.string.gallery_kind_file),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        item.sizeBytes?.let { bytes ->
            Text(
                text = Formatter.formatShortFileSize(LocalContext.current, bytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Read-only body of an imported file in the viewer.
 *
 * [text] is the plaintext extracted at import time (never the raw file), so the
 * page can show what the archive and the AI actually hold. A file whose type has
 * no text extractor — a PDF, a scan, an archive Meteor could not read — says so
 * instead of pretending to be empty, because that is exactly the difference
 * between "nothing in it" and "not readable here".
 */
@Composable
internal fun FileTextPane(
    fileName: String?,
    text: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val role = mediaGlyphRole(MediaGlyphKind.File)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(18.dp),
                tint = role.base,
            ),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surface,
        border = BorderStroke(
            1.dp,
            scheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The glyph's own role decides the fill, matching the grid tile: the
            // viewer and the grid say "this is a document" the same way.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(role.container),
                    contentAlignment = Alignment.Center,
                ) {
                    MediaGlyph(MediaGlyphKind.File, iconSize = 20.dp, tint = role.onContainer)
                }
                Text(
                    text = fileName ?: stringResource(R.string.gallery_kind_file),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (text.isNullOrBlank()) {
                // "Not readable here" is a failure to explain, not an empty state,
                // so it takes the error hue's pastel with a glyph to match. It is
                // the one place on this pane that is not about the file itself.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    MediaGlyph(
                        kind = MediaGlyphKind.Missing,
                        iconSize = 20.dp,
                        tint = scheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.gallery_file_no_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onErrorContainer,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}
