package io.github.Prestgg.naroffice.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs

/** Scale and position of content that is centred in its container and zoomed with two fingers. */
class PinchZoomState(private val maxScale: Float = 5f) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    /** Size of the content before zooming; it limits how far the content can be moved. */
    var content = IntSize.Zero

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    /** Zooms around [centroid] (in container coordinates), then moves by [pan]. */
    fun transform(centroid: Offset, pan: Offset, zoom: Float, container: IntSize) {
        val newScale = (scale * zoom).coerceIn(1f, maxScale)
        val c = centroid - Offset(container.width / 2f, container.height / 2f)
        val moved = c - (c - offset) * (newScale / scale) + pan
        scale = newScale
        val maxX = maxOffset(content.width, container.width)
        val maxY = maxOffset(content.height, container.height)
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
    }

    /** False when the content's edge is already visible on the side that a drag by [dx] would reveal. */
    fun canPanX(dx: Float, container: IntSize): Boolean {
        val maxX = maxOffset(content.width, container.width)
        return if (dx > 0) offset.x < maxX - 0.5f else offset.x > -maxX + 0.5f
    }

    private fun maxOffset(content: Int, container: Int) = ((content * scale - container) / 2f).coerceAtLeast(0f)
}

/**
 * Pinch to zoom, and one-finger panning while zoomed in. Everything else is left to other
 * gestures: a surrounding pager still gets swipes at normal size, or past the content's edge.
 */
fun Modifier.pinchZoom(state: PinchZoomState): Modifier = this
    .clipToBounds()
    .pointerInput(state) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var ours = false
            var theirs = false
            var dragged = Offset.Zero
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    ours = true
                } else if (!ours && !theirs && state.scale > 1f) {
                    dragged += event.calculatePan()
                    if (event.changes.any { it.isConsumed }) {
                        theirs = true
                    } else if (dragged.getDistance() > viewConfiguration.touchSlop) {
                        val sideways = abs(dragged.x) > abs(dragged.y)
                        if (sideways && !state.canPanX(dragged.x, size)) theirs = true else ours = true
                    }
                }
                if (ours) {
                    val centroid = event.calculateCentroid(useCurrent = false)
                    if (centroid != Offset.Unspecified) {
                        state.transform(centroid, event.calculatePan(), event.calculateZoom(), size)
                    }
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
    .graphicsLayer {
        scaleX = state.scale
        scaleY = state.scale
        translationX = state.offset.x
        translationY = state.offset.y
    }
