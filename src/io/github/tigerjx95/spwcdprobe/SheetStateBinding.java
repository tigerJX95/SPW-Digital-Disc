package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import com.moriafly.salt.ui.BottomSheetState;
import com.moriafly.salt.ui.BottomSheetValue;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/** The verified sheet class exposes two boolean conditions, both required for passive display. */
final class SheetStateBinding {
    private final List<Method> conditions;
    private final Method panel;
    enum ArtworkStage { HIDDEN, MOVING, SETTLED }

    private SheetStateBinding(List<Method> conditions, Method panel) {
        this.conditions = conditions;
        this.panel = panel;
    }

    private static final class Cached {
        static final SheetStateBinding VALUE = resolve(PlayerSheetState.class);
    }

    static SheetStateBinding current() { return Cached.VALUE; }

    static SheetStateBinding resolve(Class<?> owner) {
        var conditions = Arrays.stream(owner.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers())
                        && !Modifier.isStatic(method.getModifiers())
                        && !method.isSynthetic()
                        && method.getParameterCount() == 0
                        && method.getReturnType() == boolean.class)
                .toList();
        if (conditions.size() != 2) {
            throw new IllegalStateException("Expected two sheet visibility conditions in "
                    + owner.getName() + ", found " + conditions.size());
        }
        // The player's accessor is renamed between builds. This capability
        // is optional and must not turn a compatible host into a startup failure.
        var panels = Arrays.stream(owner.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers())
                        && !Modifier.isStatic(method.getModifiers()) && !method.isSynthetic()
                        && method.getParameterCount() == 0
                        && method.getReturnType() == BottomSheetState.class)
                .toList();
        return new SheetStateBinding(conditions, panels.size() == 1 && hasProgress()
                ? panels.getFirst() : null);
    }

    private static boolean hasProgress() {
        try {
            var sample = BottomSheetState.class.getMethod("progress");
            return sample.getReturnType() == float.class && !Modifier.isStatic(sample.getModifiers());
        } catch (ReflectiveOperationException | SecurityException | LinkageError unavailable) {
            return false;
        }
    }

    // Observe the anchors when composing, and the continuously changing
    // offset only inside the layer block. Resizing replaces the anchor set.
    RestoredPageTravel travel(Object sheet) {
        if (sheet == null || panel == null) return null;
        try {
            var state = (BottomSheetState) panel.invoke(sheet);
            if (state == null) return null;
            var anchors = state.getAnchoredDraggableState().getAnchors();
            float distance = anchors.positionOf(BottomSheetValue.Collapsed)
                    - anchors.positionOf(BottomSheetValue.Expanded);
            return Float.isFinite(distance) && distance > 0
                    ? new RestoredPageTravel(state, distance) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    // One condition tracks the expansion target, the other the final position.
    // Their names and reflection order vary. Frame also checks direction and
    // a measured cover click before it permits entry while MOVING.
    ArtworkStage artworkStage(Object sheet) {
        if (sheet == null) return ArtworkStage.HIDDEN;
        try {
            boolean a = Boolean.TRUE.equals(conditions.get(0).invoke(sheet));
            boolean b = Boolean.TRUE.equals(conditions.get(1).invoke(sheet));
            if (a != b) return ArtworkStage.MOVING;
            return a ? ArtworkStage.SETTLED : ArtworkStage.HIDDEN;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot read primary artwork stage", error);
        }
    }

    boolean visible(Object sheet) {
        try {
            for (Method condition : conditions) {
                if (!Boolean.TRUE.equals(condition.invoke(sheet))) return false;
            }
            return true;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot read sheet visibility", error);
        }
    }
}
