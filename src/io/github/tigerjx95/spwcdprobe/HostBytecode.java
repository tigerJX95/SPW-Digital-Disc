package io.github.tigerjx95.spwcdprobe;

import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;
import net.bytebuddy.jar.asm.*;
import static net.bytebuddy.jar.asm.Opcodes.*;

/** Bounded read-only view of the handful of classes used for compatibility negotiation.
 * No candidate is instantiated. Calls, field references and lambda targets remain scoped
 * to the method that owns them. Nothing from this view is retained by the renderer. */
final class HostBytecode {
    static void require(boolean condition,String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    static <T> T one(Collection<T> source, Predicate<T> predicate, String role) {
        T result = null;
        for (var candidate : source) if (predicate.test(candidate)) {
            require(result == null, "ambiguous " + role);
            result = candidate;
        }
        require(result != null, "missing " + role);
        return result;
    }

    record Member(int flags,String owner,String name,String desc) {
        boolean has(int bits) { return (flags & bits) == bits; }
    }

    static final class Body extends MethodVisitor {
        final Member method;
        final List<Member> calls = new ArrayList<>();
        final List<Member> fields = new ArrayList<>();
        final List<Handle> targets = new ArrayList<>();
        final List<Integer> branches = new ArrayList<>();
        final List<Integer> returns = new ArrayList<>();

        Body(Member method) { super(ASM9); this.method = method; }

        @Override public void visitMethodInsn(int opcode,String owner,String name,String desc,boolean itf) {
            calls.add(new Member(opcode,owner,name,desc));
        }
        @Override public void visitFieldInsn(int opcode,String owner,String name,String desc) {
            fields.add(new Member(opcode,owner,name,desc));
        }
        @Override public void visitInvokeDynamicInsn(String name,String desc,Handle bootstrap,Object... args) {
            for (Object value:args) if (value instanceof Handle target) targets.add(target);
        }
        @Override public void visitJumpInsn(int opcode,Label label) { branches.add(opcode); }
        @Override public void visitInsn(int opcode) {
            if (opcode==ICONST_0 || opcode==ICONST_1 || opcode==IRETURN || opcode==IXOR) returns.add(opcode);
        }
        Member call(int opcode,String owner,String name,String desc) {
            var match = one(calls,c -> (owner==null || owner.equals(c.owner))
                    && (name==null || name.equals(c.name)) && desc.equals(c.desc),
                    method.owner+"."+method.name+" -> "+(owner==null?"":owner+".")+(name==null?desc:name));
            require(match.flags==opcode,"wrong call opcode in "+method.owner+"."+method.name);
            return match;
        }
        void ordered(Member... path) {
            int index = -1;
            for (var edge:path) {
                int next = calls.indexOf(edge);
                require(next>index, "broken call order in "+method.owner+"."+method.name);
                index = next;
            }
        }
        void field(int opcode,Member field) {
            one(fields,f -> f.flags==opcode && f.owner.equals(field.owner) && f.desc.equals(field.desc)
                    && f.name.equals(field.name),method.owner+"."+method.name+" -> "+field.name);
        }
    }

    final String name;
    final List<Member> fields = new ArrayList<>();
    final List<Body> bodies = new ArrayList<>();
    final ClassReader reader;

    HostBytecode(ClassReader reader) {
        this.reader = reader;
        name = reader.getClassName();
        reader.accept(new ClassVisitor(ASM9) {
            @Override public FieldVisitor visitField(int flags,String field,String desc,String sig,Object value) {
                fields.add(new Member(flags,name,field,desc));
                return null;
            }
            @Override public MethodVisitor visitMethod(int flags,String method,String desc,String sig,String[] exceptions) {
                var body = new Body(new Member(flags,name,method,desc));
                bodies.add(body);
                return body;
            }
        },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
    }

    static HostBytecode read(ClassLoader loader,String owner) throws IOException,ClassNotFoundException {
        String binary = owner.replace('/','.');
        byte[] bytes = HostCompatibility.bytes(binary,loader);
        var reader = new ClassReader(bytes);
        require(owner.equals(reader.getClassName()),"class name mismatch "+owner);
        // A child resource can shadow the class actually defined by the parent loader.
        // Never validate one copy and register hooks against another.
        Class<?> actual = Class.forName(binary,false,loader);
        if (actual.getClassLoader()!=loader)
            require(Arrays.equals(bytes,HostCompatibility.bytes(binary,actual.getClassLoader())),
                    "class resource differs from loaded owner "+binary);
        return new HostBytecode(reader);
    }

    Body method(String method,String desc,int required) {
        Body b = one(bodies,it -> (method==null || method.equals(it.method.name)) && desc.equals(it.method.desc),
                name+"."+(method==null?"":method)+desc);
        require(b.method.has(required) && (b.method.flags & (ACC_STATIC|ACC_ABSTRACT|ACC_NATIVE))==(required&ACC_STATIC),
                "invalid method access "+name+"."+b.method.name);
        return b;
    }
    Body factory(Member edge) {
        require(name.equals(edge.owner),"factory owner mismatch "+name);
        var body = method(null,edge.desc,ACC_PUBLIC|ACC_STATIC);
        require(body.method.name.equals(edge.name),"wrong target in "+name);
        return body;
    }
    Member field(String field,String desc,int required) {
        Member found = one(fields,it -> (field==null || field.equals(it.name)) && desc.equals(it.desc),name+"."+desc);
        require(found.has(required) && (found.flags & ACC_STATIC)==(required & ACC_STATIC),"invalid field access "+name+"."+found.name);
        return found;
    }
}
