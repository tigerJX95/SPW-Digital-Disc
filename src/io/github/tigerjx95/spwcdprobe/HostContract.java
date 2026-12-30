package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.WorkshopApi;
import java.util.*;
import java.io.IOException;
import java.lang.reflect.Modifier;
import net.bytebuddy.jar.asm.*;
import static net.bytebuddy.jar.asm.Opcodes.*;
import static io.github.tigerjx95.spwcdprobe.HostBytecode.*;

/** Second-tier checks for a desktop build whose class files differ from the reference archives. */
final class HostContract {
    private static final String CONTROL = "com/xuncorp/voxzen/service/PlaybackController";
    private static final String SERVICE = "com/xuncorp/voxzen/service/PlaybackService";
    private static final String SHEET = "com/xuncorp/voxzen/ui/component/PlayerSheetState";
    private static final String SALT = "com/moriafly/salt/ui/";
    private static final String R = "androidx/compose/runtime/";
    private static final String G = "androidx/compose/ui/graphics/";
    private static final String BITMAP = "org/jetbrains/skia/Bitmap";
    private static final String IMAGE = "com/xuncorp/voxzen/image/";
    private static final String REF = IMAGE+"RefCountedImageBitmap";
    private static final String PAINTER = G+"painter/Painter";
    private static final String LAYER = G+"layer/GraphicsLayer";
    private static final String SCOPE = G+"drawscope/DrawScope";
    private static final String READER = "(L"+R+"Composer;)L"+PAINTER+";";
    private static final String FACTORY = "(L"+BITMAP+";L"+R+"Composer;)L"+PAINTER+";";
    private static final String WRAPPER = "(L"+LAYER+";JB)V";
    private static final String BITMAP_CTOR = "(L"+BITMAP+";)V";

    private HostContract() {}

    // Discovery only sees top-level host classes passing the constant-pool prefilter.
    // Require the callback on the same method, not a string found in a different function.
    static boolean isPlaybackReader(ClassReader reader) {
        for (var b:new HostBytecode(reader).bodies)
            if (b.method.desc().equals(READER) && b.calls.stream().anyMatch(c ->
                    c.owner().equals(IMAGE+"RememberImageBitmapReferenceKt") && c.name().equals("rememberImageBitmapReference"))) return true;
        return false;
    }

    static HostCompatibility.Layer verify(ClassLoader loader,HostClassDiscovery.Targets targets)
            throws IOException,ReflectiveOperationException {
        verifyController(loader);
        verifySheet(loader);
        var reader = read(loader,targets.playbackReader().replace('.','/'));
        var source = reader.method(null,READER,ACC_PUBLIC);
        Member create = source.call(INVOKESTATIC,null,null,FACTORY);
        source.ordered(
            source.call(INVOKESTATIC,IMAGE+"RememberImageBitmapReferenceKt","rememberImageBitmapReference",
                    "(L"+REF+";L"+R+"Composer;I)L"+REF+"$Reference;"),
            source.call(INVOKEVIRTUAL,REF+"$Reference","getBitmap","()L"+G+"ImageBitmap;"),
            source.call(INVOKESTATIC,G+"SkiaImageAsset_skikoKt","asSkiaBitmap","(L"+G+"ImageBitmap;)L"+BITMAP+";"),
            create);

        var paint = read(loader,targets.painter().replace('.','/'));
        checkShader(paint.reader);
        var producer = drawingClass(loader,create.owner());
        var factory = producer.factory(create);
        boolean layered = factory.calls.stream().anyMatch(c -> c.desc().equals(WRAPPER)
                || c.desc().equals(FACTORY) || c.name().equals("rememberGraphicsLayer"));
        if (!layered) {
            checkShaderFactory(factory,paint.name);
            return null;
        }
        // Trace the actual nested factory. A matching constructor elsewhere in the archive
        // cannot turn an unrelated Painter into the current song's artwork.
        Member inner = factory.call(INVOKESTATIC,null,null,FACTORY);
        Member wrap = factory.call(INVOKESPECIAL,null,"<init>",WRAPPER);
        factory.ordered(inner,factory.call(INVOKESTATIC,G+"GraphicsLayerScopeKt","rememberGraphicsLayer",
                "(L"+R+"Composer;I)L"+LAYER+";"),wrap);
        require(factory.calls.stream().noneMatch(c->c.desc().equals(BITMAP_CTOR)),"mixed bitmap and layer factories");
        checkShaderFactory(drawingClass(loader,inner.owner()).factory(inner),paint.name);
        verifyRecording(producer,factory);
        verifyWrapper(drawingClass(loader,wrap.owner()));
        return new HostCompatibility.Layer(HostCompatibility.entry(wrap.owner(),loader),
                HostCompatibility.entry(producer.name,loader));
    }

    private static HostBytecode drawingClass(ClassLoader loader,String name) throws IOException,ClassNotFoundException {
        require((name.startsWith("androidx/compose/ui/")||name.startsWith("com/xuncorp/voxzen/ui/"))
                && !name.contains("..") && !name.contains("//"),"unexpected drawing class "+name);
        return read(loader,name);
    }

    private static void checkShaderFactory(Body factory,String painter) {
        var ctor=factory.call(INVOKESPECIAL,null,"<init>",BITMAP_CTOR);
        require(ctor.owner().equals(painter),"wrong bitmap painter target");
        require(factory.calls.stream().noneMatch(c -> c.desc().equals(FACTORY) || c.desc().equals(WRAPPER)
                || c.name().equals("rememberGraphicsLayer")),"recursive or mixed bitmap factory");
    }

    private static void verifyRecording(HostBytecode recorder,Body factory) {
        String effect="(L"+LAYER+";L"+PAINTER+";L"+R+"DisposableEffectScope;)L"+R+"DisposableEffectResult;";
        var capture=one(factory.targets,h -> h.getOwner().equals(recorder.name) && h.getDesc().equals(effect)
                && h.getTag()==H_INVOKESTATIC,"playback recording callback");
        var callback=recorder.method(capture.getName(),effect,ACC_STATIC);
        var record=callback.call(INVOKEVIRTUAL,LAYER,null,
                "(Landroidx/compose/ui/unit/Density;Landroidx/compose/ui/unit/LayoutDirection;JLkotlin/jvm/functions/Function1;)V");
        require(record.name().startsWith("record-"),"unexpected layer recording method");
        var draw=one(callback.targets,h -> h.getOwner().equals(recorder.name) && h.getTag()==H_INVOKESTATIC
                && h.getDesc().equals("(L"+PAINTER+";JL"+SCOPE+";)Lkotlin/Unit;"),"layer drawing callback");
        var drawBody=recorder.method(draw.getName(),draw.getDesc(),ACC_STATIC);
        Member paint=drawBody.call(INVOKESTATIC,PAINTER,null,
                "(L"+PAINTER+";L"+SCOPE+";JFL"+G+"ColorFilter;ILjava/lang/Object;)V");
        require(paint.name().startsWith("draw-") && paint.name().endsWith("$default"),"unexpected layer painter draw");
    }

    private static void verifyWrapper(HostBytecode wrapper) {
        require(PAINTER.equals(wrapper.reader.getSuperName()) && (wrapper.reader.getAccess()&ACC_ABSTRACT)==0,
                "invalid layer painter base");
        var layer=wrapper.field(null,"L"+LAYER+";",ACC_FINAL);
        var size=wrapper.field(null,"J",ACC_FINAL);
        var ctor=wrapper.method("<init>",WRAPPER,ACC_PUBLIC);
        var init=ctor.call(INVOKESPECIAL,wrapper.name,"<init>","(L"+LAYER+";J)V");
        var delegate=wrapper.method(init.name(),init.desc(),0);
        delegate.field(PUTFIELD,layer);
        delegate.field(PUTFIELD,size);
        wrapper.method(PainterDrawBinding.INTRINSIC_SIZE.getName(),"()J",ACC_PUBLIC).field(GETFIELD,size);
        Body draw=wrapper.method("onDraw","(L"+SCOPE+";)V",ACC_PROTECTED);
        draw.field(GETFIELD,layer);
        draw.call(INVOKESTATIC,G+"layer/GraphicsLayerKt","drawLayer","(L"+SCOPE+";L"+LAYER+";)V");
    }

    static void checkShader(ClassReader reader) {
        try {
            require(CoverPainterIdentity.candidate(reader),"invalid shader fields");
            var painter = new HostBytecode(reader);
            var shader=painter.field(null,"Lorg/jetbrains/skia/Shader;",ACC_FINAL);
            var brush=painter.field(null,"L"+G+"ShaderBrush;",ACC_FINAL);
            var size=painter.field(null,"J",ACC_FINAL);
            var ctor=painter.method("<init>",BITMAP_CTOR,ACC_PUBLIC);
            ctor.field(PUTFIELD,shader);
            ctor.field(PUTFIELD,brush);
            ctor.field(PUTFIELD,size);
            var make=one(ctor.calls,c -> c.flags()==INVOKESTATIC && c.owner().equals(BITMAP)
                    && c.name().startsWith("makeShader-") && c.desc().endsWith(")Lorg/jetbrains/skia/Shader;"),"bitmap shader");
            ctor.ordered(make,ctor.call(INVOKESTATIC,G+"BrushKt","ShaderBrush","(L"+G+"Shader;)L"+G+"ShaderBrush;"),
                    ctor.call(INVOKEVIRTUAL,BITMAP,"getWidth","()I"),ctor.call(INVOKEVIRTUAL,BITMAP,"getHeight","()I"));
            painter.method(PainterDrawBinding.INTRINSIC_SIZE.getName(),"()J",ACC_PUBLIC).field(GETFIELD,size);
            Body draw=painter.method("onDraw","(L"+SCOPE+";)V",ACC_PROTECTED);
            draw.field(GETFIELD,brush);
            one(draw.calls,c -> c.flags()==INVOKESTATIC && c.owner().equals(SCOPE) && c.name().startsWith("drawRect-")
                   && c.desc().startsWith("(L"+SCOPE+";L"+G+"Brush;"),"brush draw");
            var close=painter.method("close","()V",ACC_PUBLIC);
            close.field(GETFIELD,shader);
            close.call(INVOKEVIRTUAL,"org/jetbrains/skia/impl/Managed","close","()V");
        } catch(IllegalStateException reason) {
            throw new IllegalStateException("Cover painter implementation fingerprint differs and contract failed: "+reason.getMessage(),reason);
        }
    }

    private static void verifyController(ClassLoader loader) throws IOException,ReflectiveOperationException {
        var c=read(loader,CONTROL);
        c.field("INSTANCE","L"+CONTROL+";",ACC_PUBLIC|ACC_STATIC|ACC_FINAL);
        var service=c.field("service","L"+SERVICE+";",ACC_STATIC);
        var type=Class.forName(CONTROL.replace('/','.'),false,loader);
        var serviceType=Class.forName(SERVICE.replace('/','.'),false,loader);
        // Bind queue access without evaluating INSTANCE, calling a getter or changing playback.
        new BookletQueue.Binding(type);
        for (String name:List.of("prepare","play","setPlaybackQueue")) {
            boolean queue=name.equals("setPlaybackQueue");
            String descriptor=queue?"(Ljava/util/List;I)V":"()V";
            Body b=c.method(name,descriptor,ACC_PUBLIC);
            b.field(GETSTATIC,service);
            Member call=b.call(INVOKEVIRTUAL,null,name,descriptor);
            Class<?> owner=Class.forName(call.owner().replace('/','.'),false,loader);
            require(owner.isAssignableFrom(serviceType),"unexpected playback delegate "+name);
            var target=queue?owner.getMethod(name,List.class,int.class):owner.getMethod(name);
            require(!Modifier.isStatic(target.getModifiers()) && target.getReturnType()==void.class,"invalid playback delegate "+name);
            require(b.calls.stream().filter(m->m.flags()==INVOKEVIRTUAL).count()==1,"ambiguous playback operation "+name);
        }
        Class<?> playback=WorkshopApi.Playback.class;
        for (var method:List.of(playback.getMethod("play"),playback.getMethod("isPlaying"),playback.getMethod("getCurrentMediaItem"))) {
            require(!Modifier.isStatic(method.getModifiers()),"unexpected Workshop getter "+method.getName());
            Class<?> expected=switch(method.getName()){
                case "play" -> void.class;
                case "isPlaying" -> boolean.class;
                default -> com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem.class;
            };
            require(method.getReturnType()==expected,"wrong Workshop result "+method.getName());
        }
    }

    private static void verifySheet(ClassLoader loader) throws IOException,ReflectiveOperationException {
        var sheet=read(loader,SHEET);
        SheetStateBinding.resolve(Class.forName(SHEET.replace('/','.'),false,loader));
        var bottom=SALT+"BottomSheetState";
        var state=sheet.field(null,"L"+bottom+";",ACC_FINAL);
        var derived=sheet.field(null,"L"+R+"State;",ACC_FINAL);
        var constructor=sheet.method("<init>","(L"+bottom+";)V",ACC_PUBLIC);
        constructor.field(PUTFIELD,state);
        constructor.field(PUTFIELD,derived);
        constructor.call(INVOKESTATIC,R+"SnapshotStateKt","derivedStateOf","(Lkotlin/jvm/functions/Function0;)L"+R+"State;");
        var source=one(constructor.targets,h->h.getTag()==H_INVOKESTATIC && h.getOwner().equals(SHEET)
                && h.getDesc().equals("(L"+SHEET+";)Z"),"settled-state source");
        Body settled=sheet.method(source.getName(),source.getDesc(),ACC_STATIC);
        settled.ordered(settled.call(INVOKEVIRTUAL,bottom,"isFullyExpanded","()Z"),
                settled.call(INVOKEVIRTUAL,SALT+"AnchoredDraggableState","isAnimationRunning","()Z"));
        require(settled.branches.size()>=2 && settled.branches.subList(0,2).equals(List.of(IFEQ,IFNE))
                && !settled.returns.contains(IXOR),"inverted settled-state condition");
        var flags=sheet.bodies.stream().filter(b->b.method.has(ACC_PUBLIC) && !b.method.has(ACC_STATIC)
                && !b.method.has(ACC_SYNTHETIC) && b.method.desc().equals("()Z")).toList();
        require(flags.size()==2,"expected two visibility getters");
        var target=one(flags,b->b.calls.stream().anyMatch(c->c.name().equals("getTargetValue")),"target-state getter");
        target.field(GETFIELD,state);
        target.call(INVOKEVIRTUAL,bottom,"getTargetValue","()L"+SALT+"BottomSheetValue;");
        target.field(GETSTATIC,new Member(0,SALT+"BottomSheetValue","Expanded","L"+SALT+"BottomSheetValue;"));
        require(target.branches.equals(List.of(IF_ACMPNE)) && target.returns.equals(List.of(ICONST_1,IRETURN,ICONST_0,IRETURN)),
                "invalid expansion target condition");
        var visible=one(flags,b->b!=target,"settled-state getter");
        visible.field(GETFIELD,derived);
        visible.ordered(visible.call(INVOKEINTERFACE,R+"State","getValue","()Ljava/lang/Object;"),
                visible.call(INVOKEVIRTUAL,"java/lang/Boolean","booleanValue","()Z"));
        require(visible.branches.isEmpty() && visible.returns.equals(List.of(IRETURN)),"inverted settled-state getter");
    }
}
