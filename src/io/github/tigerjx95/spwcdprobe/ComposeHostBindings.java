package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.Paint;
import androidx.compose.ui.graphics.Path;
import androidx.compose.ui.graphics.SkiaBackedPaint_skikoKt;
import androidx.compose.ui.graphics.SkiaBackedPath_skikoKt;
import androidx.compose.ui.node.LayoutNode;
import androidx.compose.ui.node.NodeCoordinator;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/** Compose factory and layout-node bindings shared by the verified desktop hosts. */
final class ComposeHostBindings {
    private static final Method PATH = factory(SkiaBackedPath_skikoKt.class, "Path", Path.class);
    private static final Method PAINT = factory(SkiaBackedPaint_skikoKt.class, "Paint", Paint.class);
    private static final Method CHILDREN = layoutMethod("getChildren", List.class);
    private static final Method INNER = layoutMethod("getInnerCoordinator", NodeCoordinator.class);
    private static final Method INNER_LAYER = layoutMethod("getInnerLayerCoordinator", NodeCoordinator.class);
    private static final Method INVALIDATE = layoutMethod("invalidateLayer", void.class);

    private ComposeHostBindings() {}

    // Initialize the bindings before installing any drawing hooks.
    static void verify() {}

    static Path path() { return (Path) invoke(PATH, null); }
    static Paint paint() { return (Paint) invoke(PAINT, null); }

    @SuppressWarnings("unchecked")
    static List<LayoutNode> children(LayoutNode node) {
        return (List<LayoutNode>) invoke(CHILDREN, node);
    }

    static NodeCoordinator inner(LayoutNode node) { return (NodeCoordinator) invoke(INNER, node); }
    static boolean hasInnerLayer(LayoutNode node) { return invoke(INNER_LAYER, node) != null; }
    static void invalidateLayer(LayoutNode node) { invoke(INVALIDATE, node); }

    private static Method factory(Class<?> owner, String name, Class<?> result) {
        try {
            var method = owner.getMethod(name);
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == result) return method;
        } catch (NoSuchMethodException missing) {
            throw new IllegalStateException("Missing Compose factory " + name, missing);
        }
        throw new IllegalStateException("Unexpected Compose factory signature " + name);
    }

    private static Method layoutMethod(String name, Class<?> result) {
        var matches = Arrays.stream(LayoutNode.class.getMethods())
                .filter(method -> method.getName().startsWith(name + "$")
                        && !Modifier.isStatic(method.getModifiers())
                        && method.getParameterCount() == 0
                        && method.getReturnType() == result)
                .toList();
        if (matches.size() != 1) {
            throw new IllegalStateException("Expected one Compose layout method " + name + ", found " + matches.size());
        }
        return matches.getFirst();
    }

    private static Object invoke(Method method, Object receiver) {
        try {
            return method.invoke(receiver);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
            if (failure.getCause() instanceof Error error) throw error;
            throw new IllegalStateException("Compose method failed: " + method.getName(), failure.getCause());
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot access Compose method: " + method.getName(), failure);
        }
    }
}
