@file:JvmName("LidFrameClock")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.runtime.withFrameNanos
import java.util.concurrent.CancellationException
import java.util.function.Consumer
import java.util.function.LongPredicate

/**
 * Runs inside the player's existing LaunchedEffect. One outstanding frame per
 * presentation. Deliver the timestamp inside the frame dispatch, before draw.
 * Cancellation belongs to Compose and must not start a timer fallback.
 */
suspend fun runLidFrames(frame: LongPredicate, finished: Runnable, failed: Consumer<Throwable>) {
    try {
        while (withFrameNanos { stamp -> frame.test(stamp) }) {
            // The next request is made only while the same ticket is live.
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        failed.accept(error)
    } catch (error: LinkageError) {
        failed.accept(error)
    } finally {
        finished.run()
    }
}
