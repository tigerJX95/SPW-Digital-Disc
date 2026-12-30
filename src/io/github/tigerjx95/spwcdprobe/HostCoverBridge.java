package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.layer.GraphicsLayer;
import androidx.compose.ui.layout.LayoutCoordinates;
import androidx.compose.ui.node.LayoutNode;
import androidx.compose.ui.node.NodeCoordinator;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
/** Live native cover nodes; no painter snapshot survives a track change. */
final class HostCoverBridge {
    private static final ClassValue<List<java.lang.reflect.Field>> SHADER_FIELDS = new ClassValue<>() {
        @Override protected List<java.lang.reflect.Field> computeValue(Class<?> painterType) {
            var fields = new ArrayList<java.lang.reflect.Field>();
            for (Class<?> type = painterType; type != null; type = type.getSuperclass()) {
                for (var field : type.getDeclaredFields()) {
                    if (field.getType() == org.jetbrains.skia.Shader.class
                            && !java.lang.reflect.Modifier.isStatic(field.getModifiers())
                            && field.trySetAccessible()) fields.add(field);
                }
            }
            return List.copyOf(fields);
        }
    };

    // Retain the verified painter identity so placeholders never become covers.
    private static org.jetbrains.skia.Shader readyShader(Object painter) {
        if (painter == null || !painter.getClass().getName().equals(HostCompatibility.current().painter())) return null;
        for (var field : SHADER_FIELDS.get(painter.getClass())) {
            try {
                if (field.get(painter) instanceof org.jetbrains.skia.Shader shader && !shader.isClosed()) return shader;
            } catch (IllegalAccessException ignored) {
                // An unreadable field cannot supply artwork.
            }
        }
        return null;
    }

    private static final ClassValue<Optional<java.lang.reflect.Field>> LAYER = new ClassValue<>() {
        @Override protected Optional<java.lang.reflect.Field> computeValue(Class<?> type) {
            if (!type.getName().equals(HostCompatibility.current().layerPainter())) return Optional.empty();
            java.lang.reflect.Field result = null;
            for (var field : type.getDeclaredFields()) {
                if (field.getType() != GraphicsLayer.class || java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                if (result != null || !field.trySetAccessible()) return Optional.empty();
                result = field;
            }
            return Optional.ofNullable(result);
        }
    };

    private static GraphicsLayer readyLayer(Object painter) {
        if (painter == null || !painter.getClass().getName().equals(HostCompatibility.current().layerPainter())) return null;
        var field = LAYER.get(painter.getClass()).orElse(null);
        if (field == null) return null;
        try {
            var layer = (GraphicsLayer) field.get(painter);
            return layer != null && PlaybackCoverLayer.recordedCoverReady(layer) ? layer : null;
        } catch (IllegalAccessException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static boolean imageReady(Object painter) { return readyShader(painter) != null || readyLayer(painter) != null; }

    record Image(Object painter, LayoutCoordinates coordinates, long area) {}

    static DiscImage capture(Object painter) throws Exception {
        return capture(painter, null, null).image();
    }
    static CoverSnapshots.Capture capture(Object painter, CoverSnapshots cache, String song) throws Exception {
        var shader = readyShader(painter);
        var layer = shader == null ? readyLayer(painter) : null;
        if (shader == null && layer == null) throw new IllegalStateException("No decoded host cover");
        long size = (Long) PainterDrawBinding.INTRINSIC_SIZE.invoke(painter);
        float width = RootRenderer.x(size), height = RootRenderer.y(size);
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0) {
            throw new IllegalStateException("Invalid host cover size");
        }
        if (layer != null) {
            // rememberGraphicsLayer can reuse the same layer for a new bitmap.
            // The outer painter is the identity shared by the live node and the draw hook.
            return cache == null ? new CoverSnapshots.Capture(DiscImage.captureLayer(layer, width, height), false, width, height)
                    : cache.captureLayer(song, painter, layer, width, height);
        }
        return cache == null ? new CoverSnapshots.Capture(DiscImage.capture(shader, width, height), false, width, height)
                : cache.capture(song, shader, width, height);
    }
    static List<Image> images(LayoutCoordinates root){
        List<Image> images=new ArrayList<>();
        if(root instanceof NodeCoordinator coordinator)visitPainters(coordinator.getLayoutNode(),(painter,node)->{
            images.add(new Image(painter,node.getCoordinates(),(long)node.getWidth()*node.getHeight()));
            return false;
        });
        // AnimatedContent may keep a large outgoing image beside the smaller
        // incoming image. Do not discard the latter: its draw is the wake-up
        // signal for a newly loaded cover. Prefer large nodes only as fallback.
        images.sort(Comparator.comparingLong(Image::area).reversed());
        return images;
    }
    private static final ClassValue<Optional<java.lang.reflect.Method>> PAINTER_GETTERS = new ClassValue<>() {
        @Override protected Optional<java.lang.reflect.Method> computeValue(Class<?> type) {
            if (!type.getName().equals("androidx.compose.ui.draw.PainterElement")) return Optional.empty();
            try {
                var getter = type.getDeclaredMethod("getPainter");
                return getter.getReturnType() == androidx.compose.ui.graphics.painter.Painter.class
                        && !java.lang.reflect.Modifier.isStatic(getter.getModifiers())
                        && getter.trySetAccessible() ? Optional.of(getter) : Optional.empty();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return Optional.empty();
            }
        }
    };
    static boolean anyPainter(LayoutCoordinates root,Object painter,Predicate<LayoutCoordinates> matches){
        return root instanceof NodeCoordinator coordinator
                && visitPainters(coordinator.getLayoutNode(),
                        (candidate,node)->candidate==painter&&matches.test(node.getCoordinates()));
    }
    private static boolean visitPainters(LayoutNode node,BiPredicate<Object,LayoutNode> visitor){
        if(!node.isAttached())return false;
        if(node.getModifier().any(element->{
            var getter = PAINTER_GETTERS.get(element.getClass()).orElse(null);
            if(getter != null)try{
                return visitor.test(getter.invoke(element),node);
            }catch(ReflectiveOperationException | RuntimeException ignored){}
            return false;
        }))return true;
        for(LayoutNode child:ComposeHostBindings.children(node))if(visitPainters(child,visitor))return true;
        return false;
    }
    static void invalidate(LayoutCoordinates root){
        if(root instanceof NodeCoordinator coordinator)invalidate(coordinator.getLayoutNode());
    }
    private static void invalidate(LayoutNode node){
        if(!node.isAttached())return;
        // Restore root/reflection caches too, not only the Image's own layer.
        ComposeHostBindings.inner(node).invalidateLayer();
        for(LayoutNode child:ComposeHostBindings.children(node))invalidate(child);
    }
}
