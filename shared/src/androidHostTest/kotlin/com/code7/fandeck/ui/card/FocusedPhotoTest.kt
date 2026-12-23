package com.code7.fandeck.ui.card

import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.geometry.Size
import com.code7.fandeck.data.model.PhotoFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FocusedPhotoTest {
    private val default = BiasAlignment(0f, -0.5f)

    private fun bias(
        focus: PhotoFocus?,
        image: Size,
        box: Size,
    ) = focusAlignment(focus, image, box, default) as BiasAlignment

    @Test
    fun noFocusOrUnknownSizesKeepTheDefault() {
        assertSame(default, focusAlignment(null, Size(200f, 300f), Size(100f, 100f), default))
        assertSame(default, focusAlignment(PhotoFocus(0.5f, 0.5f), Size.Zero, Size(100f, 100f), default))
        assertSame(default, focusAlignment(PhotoFocus(0.5f, 0.5f), Size(200f, 300f), Size.Zero, default))
    }

    /** Portrait picture in a square box: scaled 100 x 150, only the vertical axis has room. */
    @Test
    fun portraitCentresVerticallyAndLeavesHorizontalAlone() {
        val a = bias(PhotoFocus(0.2f, 0.5f), Size(200f, 300f), Size(100f, 100f))
        assertEquals(0f, a.horizontalBias, 1e-6f)
        assertEquals(0f, a.verticalBias, 1e-6f) // focus at 75 of 150; shift 25 of 50 spare
    }

    /** Landscape picture in a square box: scaled 150 x 100, only the horizontal axis has room. */
    @Test
    fun landscapeCentresHorizontally() {
        val a = bias(PhotoFocus(0.6f, 0.1f), Size(300f, 200f), Size(100f, 100f))
        assertEquals(0.6f, a.horizontalBias, 1e-6f) // focus at 90 of 150; shift 40 of 50 spare
        assertEquals(0f, a.verticalBias, 1e-6f)
    }

    /** A focus near an edge cannot be centred: the crop stops at the edge, no empty space. */
    @Test
    fun focusNearAnEdgeStopsAtTheEdge() {
        val top = bias(PhotoFocus(0.5f, 0.02f), Size(200f, 300f), Size(100f, 100f))
        assertEquals(-1f, top.verticalBias, 1e-6f)
        val bottom = bias(PhotoFocus(0.5f, 0.98f), Size(200f, 300f), Size(100f, 100f))
        assertEquals(1f, bottom.verticalBias, 1e-6f)
        val left = bias(PhotoFocus(0f, 0.5f), Size(300f, 200f), Size(100f, 100f))
        assertEquals(-1f, left.horizontalBias, 1e-6f)
    }

    @Test
    fun aFocusOutsideTheRangeIsClamped() {
        val a = bias(PhotoFocus(0.5f, 7f), Size(200f, 300f), Size(100f, 100f))
        assertEquals(1f, a.verticalBias, 1e-6f)
    }

    @Test
    fun aPictureThatFitsExactlyHasNoBias() {
        val a = bias(PhotoFocus(0.1f, 0.9f), Size(100f, 100f), Size(100f, 100f))
        assertEquals(Alignment.Center, BiasAlignment(a.horizontalBias, a.verticalBias))
    }

    @Test
    fun focusDecodesFromTheContractFixtureAndIsOptional() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val text = checkNotNull(javaClass.getResource("/fixtures/multi_sport/photo_focus.json")).readText()
        val photo =
            json.decodeFromString(
                com.code7.fandeck.data.model.Photo
                    .serializer(),
                text,
            )
        assertEquals(PhotoFocus(0.5f, 0.3f), photo.focus)
        val bare = """{"url":"u","page_url":"p","credit":"c","licence":"CC0"}"""
        assertEquals(
            null,
            json
                .decodeFromString(
                    com.code7.fandeck.data.model.Photo
                        .serializer(),
                    bare,
                ).focus,
        )
    }
}
