package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.bytebuddy.jar.asm.*;
import static net.bytebuddy.jar.asm.Opcodes.*;

/** Real class resources in isolated, temporary archives. Never instantiate the host controller. */
public final class HostContractTest {
    private static final String CONTROL="com.xuncorp.voxzen.service.PlaybackController";
    private static final String SHEET="com.xuncorp.voxzen.ui.component.PlayerSheetState";
    private static final ClassLoader BASE=HostContractTest.class.getClassLoader();
    private static final HostCompatibility.Profile ORIGINAL=HostCompatibility.current();
    private static final String READER=HostClassDiscovery.current().playbackReader();
    private static final String RECORDER=ORIGINAL.layer()==null?"":ORIGINAL.layer().recorder().name();
    private static final String OUTER=ORIGINAL.layerPainter();
    private static final String INPUT="(Landroidx/compose/runtime/Composer;)Landroidx/compose/ui/graphics/painter/Painter;";

    private static byte[] tweak(String name,byte[] bytes,String variant){
        var writer=new ClassWriter(0);
        var visitor=new ClassVisitor(ASM9,writer){
            @Override public void visitEnd(){
                if(variant.equals("ambiguous-sheet") && name.equals(SHEET)){
                    var extra=super.visitMethod(ACC_PUBLIC,"secondTarget","()Z",null,null);
                    extra.visitCode();extra.visitInsn(ICONST_0);extra.visitInsn(IRETURN);extra.visitMaxs(1,1);extra.visitEnd();
                }
                if(variant.equals("ambiguous-reader") && name.equals(READER)){
                    var extra=super.visitMethod(ACC_PUBLIC,"otherSource",INPUT,null,null);
                    extra.visitCode();extra.visitInsn(ACONST_NULL);extra.visitInsn(ARETURN);extra.visitMaxs(1,2);extra.visitEnd();
                }
                if(variant.equals("ambiguous-layer") && name.equals(OUTER))
                    super.visitField(ACC_PRIVATE|ACC_FINAL,"other","Landroidx/compose/ui/graphics/layer/GraphicsLayer;",null,null).visitEnd();
                super.visitEnd();
            }
            @Override public MethodVisitor visitMethod(int flags,String method,String desc,String signature,String[] ex){
                if(variant.equals("missing-queue")&&name.equals(CONTROL)&&method.equals("setPlaybackQueue")
                        &&desc.equals("(Ljava/util/List;I)V"))return null;
                return new MethodVisitor(ASM9,super.visitMethod(flags,method,desc,signature,ex)){
                    @Override public void visitCode(){
                        // Harmless recompile differences, including the normalized shader hash.
                        super.visitCode();
                        super.visitInsn(NOP);
                    }
                    @Override public void visitMethodInsn(int op,String owner,String target,String sig,boolean itf){
                        if(variant.equals("wrong-operation")&&name.equals(CONTROL)&&method.equals("play")&&target.equals("play"))
                            target="stop";
                        if(variant.equals("wrong-target")&&name.equals(SHEET)&&target.equals("isFullyExpanded"))
                            target="isFullyCollapsed";
                        if(variant.equals("wrong-bitmap")&&name.equals(READER)&&target.equals("getBitmap"))
                            target="getAnotherBitmap";
                        if(variant.equals("broken-record")&&name.equals(RECORDER)&&target.startsWith("record-"))
                            target="other-"+target;
                        if(variant.equals("wrong-layer")&&name.equals(OUTER)&&target.equals("drawLayer"))
                            target="otherLayer";
                        super.visitMethodInsn(op,owner,target,sig,itf);
                    }
                };
            }
        };
        new ClassReader(bytes).accept(visitor,0);
        return writer.toByteArray();
    }

    static Set<String> fixture(Path archive,String variant)throws Exception{
        var classes=new LinkedHashSet<>(List.of(ORIGINAL.owner(),ORIGINAL.caller(),ORIGINAL.local(),ORIGINAL.painter(),READER));
        for(var entry:ORIGINAL.critical())classes.add(entry.name());
        try(var zip=new ZipOutputStream(Files.newOutputStream(archive))){
            for(String name:classes){
                var bytes=HostCompatibility.bytes(name,BASE);
                // Preserve the original hook owners. Change the actual production ABI candidates.
                if(!List.of(ORIGINAL.owner(),ORIGINAL.caller(),ORIGINAL.local()).contains(name)){
                    if(!variant.equals("controller-only")||name.equals(CONTROL))bytes=tweak(name,bytes,variant);
                }
                zip.putNextEntry(new ZipEntry(name.replace('.','/')+".class"));
                zip.write(bytes);zip.closeEntry();
            }
        }
        return classes;
    }
    private static void verify(String variant,String failure)throws Exception{
        Path archive=Files.createTempFile("disc-host-contract-",".jar");
        try {
            var classes=fixture(archive,variant);
            try(var loader=new URLClassLoader(new URL[]{archive.toUri().toURL()},BASE){
                @Override public URL getResource(String path){
                    var entry=findResource(path);
                    return entry!=null?entry:super.getResource(path);
                }
                @Override protected Class<?> loadClass(String name,boolean resolve)throws ClassNotFoundException{
                    if(!classes.contains(name))return super.loadClass(name,resolve);
                    synchronized(getClassLoadingLock(name)){
                        var c=findLoadedClass(name);
                        if(c==null)c=findClass(name);
                        if(resolve)resolveClass(c);
                        return c;
                    }
                }
            }){
                try{
                    for(Channel channel:Channel.values()){
                        var p=HostCompatibility.verify(new PluginContext("test","test","host.spmod","unlisted",channel),loader);
                        new HostBindings(p,loader);
                        if(failure!=null)throw new AssertionError("Accepted "+variant);
                        if(!p.structural()||!Objects.equals(OUTER,p.layerPainter())||!p.painter().equals(ORIGINAL.painter()))
                            throw new AssertionError("Wrong structural binding "+variant);
                        if(!ORIGINAL.artwork().equals(p.artwork()))throw new AssertionError("Unchanged observer unavailable");
                    }
                }catch(IllegalStateException problem){
                    if(failure==null||!problem.getMessage().contains(failure)||!problem.getMessage().contains("HOST_REJECTED"))
                        throw new AssertionError("Unexpected rejection for "+variant,problem);
                }
            }
        }finally{Files.deleteIfExists(archive);}
    }
    public static void main(String[] args)throws Exception{
        if(ORIGINAL.structural())throw new AssertionError("Reference host did not use known path");
        verify("controller-only",null);
        verify("new-build",null);
        verify("missing-queue","setPlaybackQueue");
        verify("wrong-operation","play");
        verify("wrong-target","isFullyExpanded");
        verify("ambiguous-sheet","two sheet");
        verify("ambiguous-reader","ambiguous");
        verify("wrong-bitmap","getBitmap");
        if(ORIGINAL.layer()!=null){
            verify("ambiguous-layer","ambiguous");
            verify("wrong-layer","drawLayer");
            verify("broken-record","recording method");
        }
        System.out.println("PASS structural host: compatible controller and complete recompile on both channels; "
                +(ORIGINAL.layer()==null?6:9)+" broken or ambiguous contracts rejected");
    }
}
