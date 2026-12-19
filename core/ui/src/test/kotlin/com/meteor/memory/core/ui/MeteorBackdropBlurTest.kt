package com.meteor.memory.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Geometry of the backdrop recording. Drawing itself needs a device, but which
 * pixels get recorded is pure maths, and getting it wrong is the difference
 * between a blurred bar and a bar that shows a shifted copy of the page.
 */
class MeteorBackdropBlurTest {

    private val source = Offset(100f, 200f)
    private val size = IntSize(1000, 2000)

    @Test
    fun nothingIsRecordedBeforeTheSourceIsLaidOut() {
        assertNull(
            backdropRegion(
                sourceOrigin = Offset.Unspecified,
                sourceSize = size,
                requests = listOf(Rect(100f, 200f, 500f, 300f)),
                marginPx = 10f,
            ),
        )
        assertNull(
            backdropRegion(
                sourceOrigin = source,
                sourceSize = IntSize.Zero,
                requests = listOf(Rect(100f, 200f, 500f, 300f)),
                marginPx = 10f,
            ),
        )
    }

    @Test
    fun nothingIsRecordedWithoutASurface() {
        assertNull(backdropRegion(source, size, emptyList(), marginPx = 10f))
        assertNull(backdropRegion(source, size, listOf(Rect.Zero), marginPx = 10f))
    }

    @Test
    fun regionIsTheSurfaceInSourceCoordinatesGrownByTheMargin() {
        // A bar 80px above the source's bottom edge, 40px tall.
        val region = backdropRegion(
            sourceOrigin = source,
            sourceSize = size,
            requests = listOf(Rect(100f, 2080f, 1100f, 2120f)),
            marginPx = 30f,
        )

        // Window (100, 200) is the source's own origin, so the bar starts at
        // y = 1880 in source pixels and the margin reaches 30px further.
        assertEquals(IntRect(0, 1850, 1000, 1950), region)
    }

    @Test
    fun regionIsClampedToTheSource() {
        val region = backdropRegion(
            sourceOrigin = Offset.Zero,
            sourceSize = IntSize(400, 400),
            // A surface sticking out of the source on three sides.
            requests = listOf(Rect(-50f, -50f, 100f, 100f)),
            marginPx = 20f,
        )

        assertEquals(IntRect(0, 0, 120, 120), region)
    }

    @Test
    fun severalSurfacesAreRecordedAsOneUnion() {
        val region = backdropRegion(
            sourceOrigin = Offset.Zero,
            sourceSize = size,
            requests = listOf(
                Rect(100f, 100f, 200f, 160f),
                // An empty request in between must not widen the union.
                Rect.Zero,
                Rect(600f, 900f, 700f, 960f),
            ),
            marginPx = 10f,
        )

        assertEquals(IntRect(90, 90, 710, 970), region)
    }

    @Test
    fun surfaceOutsideTheSourceRecordsNothing() {
        assertNull(
            backdropRegion(
                sourceOrigin = Offset.Zero,
                sourceSize = IntSize(400, 400),
                requests = listOf(Rect(500f, 500f, 600f, 600f)),
                marginPx = 10f,
            ),
        )
    }
}
