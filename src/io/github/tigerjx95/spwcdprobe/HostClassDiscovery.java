package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import net.bytebuddy.jar.asm.*;
import java.io.IOException;
import java.net.JarURLConnection;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

/** Reads class metadata without loading candidate classes. */
final class HostClassDiscovery {
    private static final List<String> MARKERS = List.of(
            "FullScreenCover", "FloatPlaybackCover", "LocalPlayerSheetState");

    record Targets(String owner, String caller, String local, String painter, String songs,
                   String playbackReader, boolean knownShader) {
        Targets(String owner,String caller,String local,String painter){this(owner,caller,local,painter,null,null,true);}
    }
    private static final byte[] SONG_SORT = "track_screen_sort_descending".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] REFERENCE = "rememberImageBitmapReference".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static boolean contains(byte[] bytes,byte[] key) {
        for(int i=0;i<=bytes.length-key.length;i++)
            if(bytes[i]==key[0] && Arrays.equals(bytes,i,i+key.length,key,0,key.length)) return true;
        return false;
    }

    private static final ClassValue<Targets> TARGETS = new ClassValue<>() {
        @Override protected Targets computeValue(Class<?> anchor) {
            try {
                return discover(archiveOf(anchor));
            } catch (Exception error) {
                throw new IllegalStateException("Host class discovery failed", error);
            }
        }
    };

    static Targets current() { return current(PlayerSheetState.class.getClassLoader()); }

    static Targets current(ClassLoader loader) {
        try {
            return TARGETS.get(Class.forName(PlayerSheetState.class.getName(), false, loader));
        } catch (ClassNotFoundException error) {
            throw new IllegalStateException("Host sheet class unavailable", error);
        }
    }

    private static Path archiveOf(Class<?> anchor) throws Exception {
        var resource = anchor.getResource(anchor.getSimpleName() + ".class");
        if (resource != null && resource.openConnection() instanceof JarURLConnection jar) {
            return Path.of(jar.getJarFileURL().toURI());
        }
        var source = anchor.getProtectionDomain().getCodeSource();
        if (source == null) throw new IOException("Host archive location unavailable");
        return Path.of(source.getLocation().toURI());
    }

    static Targets discover(Path archive) throws IOException {
        var candidates = new HashMap<String, String>();
        ClassReader painter = null;
        String songs = null, playbackReader = null;
        long scannedBytes = 0;
        try (var zip = new ZipFile(archive.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String path = entry.getName();
                if (!path.endsWith(".class") || path.contains("$")
                        || !(path.startsWith("androidx/compose/ui/") || path.startsWith("com/xuncorp/voxzen/ui/"))) continue;
                if (entry.getSize() > 1024 * 1024) throw new IOException("Oversized class: " + path);
                byte[] bytes;
                try (var in = zip.getInputStream(entry)) {
                    bytes = in.readNBytes(1024 * 1024 + 1);
                }
                if (bytes.length > 1024 * 1024) throw new IOException("Oversized class: " + path);
                scannedBytes += bytes.length;
                if (scannedBytes > 128L * 1024 * 1024) throw new IOException("Host discovery scan limit exceeded");
                var reader = new ClassReader(bytes);
                if(contains(bytes,SONG_SORT)) songs=reader.getClassName().replace('/', '.');
                if(contains(bytes,REFERENCE) && HostContract.isPlaybackReader(reader)){
                    if(!path.equals(reader.getClassName()+".class"))throw new IOException("Playback reader path mismatch");
                    if(playbackReader!=null)throw new IOException("Ambiguous playback bitmap reader");
                    playbackReader=reader.getClassName().replace('/','.');
                }
                if (CoverPainterIdentity.candidate(reader)) {
                    if (!path.equals(reader.getClassName() + ".class")) {
                        throw new IOException("Painter name differs from archive entry: " + path);
                    }
                    if (painter != null) throw new IOException("Ambiguous cover painter structure");
                    painter = reader;
                }
                for (String marker : metadataMarkers(reader)) {
                    if (!path.equals(reader.getClassName() + ".class")) {
                        throw new IOException("Metadata candidate name differs from archive entry: " + path);
                    }
                    String existing = candidates.putIfAbsent(marker, reader.getClassName().replace('/', '.'));
                    if (existing != null) throw new IOException("Ambiguous Kotlin Metadata marker: " + marker);
                }
            }
        }
        for (String marker : MARKERS) {
            if (!candidates.containsKey(marker)) throw new IOException("Missing Kotlin Metadata marker: " + marker);
        }
        if (painter == null) throw new IOException("Missing cover painter structure");
        boolean knownShader=CoverPainterIdentity.verified(painter);
        if(!knownShader)HostContract.checkShader(painter);
        return new Targets(candidates.get(MARKERS.get(0)), candidates.get(MARKERS.get(1)),
                candidates.get(MARKERS.get(2)), painter.getClassName().replace('/', '.'),songs,playbackReader,knownShader);
    }

    private static Set<String> metadataMarkers(ClassReader reader) {
        var markers = new HashSet<String>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!descriptor.equals("Lkotlin/Metadata;")) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override public AnnotationVisitor visitArray(String name) {
                        if (!name.equals("d2")) return null;
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override public void visit(String key, Object value) {
                                if (MARKERS.contains(value)) markers.add((String) value);
                            }
                        };
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return markers;
    }

    static void verifyCall(ClassLoader loader, String caller, java.lang.reflect.Method cover) throws IOException {
        String owner = Type.getInternalName(cover.getDeclaringClass());
        String descriptor = Type.getMethodDescriptor(cover);
        int[] matches = {0};
        boolean[] invalidCall = {false};
        String callerName = caller.replace('.', '/');
        try (var in = loader.getResourceAsStream(callerName + ".class")) {
            if (in == null) throw new IOException("Missing Hook caller: " + caller);
            var reader = new ClassReader(in) {
                int offset;
                @Override protected void readBytecodeInstructionOffset(int offset) {
                    this.offset = offset;
                }
            };
            if (!callerName.equals(reader.getClassName())) {
                throw new IOException("Hook caller name differs from class resource: " + caller);
            }
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    int required = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
                    boolean expectedCaller = (access & required) == required
                            && desc.equals("(ZZLandroidx/compose/runtime/Composer;II)V");
                    return new MethodVisitor(Opcodes.ASM9) {
                        // The plugin passes the original arguments explicitly. Reject a call
                        // that asks Compose to replace any of them with a default value.
                        int zeroOffset = -2;
                        @Override public void visitInsn(int opcode) {
                            if (opcode == Opcodes.ICONST_0) zeroOffset = reader.offset;
                        }
                        @Override public void visitMethodInsn(int opcode, String target, String method, String desc, boolean itf) {
                            if (owner.equals(target) && cover.getName().equals(method) && descriptor.equals(desc)) {
                                matches[0]++;
                                if (!expectedCaller || opcode != Opcodes.INVOKESTATIC || itf
                                        || zeroOffset + 1 != reader.offset) invalidCall[0] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        if (matches[0] != 1 || invalidCall[0]) {
            throw new IOException("Expected one static cover call in " + caller + ", found " + matches[0]
                    + (invalidCall[0] ? " (invalid invocation)" : ""));
        }
    }
}
