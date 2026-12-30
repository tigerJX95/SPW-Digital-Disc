package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.BoxScope;
import androidx.compose.foundation.layout.SizeKt;
import androidx.compose.runtime.Composer;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.Modifier;
import com.moriafly.salt.ui.BottomSheetState;
import kotlin.Unit;
import kotlin.jvm.functions.Function3;

/** One host-driven transform for the saved page, its reflection and all of its controls. */
record RestoredPageTravel(BottomSheetState panel, float distance) {
    private double progress() {
        try {
            return panel.progress();
        } catch (RuntimeException | LinkageError unavailable) {
            // An invalid sample must never flash a full-size page. SETTLED
            // removes the transform regardless of the last transient sample.
            return 0;
        }
    }

    static void content(boolean restored, RestoredPageTravel travel, BoxScope parent, Composer composer,
                        Function3<BoxScope, Composer, Integer, Unit> children) {
        if (!restored) {
            children.invoke(parent, composer, 0);
            return;
        }
        // Keep the same parent when the movement ends. Removing the modifier
        // alone preserves remembered painters, click ownership and the open pose.
        Modifier bounds = SizeKt.fillMaxSize(Modifier.Companion, 1f);
        if (travel != null) bounds = DiscInput.restoredSurface(bounds, travel.distance, travel::progress);
        BoxKt.Box(bounds, Alignment.Companion.getTopStart(), false, children, composer, 0, 0);
    }
}
