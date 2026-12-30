@file:JvmName("DiscInput")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.function.LongConsumer
import java.util.function.DoubleSupplier

// SelfDrawLayout uses physical pixels. Preserve its absolute placement,
// including Java's rounding at negative half pixels and fractional DPI.
fun position(x: Float, y: Float, width: Float, height: Float, density: Float): Modifier {
    val at = IntOffset(Math.round(x), Math.round(y))
    return Modifier.absoluteOffset { at }.requiredSize((width / density).dp, (height / density).dp)
}

// Keep the page inside the growing player sheet. Reading progress in the
// graphics layer avoids recomposing the booklet or ticking a second clock.
fun restoredSurface(bounds: Modifier, distance: Float, progress: DoubleSupplier): Modifier =
    bounds.graphicsLayer {
        val raw = progress.asDouble.toFloat()
        val fraction = if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f
        transformOrigin = TransformOrigin(.5f, 0f)
        scaleX = fraction
        scaleY = fraction
        translationY = (1f - fraction) * distance
        clip = true
    }

// Hit testing follows the same layer transform as the artwork. The viewer
// uses the layer without a click handler so its own controls keep the press.
fun discSurface(bounds: Modifier, transform: GraphicsLayerScope.() -> Unit, onClick: (() -> Unit)?): Modifier {
    val layer = bounds.graphicsLayer(block = transform)
    return if (onClick == null) layer else layer.clickable(
        interactionSource = null, indication = null, enabled = true,
        onClickLabel = null, role = null, onClick = onClick)
}

private fun Offset.inBounds(bounds: IntSize) =
    x >= 0f && y >= 0f && x < bounds.width && y < bounds.height

fun observeHover(base: Modifier, move: LongConsumer, enter: Runnable?, leave: Runnable): Modifier =
    base.then(HoverInput(move, enter, leave))

private data class HoverInput(val move: LongConsumer, val enter: Runnable?, val leave: Runnable) :
    ModifierNodeElement<HoverNode>() {
    override fun create() = HoverNode(this)
    override fun update(node: HoverNode) {
        // Java callbacks may be rebuilt on each recomposition.
        node.input = this
    }
}

/** Passive observation only. SaltUI and the cover remain the click owners. */
private class HoverNode(var input: HoverInput) : Modifier.Node(), PointerInputModifierNode {
    private var inside = false

    private fun leave() {
        if (!inside) return
        inside = false
        input.leave.run()
    }

    override fun onCancelPointerInput() = leave()
    override fun onDetach() = leave()
    override fun onReset() = leave()

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Main) return
        val type = pointerEvent.type
        if (type == PointerEventType.Exit) return leave()
        val p = pointerEvent.changes.singleOrNull() ?: return leave()
        // Press capture can deliver further Move events after Exit.
        if (p.type == PointerType.Touch || !p.position.inBounds(bounds)) return leave()
        if (type != PointerEventType.Move && type != PointerEventType.Enter) return
        val first = !inside
        inside = true
        val enter = input.enter
        if (first && enter != null) enter.run()
        else input.move.accept(p.position.packedValue)
    }
}

/** One pointer owner per mounted viewer, independent of the case artwork and toolbar. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
object OrbitGestures {
    fun interface Drag { fun move(dx: Float, dy: Float): Boolean }
    fun interface Wheel { fun scroll(delta: Float): Boolean }
    fun interface DragEnd { fun finish(releaseMoved: Boolean) }

    enum class Stage {
        VIEWPORT, EXCLUDED, PREUSED, SEEN, USED_PRESS, INVALID, PRESS, RESYNC,
        RECOVERED, USED_STEP, UNOWNED, REJECTED, RELEASE, CANCEL
    }
    fun interface Trace { fun event(stage: Stage) }

    private fun PointerEvent.primaryDown() = type == PointerEventType.Press &&
        (button == PointerButton.Primary || (button == null && buttons.isPrimaryPressed))

    // Observe the existing viewport before its children. Do not add a full-screen
    // hit target above the controls, hold the pointer or consume a single event.
    @JvmStatic
    fun observe(base: Modifier, top: Int, height: Int, trace: Trace): Modifier =
        base.then(Viewport(top, height, trace))

    private data class Viewport(val top: Int, val height: Int, val trace: Trace) :
        ModifierNodeElement<Observer>() {
        override fun create() = Observer(this)
        override fun update(node: Observer) { node.viewport = this }
    }

    private class Observer(var viewport: Viewport) : Modifier.Node(), PointerInputModifierNode {
        override fun sharePointerInputWithSiblings() = true
        override fun onCancelPointerInput() = Unit
        override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
            if (pass != PointerEventPass.Initial || !pointerEvent.primaryDown()) return
            val p = pointerEvent.changes.singleOrNull() ?: return
            if (p.type != PointerType.Mouse || !p.position.inBounds(bounds)) return
            val localY = p.position.y - viewport.top
            val trace = viewport.trace
            if (localY < 0f || localY >= viewport.height) return trace.event(Stage.EXCLUDED)
            trace.event(Stage.VIEWPORT)
            if (p.isConsumed) trace.event(Stage.PREUSED)
        }
    }

    @JvmStatic
    @JvmOverloads
    fun attach(base: Modifier, drag: Drag, wheel: Wheel, end: DragEnd? = null, trace: Trace? = null): Modifier =
        base.then(Input(drag, wheel, end, trace))

    @JvmStatic
    fun dispatchWheel(event: PointerEvent, wheel: Wheel) {
        for (p in event.changes) {
            val delta = p.scrollDelta.y
            if (!p.isConsumed && delta.isFinite() && delta != 0f && wheel.scroll(delta)) {
                p.consume()
                return
            }
        }
    }

    private data class Input(val drag: Drag, val wheel: Wheel, val end: DragEnd?, val trace: Trace?) : ModifierNodeElement<Viewer>() {
        override fun create() = Viewer(this)
        override fun update(node: Viewer) {
            if (node.input != this) node.onCancelPointerInput()
            node.input = this
        }
    }

    private class Viewer(var input: Input) : Modifier.Node(), PointerInputModifierNode {
        private var owner: PointerId? = null
        private var inside = false
        private var anchor = Offset.Zero
        private var moving = false
        private var fresh = false
        private var unowned = false

        private fun stop(releaseMoved: Boolean = false) {
            if (!moving) return
            moving = false
            input.end?.finish(releaseMoved)
        }

        // Each press supplies its own origin. Some desktops send a final Move
        // before Release, others provide the last position with Release itself.
        private fun advance(p: PointerInputChange, recovered: Boolean): Boolean {
            val delta = p.position - anchor
            anchor = p.position
            if (delta.x == 0f && delta.y == 0f) return false
            fresh = false
            if (!input.drag.move(delta.x, delta.y)) {
                input.trace?.event(Stage.REJECTED)
                stop()
                return false
            }
            moving = true
            if (recovered) input.trace?.event(Stage.RECOVERED)
            p.consume()
            return true
        }

        override fun onCancelPointerInput() {
            if (owner != null) input.trace?.event(Stage.CANCEL)
            owner = null
            fresh = false
            inside = false
            stop()
        }

        override fun onDetach() = onCancelPointerInput()
        override fun onReset() = onCancelPointerInput()

        override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
            val e = pointerEvent
            if (e.type == PointerEventType.Scroll) {
                if (pass == PointerEventPass.Initial) {
                    stop()
                    val p = e.changes.singleOrNull() ?: return onCancelPointerInput()
                    if (p.id == owner) {
                        fresh = false
                        anchor = p.position
                        inside = inside && anchor.inBounds(bounds)
                    }
                    if (p.position.inBounds(bounds)) dispatchWheel(e, input.wheel)
                }
                return
            }
            val p = e.changes.singleOrNull() ?: return onCancelPointerInput()
            // This node is on the empty, bounded viewer surface, never on a
            // toolbar button. Resolve each mouse change exactly once before
            // a later handler can turn a short drag into another gesture.
            val mouse = p.type == PointerType.Mouse
            val phase = if (mouse) PointerEventPass.Initial else PointerEventPass.Main
            if (pass != phase) return
            val down = mouse && e.primaryDown()
            if (down) input.trace?.event(Stage.SEEN)
            if (down || !p.pressed) unowned = false
            if (p.isConsumed) {
                if (down) input.trace?.event(Stage.USED_PRESS)
                else if (owner == p.id) input.trace?.event(Stage.USED_STEP)
                return onCancelPointerInput()
            }
            val hit = p.position.inBounds(bounds)
            if (down && (!hit || !p.pressed || !e.buttons.isPrimaryPressed))
                input.trace?.event(Stage.INVALID)
            // A fresh press in this node is our first known point. A desktop
            // Enter can still carry the old hover location. Never override
            // an observed exit, a consumed event or a changed owner.
            val oldInside = p.previousPosition.inBounds(bounds)
            val direct = inside && hit && anchor.inBounds(bounds) && (oldInside || fresh)
            if (e.type == PointerEventType.Release && !p.pressed) {
                try {
                    if (owner == p.id && p.previousPressed && direct
                        && !e.buttons.isPrimaryPressed) {
                        stop(advance(p, !oldInside))
                    }
                } finally {
                    if (owner == p.id) {
                        owner = null
                        input.trace?.event(Stage.RELEASE)
                    }
                    onCancelPointerInput()
                }
                return
            }
            if (!e.buttons.isPrimaryPressed || !p.pressed) return onCancelPointerInput()
            if (e.type == PointerEventType.Press) {
                onCancelPointerInput()
                // A genuine, explicit primary down can follow a missed up.
                // An ambiguous held move or a second button can never start it.
                val resync = down && p.previousPressed && e.button == PointerButton.Primary &&
                    e.buttons.indexOfLastPressed() == 0
                if (hit && (!mouse || down) && (!p.previousPressed || resync)) {
                    if (resync) input.trace?.event(Stage.RESYNC)
                    owner = p.id
                    anchor = p.position
                    inside = true
                    fresh = p.type == PointerType.Mouse
                    if (fresh) p.consume()
                    input.trace?.event(Stage.PRESS)
                } else if (down && hit) input.trace?.event(Stage.INVALID)
                return
            }
            if (mouse && owner == null && !unowned && hit && e.type == PointerEventType.Move &&
                p.position != p.previousPosition) {
                unowned = true
                input.trace?.event(Stage.UNOWNED)
            }
            if (owner != p.id || (!p.previousPressed && !fresh)) return onCancelPointerInput()
            // Pointer capture can still deliver moves and scrolls over the
            // toolbar. Resume at the re-entry point, never across the gap.
            inside = hit && e.type != PointerEventType.Exit
            // After remount, Compose can label the first in-bounds move
            // following a fresh press as Enter. Both endpoints must be inside.
            if (!direct || (e.type != PointerEventType.Move && e.type != PointerEventType.Enter)) {
                fresh = false
                anchor = p.position
                return stop()
            }
            advance(p, !oldInside || !p.previousPressed)
        }
    }
}
