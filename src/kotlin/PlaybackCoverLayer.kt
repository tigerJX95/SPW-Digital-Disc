@file:JvmName("PlaybackCoverLayer")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** The host owns this recording. Empty and 1×1 disposal recordings contain no cover. */
fun recordedCoverReady(layer: GraphicsLayer): Boolean {
    if (layer.isReleased) return false
    val size = layer.size
    return size.width > 0 && size.height > 0 && (size.width != 1 || size.height != 1)
}

/** Replay once onto the plugin's bounded bitmap, without modifying or releasing the player layer. */
fun copyRecordedCover(layer: GraphicsLayer, canvas: Canvas, width: Float, height: Float) {
    check(recordedCoverReady(layer) && layer.size.width.toFloat() == width && layer.size.height.toFloat() == height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(width, height)) {
        drawLayer(layer)
    }
}
