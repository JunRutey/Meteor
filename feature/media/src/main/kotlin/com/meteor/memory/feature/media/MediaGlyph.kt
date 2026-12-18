package com.meteor.memory.feature.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn line icons for the media surfaces.
 *
 * One set for every media surface (picker, album grid, viewer): `:feature-gallery`
 * draws its grid and viewer with these too (ADR-078), so a video tile and a video
 * picker tile can never drift apart. The stroke language matches the calendar,
 * people and diary screens, and no module needs a Material icon dependency.
 */
enum class MediaGlyphKind {
    Back,
    Edit,
    Play,
    Pause,
    Check,
    Missing,
    Video,
    Audio,
    Image,
    File,
    Plus,
    Share,
    Delete,
    Sort,
    Fullscreen,
    FullscreenExit,
}

@Composable
fun MediaGlyph(
    kind: MediaGlyphKind,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 22.dp,
) {
    Canvas(modifier.size(iconSize)) {
        drawMediaGlyph(kind, tint)
    }
}

/**
 * The three scheme roles one glyph kind is drawn with.
 *
 * [base] tints the glyph itself, [container] is the pastel to put behind it, and
 * [onContainer] is the ink that stays readable on that pastel. The three always
 * travel together, so a call site never has to remember which ink belongs to
 * which fill.
 */
@Immutable
data class MediaGlyphRole(
    val base: Color,
    val container: Color,
    val onContainer: Color,
)

/**
 * Which colour role a glyph kind wears.
 *
 * The media kinds are the reason this exists: a grid that shows pictures, videos,
 * audio and documents needs four distinguishable things, and the scheme already
 * carries three hues plus a neutral — `primary` / `secondary` / `tertiary` are
 * different hues in every shipped palette, so no screen has to know which palette
 * is active (docs/DEVELOPMENT.md §15.1.1: feature modules colour with
 * `MaterialTheme.colorScheme` roles, never with `:app`'s accent types).
 *
 * - [MediaGlyphKind.Image] → `primary`: the app's own hue, and the kind the
 *   album is mostly made of.
 * - [MediaGlyphKind.Video] → `secondary`: the cool partner hue.
 * - [MediaGlyphKind.Audio] → `tertiary`: the warm partner hue, so an audio tile
 *   never reads as a picture.
 * - [MediaGlyphKind.File] and every action glyph (back, share, delete, …) → the
 *   neutral pair, because an action is not a category.
 */
@Composable
fun mediaGlyphRole(kind: MediaGlyphKind): MediaGlyphRole {
    val scheme = MaterialTheme.colorScheme
    return when (kind) {
        MediaGlyphKind.Image -> MediaGlyphRole(
            base = scheme.primary,
            container = scheme.primaryContainer,
            onContainer = scheme.onPrimaryContainer,
        )

        MediaGlyphKind.Video -> MediaGlyphRole(
            base = scheme.secondary,
            container = scheme.secondaryContainer,
            onContainer = scheme.onSecondaryContainer,
        )

        MediaGlyphKind.Audio -> MediaGlyphRole(
            base = scheme.tertiary,
            container = scheme.tertiaryContainer,
            onContainer = scheme.onTertiaryContainer,
        )

        else -> MediaGlyphRole(
            base = scheme.onSurfaceVariant,
            container = scheme.surfaceVariant,
            onContainer = scheme.onSurfaceVariant,
        )
    }
}

private fun DrawScope.drawMediaGlyph(kind: MediaGlyphKind, color: Color) {
    val w = size.width
    val h = size.height
    val unit = size.minDimension / 24f
    val stroke = Stroke(
        width = 1.8f * unit,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    fun p(x: Float, y: Float) = Offset(x * w / 24f, y * h / 24f)
    fun Path.move(x: Float, y: Float) = moveTo(p(x, y).x, p(x, y).y)
    fun Path.line(x: Float, y: Float) = lineTo(p(x, y).x, p(x, y).y)
    fun Path.cubic(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        val first = p(x1, y1)
        val second = p(x2, y2)
        val third = p(x3, y3)
        cubicTo(first.x, first.y, second.x, second.y, third.x, third.y)
    }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(color, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)
    }
    fun path(fill: Boolean = false, block: Path.() -> Unit) {
        val built = Path().apply(block)
        if (fill) {
            built.fillType = PathFillType.NonZero
            drawPath(built, color)
        } else {
            drawPath(built, color, style = stroke)
        }
    }

    when (kind) {
        MediaGlyphKind.Back -> path {
            move(15f, 5.5f)
            line(8.5f, 12f)
            line(15f, 18.5f)
        }

        // The pencil shared by the people detail page and the diary preview.
        MediaGlyphKind.Edit -> path {
            move(4f, 20f)
            line(5f, 15f)
            line(15.5f, 4.5f)
            cubic(16.5f, 3.5f, 18f, 3.5f, 19f, 4.5f)
            cubic(20f, 5.5f, 20f, 7f, 19f, 8f)
            line(8.5f, 18.5f)
            close()
        }

        MediaGlyphKind.Play -> path(fill = true) {
            move(8.5f, 5.5f)
            line(19f, 12f)
            line(8.5f, 18.5f)
            close()
        }

        MediaGlyphKind.Pause -> {
            drawLine(color, p(9f, 5.5f), p(9f, 18.5f), 2.6f * unit, StrokeCap.Round)
            drawLine(color, p(15f, 5.5f), p(15f, 18.5f), 2.6f * unit, StrokeCap.Round)
        }

        MediaGlyphKind.Check -> path {
            move(5f, 12.4f)
            line(10f, 17.2f)
            line(19f, 7f)
        }

        MediaGlyphKind.Missing -> {
            path {
                move(4.5f, 6.5f)
                line(19.5f, 6.5f)
                line(19.5f, 18f)
                line(4.5f, 18f)
                close()
            }
            line(8f, 15.5f, 11f, 12f)
            line(11f, 12f, 13.5f, 14.5f)
            line(13.5f, 14.5f, 15.5f, 12.5f)
            drawCircle(color, radius = 1.1f * unit, center = p(14.6f, 9.6f))
        }

        MediaGlyphKind.Video -> {
            path {
                move(4f, 7f)
                line(14.5f, 7f)
                line(14.5f, 17f)
                line(4f, 17f)
                close()
            }
            path {
                move(16.5f, 11f)
                line(20f, 8.5f)
                line(20f, 15.5f)
                line(16.5f, 13f)
            }
        }

        MediaGlyphKind.Audio -> {
            path {
                move(9f, 16.5f)
                line(9f, 7f)
                line(17f, 5.5f)
                line(17f, 15f)
            }
            drawCircle(color, radius = 2.2f * unit, center = p(6.8f, 16.5f))
            drawCircle(color, radius = 2.2f * unit, center = p(14.8f, 15f))
        }

        MediaGlyphKind.Image -> {
            path {
                move(4.5f, 6.5f)
                line(19.5f, 6.5f)
                line(19.5f, 18f)
                line(4.5f, 18f)
                close()
            }
            drawCircle(color, radius = 1.6f * unit, center = p(9f, 10.5f))
            line(6.5f, 16f, 11f, 11.5f)
            line(11f, 11.5f, 15.5f, 16f)
        }

        MediaGlyphKind.File -> {
            // A document with a folded corner and two text lines.
            path {
                move(6.5f, 3.5f)
                line(13.5f, 3.5f)
                line(18f, 8f)
                line(18f, 20.5f)
                line(6.5f, 20.5f)
                close()
            }
            path {
                move(13.5f, 3.5f)
                line(13.5f, 8f)
                line(18f, 8f)
            }
            path {
                move(9.5f, 12.5f)
                line(15f, 12.5f)
                move(9.5f, 16f)
                line(15f, 16f)
            }
        }

        // The album's single import affordance (ADR-078): a plus, not a
        // "camera" or "folder" — it opens one sheet offering both sources.
        MediaGlyphKind.Plus -> {
            line(12f, 5f, 12f, 19f)
            line(5f, 12f, 19f, 12f)
        }

        MediaGlyphKind.Share -> {
            // 圆角方框在右上角留口，弯箭头从框内向右上方分享出去。
            path {
                move(12.5f, 5.5f)
                line(7.5f, 5.5f)
                cubic(5.84f, 5.5f, 4.5f, 6.84f, 4.5f, 8.5f)
                line(4.5f, 17.5f)
                cubic(4.5f, 19.16f, 5.84f, 20.5f, 7.5f, 20.5f)
                line(16.5f, 20.5f)
                cubic(18.16f, 20.5f, 19.5f, 19.16f, 19.5f, 17.5f)
                line(19.5f, 14.8f)
            }
            path {
                move(10.75f, 17.25f)
                cubic(10.75f, 13.2f, 12.4f, 10.9f, 16.4f, 10.9f)
                line(20.75f, 10.9f)
                move(17.5f, 7.7f)
                line(20.75f, 10.9f)
                line(17.5f, 14.1f)
            }
        }

        MediaGlyphKind.Delete -> path {
            move(4.5f, 7f)
            line(19.5f, 7f)
            move(9f, 7f)
            line(9f, 4.8f)
            line(15f, 4.8f)
            line(15f, 7f)
            move(6.8f, 7f)
            line(7.6f, 19.2f)
            line(16.4f, 19.2f)
            line(17.2f, 7f)
            move(10.2f, 10.4f)
            line(10.5f, 15.8f)
            move(13.8f, 10.4f)
            line(13.5f, 15.8f)
        }

        MediaGlyphKind.Sort -> path {
            move(5f, 8f)
            line(19f, 8f)
            move(5f, 12f)
            line(15f, 12f)
            move(5f, 16f)
            line(11f, 16f)
        }

        // Landscape fullscreen is "grow into the four corners".
        MediaGlyphKind.Fullscreen -> {
            path {
                move(9f, 4f)
                line(4f, 4f)
                line(4f, 9f)
            }
            path {
                move(15f, 4f)
                line(20f, 4f)
                line(20f, 9f)
            }
            path {
                move(9f, 20f)
                line(4f, 20f)
                line(4f, 15f)
            }
            path {
                move(15f, 20f)
                line(20f, 20f)
                line(20f, 15f)
            }
        }

        // Exiting fullscreen pulls the corners back in.
        MediaGlyphKind.FullscreenExit -> {
            path {
                move(4f, 9f)
                line(9f, 9f)
                line(9f, 4f)
            }
            path {
                move(20f, 9f)
                line(15f, 9f)
                line(15f, 4f)
            }
            path {
                move(4f, 15f)
                line(9f, 15f)
                line(9f, 20f)
            }
            path {
                move(20f, 15f)
                line(15f, 15f)
                line(15f, 20f)
            }
        }
    }
}
