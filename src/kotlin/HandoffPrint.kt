@file:JvmName("CoverComposition")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize
import java.util.function.Consumer

@Composable
fun rememberHandoffPrint(owner: Any, log: Consumer<String>): HandoffPrint {
    val graphics = LocalGraphicsContext.current
    return remember(owner, graphics) { HandoffPrint(graphics, log) }
}

fun interface PrintCommands {
    @Throws(Exception::class)
    fun draw(scope: DrawScope)
}

/** Only the unprojected, stationary ink of a closed sleeve. All transforms, signatures,
 * rounded clips and the reflection mask remain with the existing parent renderers. */
class HandoffPrint(private val context: GraphicsContext, private val log: Consumer<String>) : RememberObserver {
    private var layer: GraphicsLayer? = null
    private var source: Any? = null
    private var crop: Any? = null
    private var enabled = true

    override fun onRemembered() = Unit
    override fun onAbandoned() = dispose()
    override fun onForgotten() = dispose()

    private fun dispose() {
        enabled = false
        retire()
    }

    fun retire() {
        val old = layer ?: return
        layer = null
        source = null
        crop = null
        try {
            context.releaseGraphicsLayer(old)
        } catch (_: RuntimeException) {
            // A removed window may already have released the scene.
        }
    }

    /** A single recording is replayed by the existing front and reflection passes.
     * A failed recording never becomes a cache hit, even if its dimensions match. */
    fun paint(scope: DrawScope, image: Any, bounds: Any?, width: Int, height: Int, commands: PrintCommands): Boolean {
        if (!enabled || width !in 1..8192 || height !in 1..8192) return false
        try {
            val node = layer ?: context.createGraphicsLayer().also { layer = it }
            val size = IntSize(width, height)
            if (source !== image || crop != bounds || node.size != size) {
                source = null
                node.record(scope, scope.layoutDirection, size) { commands.draw(this) }
                crop = bounds
                source = image
            }
            scope.drawLayer(node)
            return true
        } catch (e: Exception) {
            return failed(e)
        } catch (e: LinkageError) {
            return failed(e)
        }
    }

    private fun failed(error: Throwable): Boolean {
        dispose()
        log.accept("COVER_PRINT_FALLBACK reason=" + error.javaClass.simpleName)
        return false
    }
}
