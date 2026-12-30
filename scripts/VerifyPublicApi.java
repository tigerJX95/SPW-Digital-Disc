import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.lang.classfile.instruction.*;
import java.lang.reflect.AccessFlag;
import static java.lang.invoke.MethodHandleInfo.*;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Check the actual call sites without initializing host classes. JDK 25 build tool only. */
public final class VerifyPublicApi {
 private static final String UI="com/moriafly/salt/ui/", API="com/xuncorp/spw/workshop/api/";
 private static final List<String> GRAPHICS=List.of("androidx/compose/","org/jetbrains/skia/","org/jetbrains/skiko/");
 private static boolean external(String name){
  return name.startsWith(UI)||name.startsWith(API)||GRAPHICS.stream().anyMatch(name::startsWith);
 }
 private record Use(String owner,String name,String descriptor,boolean field,boolean isStatic,boolean itf){}
 private final Set<Use> uses=new LinkedHashSet<>();
 private final ClassFile reader=ClassFile.of();

 private void add(MemberRefEntry ref,boolean stat){
  String owner=ref.owner().asInternalName();
  if(!external(owner))return;
  uses.add(new Use(owner,ref.name().stringValue(),ref.type().stringValue(),ref instanceof FieldRefEntry,
      stat,ref instanceof InterfaceMethodRefEntry));
 }
 private void scan(Path root)throws IOException{
  try(var files=Files.walk(root)){
   for(var path:files.filter(p->p.toString().endsWith(".class")).toList()){
    ClassModel type=reader.parse(path);
    String name=type.thisClass().asInternalName();
    if(external(name))throw new IllegalStateException("Bundled host class "+name);
    for(var method:type.methods())method.code().ifPresent(code->{
     for(var op:code){
      if(op instanceof InvokeInstruction call)add(call.method(),call.opcode()==Opcode.INVOKESTATIC);
      if(op instanceof FieldInstruction access)add(access.field(),access.opcode()==Opcode.GETSTATIC||access.opcode()==Opcode.PUTSTATIC);
     }
    });
    // Method references used by javac in lambdas are not invoke instructions.
    for(var entry:type.constantPool())if(entry instanceof MethodHandleEntry handle)
     add(handle.reference(),switch(handle.kind()){
      case REF_getStatic,REF_putStatic,REF_invokeStatic->true;
      default->false;
     });
   }
  }
 }
 private static boolean matches(Use use,ClassModel owner){
  if(!owner.thisClass().asInternalName().equals(use.owner)||!owner.flags().has(AccessFlag.PUBLIC))return false;
  if(!use.field&&use.itf!=owner.flags().has(AccessFlag.INTERFACE))return false;
  if(use.field)return owner.fields().stream().anyMatch(f->f.fieldName().equalsString(use.name)
      &&f.fieldType().equalsString(use.descriptor)&&accessible(f.flags(),use));
  return owner.methods().stream().anyMatch(m->m.methodName().equalsString(use.name)
      &&m.methodType().equalsString(use.descriptor)&&accessible(m.flags(),use));
 }
 private static boolean accessible(AccessFlags flags,Use use){
  return flags.has(AccessFlag.PUBLIC)&&flags.has(AccessFlag.STATIC)==use.isStatic;
 }
 private void check(String file,String namespace,String target)throws IOException{
  var types=new HashMap<String,ClassModel>();
  int count=0;
  try(var archive=new ZipFile(file)){
   for(Use use:uses){
    if(!use.owner.startsWith(namespace))continue;
    var model=types.get(use.owner);
    if(model==null){
     var entry=archive.getEntry(use.owner+".class");
     if(entry==null)throw new IllegalStateException(target+" missing class "+use.owner);
     try(var stream=archive.getInputStream(entry)){model=reader.parse(stream.readAllBytes());}
     types.put(use.owner,model);
    }
    if(!matches(use,model))throw new IllegalStateException(target+" incompatible member "+use);
    count++;
   }
  }
  if(count==0)throw new IllegalStateException("No compiled calls for "+target);
  System.out.println("PASS "+target+" / "+count+" unique references on "+types.size()+" owners");
 }
 // Resolve the exact descriptors against only the supplied archive and the JDK.
 // The JVM resolves inherited members and checks public access and dispatch kind.
 private void checkGraphics(String file)throws IOException{
  try(var loader=new URLClassLoader(new URL[]{Path.of(file).toUri().toURL()},ClassLoader.getPlatformClassLoader())){
   var lookup=MethodHandles.publicLookup();
   int total=0;
   for(String prefix:GRAPHICS){
    int count=0;
    for(var u:uses){
     if(!u.owner.startsWith(prefix))continue;
     try{
      var owner=Class.forName(u.owner.replace('/','.'),false,loader);
      if(u.field){
       var type=MethodType.fromMethodDescriptorString("()"+u.descriptor,loader).returnType();
       if(u.isStatic)lookup.findStaticGetter(owner,u.name,type);
       else lookup.findGetter(owner,u.name,type);
      }else{
       if(owner.isInterface()!=u.itf)throw new IncompatibleClassChangeError("owner kind changed");
       var type=MethodType.fromMethodDescriptorString(u.descriptor,loader);
       if(u.name.equals("<init>"))lookup.findConstructor(owner,type);
       else if(u.isStatic)lookup.findStatic(owner,u.name,type);
       else lookup.findVirtual(owner,u.name,type);
      }
      count++;
     }catch(ReflectiveOperationException|LinkageError|RuntimeException e){
      throw new IllegalStateException("Host graphics member incompatible: "+u,e);
     }
    }
    if(count==0)throw new IllegalStateException("No compiled calls for "+prefix);
    System.out.println("PASS "+prefix+" / "+count+" unique references");
    total+=count;
   }
   System.out.println("PASS graphics ABI / "+total+" unique references");
  }
 }
 public static void main(String[] args)throws IOException{
  if(args.length!=5&&args.length!=6)throw new IllegalArgumentException("host javaDir kotlinDir saltVersion workshopVersion [apiJar]");
  var verifier=new VerifyPublicApi();
  verifier.scan(Path.of(args[1]));
  verifier.scan(Path.of(args[2]));
  verifier.check(args[0],UI,"Host SaltUI target "+args[3]);
  verifier.check(args[0],API,"Host Workshop target "+args[4]);
  verifier.checkGraphics(args[0]);
  if(args.length==6)verifier.check(args[5],API,"Standalone Workshop target "+args[4]);
 }
}
