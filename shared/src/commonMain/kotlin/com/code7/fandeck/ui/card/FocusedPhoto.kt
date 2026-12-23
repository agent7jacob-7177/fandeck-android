package com.code7.fandeck.ui.card

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.PhotoFocus
import kotlin.math.max

/**
 * The alignment that centres [focus] in a crop-filled [box], as far as the picture allows (never
 * showing empty space), or [default] when there is no focus or either size is not known yet.
 */
internal fun focusAlignment(
    focus: PhotoFocus?,
    image: Size,
    box: Size,
    default: Alignment,
): Alignment {
    if (focus == null || !image.isKnown() || !box.isKnown()) return default
    val scale = max(box.width / image.width, box.height / image.height)
    return BiasAlignment(
        horizontalBias = axisBias(focus.x, image.width * scale, box.width),
        verticalBias = axisBias(focus.y, image.height * scale, box.height),
    )
}

private fun Size.isKnown() = width > 0f && height > 0f && width.isFinite() && height.isFinite()

/** Bias (-1 start, 1 end) that puts [fraction] of a [scaled] length at the middle of [box]. */
private fun axisBias(
    fraction: Float,
    scaled: Float,
    box: Float,
): Float {
    val spare = scaled - box
    if (spare <= 0f) return 0f
    val shift = (fraction.coerceIn(0f, 1f) * scaled - box / 2f).coerceIn(0f, spare)
    return 2f * shift / spare - 1f
}

/** The photo cropped to fill its box, centred on `photo.focus` when it has one. */
@Composable
internal fun FocusedPhoto(
    photo: Photo,
    contentDescription: String?,
    defaultAlignment: Alignment,
    modifier: Modifier = Modifier,
    onLoaded: (Boolean) -> Unit = {},
) {
    var box by remember { mutableStateOf(Size.Zero) }
    var image by remember(photo.url) { mutableStateOf(Size.Zero) }
    AsyncImage(
        model = photo.url,
        contentDescription = contentDescription,
        modifier = modifier.fillMaxSize().onSizeChanged { box = Size(it.width.toFloat(), it.height.toFloat()) },
        alignment = focusAlignment(photo.focus, image, box, defaultAlignment),
        contentScale = ContentScale.Crop,
        onState = {
            image = (it as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize ?: Size.Zero
            onLoaded(it is AsyncImagePainter.State.Success)
        },
    )
}
