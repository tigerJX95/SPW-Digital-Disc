@file:JvmName("PrimaryCoverInput")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntSize

interface PrimaryCoverEvents {
    fun primaryPointer(x: Float, y: Float)
    fun primaryPress(x: Float, y: Float): Long
    fun unhandledRelease(ticket: Long, x: Float, y: Float)
}

// The host may replace the clickable image inside AnimatedContent while
// the mouse is down. Keep the observer on the existing viewport, outside
// that replaceable subtree. It has no drawing, semantics or gesture ownership.
fun observePrimaryCover(base: Modifier, events: PrimaryCoverEvents): Modifier =
    base.then(CoverElement(events))

private data class CoverElement(val events: PrimaryCoverEvents) : ModifierNodeElement<CoverObserver>() {
    override fun create() = CoverObserver(events)
    override fun update(node: CoverObserver) {
        if (node.events !== events) node.onCancelPointerInput()
        node.events = events
    }
}

private class CoverObserver(var events: PrimaryCoverEvents) : Modifier.Node(),
    PointerInputModifierNode, CompositionLocalConsumerModifierNode {
    private var ticket = -1L
    private var pointer = PointerId(0)
    private var down = Offset.Zero
    private var time = 0L

    override fun sharePointerInputWithSiblings() = true
    override fun onCancelPointerInput() { ticket = -1L }
    override fun onDetach() = onCancelPointerInput()

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        // Native clickable and parent gestures get the entire Main pass.
        if (pass != PointerEventPass.Final) return
        val event = pointerEvent
        // Re-arm the host's real hover only over the returned sleeve. This
        // observer never consumes a change or synthesizes a pointer event.
        // Reattaching the host under a stationary cursor can synthesize Enter.
        if (event.type == PointerEventType.Move || event.type == PointerEventType.Press) {
            val cursor = event.changes.singleOrNull()
            if (cursor != null && cursor.type == PointerType.Mouse && cursor.position.isFinite &&
                (!cursor.pressed || event.type == PointerEventType.Press)) {
                events.primaryPointer(cursor.position.x, cursor.position.y)
            }
        }
        if (ticket < 0 && event.type != PointerEventType.Press) return
        val p = event.changes.singleOrNull() ?: return onCancelPointerInput()
        if (p.type != PointerType.Mouse || event.type == PointerEventType.Scroll ||
            event.type == PointerEventType.Exit || !p.position.isFinite) return onCancelPointerInput()
        if (event.type == PointerEventType.Press) {
            onCancelPointerInput()
            if (!event.buttons.isPrimaryPressed || p.previousPressed || !p.pressed) return
            pointer = p.id
            down = p.position
            time = p.uptimeMillis
            ticket = events.primaryPress(down.x, down.y)
            return
        }
        val config = currentValueOf(LocalViewConfiguration)
        if (p.id != pointer || p.isConsumed || p.uptimeMillis - time !in 0L..config.longPressTimeoutMillis ||
            (p.position - down).getDistance() > config.touchSlop) return onCancelPointerInput()
        if (event.type == PointerEventType.Release) {
            val id = ticket
            onCancelPointerInput()
            if (!event.buttons.isPrimaryPressed && !p.pressed && p.previousPressed)
                events.unhandledRelease(id, p.position.x, p.position.y)
        } else if (!p.pressed || !event.buttons.isPrimaryPressed) onCancelPointerInput()
    }
}
