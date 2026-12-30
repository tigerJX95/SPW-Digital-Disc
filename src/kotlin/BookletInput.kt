@file:JvmName("BookletInput")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.geom.Path2D
import java.awt.image.BufferedImage

interface BookletActions {
    fun wheel(page: Any, x: Float, y: Float, delta: Float)
    fun drag(page: Any, dx: Float, dy: Float)
    fun magnify(page: Any, x: Float, y: Float)
}

// Limit cursor ownership to the reading surface. Do not change the AWT window cursor.
private fun hand(grip: Boolean): PointerIcon {
    if (GraphicsEnvironment.isHeadless()) return PointerIcon.Hand
    return try {
        val toolkit = Toolkit.getDefaultToolkit()
        val size = toolkit.getBestCursorSize(32, 32)
        if (size.width < 16 || size.height < 16) return PointerIcon.Hand
        val image = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        try {
            g.scale(size.width / 32.0, size.height / 32.0)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.stroke = BasicStroke(1.45f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            val palm = Path2D.Double().apply {
                moveTo(11.0, 27.0)
                curveTo(10.0, 23.0, 5.0, 20.0, 4.0, 16.0)
                quadTo(4.0, 12.0, 9.0, 16.5)
                if (grip) {
                    lineTo(8.5, 11.5)
                    quadTo(9.0, 8.5, 13.0, 10.0)
                    quadTo(15.0, 7.0, 18.0, 9.5)
                    quadTo(21.0, 8.0, 22.5, 11.0)
                    quadTo(27.0, 10.0, 26.0, 16.0)
                } else {
                    lineTo(6.0, 8.0)
                    curveTo(5.0, 4.5, 8.0, 4.0, 9.5, 6.5)
                    lineTo(13.0, 13.0)
                    lineTo(12.0, 4.5)
                    curveTo(12.0, 1.0, 16.0, 1.0, 16.5, 4.5)
                    lineTo(17.0, 12.0)
                    lineTo(18.5, 5.0)
                    curveTo(19.5, 2.0, 23.0, 3.0, 22.5, 6.0)
                    lineTo(21.5, 13.0)
                    lineTo(24.0, 8.5)
                    curveTo(26.0, 6.0, 29.0, 7.5, 27.5, 11.0)
                    lineTo(26.0, 16.0)
                }
                curveTo(26.0, 21.0, 22.5, 23.0, 22.5, 27.0)
                closePath()
            }
            g.color = Color.WHITE
            g.fill(palm)
            g.color = Color.BLACK
            g.draw(palm)
            if (grip) {
                g.drawLine(13, 10, 13, 14)
                g.drawLine(18, 10, 18, 13)
                g.drawLine(22, 11, 22, 14)
            }
        } finally {
            g.dispose()
        }
        PointerIcon(toolkit.createCustomCursor(image, Point(size.width / 2, size.height / 2),
            if (grip) "Pan" else "Grab"))
    } catch (_: RuntimeException) {
        PointerIcon.Hand
    } catch (_: java.awt.AWTError) {
        PointerIcon.Hand
    }
}

private val openHand by lazy { hand(false) }
private val closedHand by lazy { hand(true) }

// Keep the pointer node and the pressed pointer ID across zoom, pan and
// high resolution publication. Only an actual page change cancels the drag.
@Composable
fun readingSurface(modifier: Modifier, page: Any, enlarged: Boolean, actions: BookletActions) {
    var holding by remember(page) { mutableStateOf(false) }
    val cursor = when {
        holding -> closedHand
        enlarged -> openHand
        else -> PointerIcon.Default
    }
    Spacer(modifier.pointerHoverIcon(cursor).pointerInput(page) {
        try {
            awaitPointerEventScope {
                var pressed: PointerId? = null
                var start = Offset.Zero
                var last = Offset.Zero
                var moved = false
                var downTime = 0L
                var tapTime = -1L
                var tap = Offset.Zero
                val slop = 3f * density
                val tapRadius = 6f * density
                val timeout = viewConfiguration.doubleTapTimeoutMillis
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (size.width <= 0 || size.height <= 0) continue
                    val p = event.changes.firstOrNull { pressed == null || it.id == pressed } ?: continue
                    val pos = p.position
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    when {
                        event.type == PointerEventType.Scroll -> {
                            val delta = p.scrollDelta.y
                            if (!p.isConsumed && delta.isFinite() && delta != 0f) {
                                tapTime = -1L
                                moved = true
                                actions.wheel(page, pos.x / w, pos.y / h, delta)
                                p.consume()
                            }
                        }
                        pressed == null && event.type == PointerEventType.Press &&
                            !p.isConsumed && event.buttons.isPrimaryPressed -> {
                            pressed = p.id
                            holding = true
                            start = pos
                            last = pos
                            downTime = p.uptimeMillis
                            moved = false
                            p.consume()
                        }
                        pressed != null && (!p.pressed || !event.buttons.isPrimaryPressed) -> {
                            pressed = null
                            holding = false
                            p.consume()
                            val click = !moved && event.type == PointerEventType.Release &&
                                p.uptimeMillis - downTime <= viewConfiguration.longPressTimeoutMillis &&
                                (pos - start).getDistance() <= slop && pos.x in 0f..w && pos.y in 0f..h
                            if (click && tapTime >= 0 && downTime - tapTime in 0L..timeout &&
                                (pos - tap).getDistance() <= tapRadius) {
                                actions.magnify(page, pos.x / w, pos.y / h)
                                tapTime = -1L
                            } else {
                                tapTime = if (click) p.uptimeMillis else -1L
                                tap = pos
                            }
                        }
                        pressed != null && (event.type == PointerEventType.Move ||
                            event.type == PointerEventType.Enter || event.type == PointerEventType.Exit) -> {
                            if ((pos - start).getDistance() > slop) moved = true
                            if (moved && last != pos) {
                                actions.drag(page, (pos.x - last.x) / w, (pos.y - last.y) / h)
                                last = pos
                            }
                            p.consume()
                        }
                    }
                }
            }
        } finally {
            holding = false
        }
    })
}
