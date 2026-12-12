package io.github.tigerjx95.spwcdprobe;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CancellationException;
import kotlin.ResultKt;
import kotlin.coroutines.*;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlin.jvm.functions.Function5;
import kotlinx.coroutines.*;
import kotlinx.coroutines.flow.*;
import net.bytebuddy.jar.asm.*;

/** Read the same catalog, sort preference and grouping that the native Songs screen uses. */
final class HostSongsOrder {
 private final Method repository, tracks;
 private final Field defaultSort;
 private final Constructor<?> filter;
 private final List<Field> inputs;
 private final Method sortRows;
 private final Field trackId;
 private final Class<?> settings;
 private final ClassValue<Field> lists=new ClassValue<>(){
  @Override protected Field computeValue(Class<?> type){
   var fields=Arrays.stream(type.getDeclaredFields()).filter(f->!Modifier.isStatic(f.getModifiers())&&f.getType()==List.class).toList();
   if(fields.size()!=1||!fields.getFirst().trySetAccessible())throw new IllegalArgumentException("song groups");
   return fields.getFirst();
  }
 };
 HostSongsOrder(ClassLoader loader,String model)throws ReflectiveOperationException,java.io.IOException{
  if(model==null)throw new ClassNotFoundException("Songs screen");
  String[] repo=new String[2],flow=new String[2],sort=new String[2],lambda=new String[1];
  try(var in=loader.getResourceAsStream(model.replace('.','/')+".class")){
   if(in==null)throw new ClassNotFoundException(model);
   new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
    public MethodVisitor visitMethod(int a,String name,String d,String sig,String[] e){
     if(!name.equals("<init>")||!d.equals("()V"))return null;
     return new MethodVisitor(Opcodes.ASM9){
      String lastOwner,lastName,lastReturn;
      boolean sortKey;
      public void visitLdcInsn(Object value){sortKey="track_screen_sort".equals(value);}
      public void visitFieldInsn(int op,String o,String n,String desc){
       if(sortKey&&op==Opcodes.GETSTATIC){sort[0]=o;sort[1]=n;sortKey=false;}
      }
      public void visitMethodInsn(int op,String o,String n,String desc,boolean itf){
       if(op==Opcodes.INVOKEVIRTUAL&&desc.equals("()Lkotlinx/coroutines/flow/Flow;")&&o.equals(lastReturn)){
        repo[0]=lastOwner;repo[1]=lastName;flow[0]=o;flow[1]=n;
       }
       if(op==Opcodes.INVOKESPECIAL&&n.equals("<init>")&&desc.equals("(Lkotlin/coroutines/Continuation;)V"))lambda[0]=o;
       if(op==Opcodes.INVOKESTATIC&&desc.startsWith("()L")){
        lastOwner=o;lastName=n;lastReturn=net.bytebuddy.jar.asm.Type.getReturnType(desc).getInternalName();
       }else if(!desc.equals("()Lkotlinx/coroutines/flow/Flow;")){lastReturn=null;}
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  if(repo[0]==null||sort[0]==null||lambda[0]==null)throw new NoSuchMethodException(model);
  Class<?> receiver=Class.forName(flow[0].replace('/','.'),false,loader);
  repository=Class.forName(repo[0].replace('/','.'),false,loader).getDeclaredMethod(repo[1]);
  tracks=receiver.getDeclaredMethod(flow[1]);
  defaultSort=Class.forName(sort[0].replace('/','.'),false,loader).getField(sort[1]);
  filter=Class.forName(lambda[0].replace('/','.'),false,loader).getDeclaredConstructor(Continuation.class);
  trackId=Class.forName("com.xuncorp.voxzen.data.entity.Track",false,loader).getDeclaredField("id");
  settings=Class.forName("com.xuncorp.voxzen.util.Spkv",false,loader);
  if(!Modifier.isStatic(repository.getModifiers())||repository.getReturnType()!=receiver||tracks.getReturnType()!=Flow.class
      ||!defaultSort.getType().isEnum()||!Function5.class.isAssignableFrom(filter.getDeclaringClass())
      ||!filter.trySetAccessible()||trackId.getType()!=String.class||!trackId.trySetAccessible())
   throw new NoSuchMethodException("Songs order bindings");
  Class<?> worker=filter.getDeclaringClass();
  sortRows=worker.getDeclaredMethod("invokeSuspend",Object.class);
  if(!sortRows.trySetAccessible())throw new IllegalAccessException(worker.getName());
  // The Songs/CUE UI observes the Function5 invocation to publish new screen state.
  // Evaluate its native sort body on a private, unobserved filter instance.
  var names=new ArrayList<String>();
  var casts=new ArrayList<String>();
  try(var in=loader.getResourceAsStream(lambda[0]+".class")){
   if(in==null)throw new ClassNotFoundException(lambda[0]);
   new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
    public MethodVisitor visitMethod(int a,String n,String d,String sig,String[] ex){
     if(!n.equals("invokeSuspend")||!d.equals("(Ljava/lang/Object;)Ljava/lang/Object;"))return null;
     return new MethodVisitor(Opcodes.ASM9){
      boolean setup=true;
      public void visitFieldInsn(int op,String o,String n,String desc){if(setup&&op==Opcodes.GETFIELD&&o.equals(lambda[0]))names.add(n);}
      public void visitTypeInsn(int op,String t){if(setup&&op==Opcodes.CHECKCAST)casts.add(t);}
      public void visitMethodInsn(int op,String o,String n,String d,boolean itf){setup=false;}
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  if(names.size()!=4||!casts.contains("java/util/List")||!casts.contains("java/lang/String"))throw new NoSuchFieldException("Songs input layout");
  var fields=new ArrayList<Field>();
  for(String n:names){var field=worker.getDeclaredField(n);if(!field.trySetAccessible())throw new IllegalAccessException(n);fields.add(field);}
  if(fields.get(0).getType()!=Object.class||fields.get(1).getType()!=defaultSort.getType()
      ||fields.get(2).getType()!=boolean.class||fields.get(3).getType()!=Object.class)throw new NoSuchFieldException("Songs input types");
  inputs=List.copyOf(fields);
 }
 @SuppressWarnings({"rawtypes","unchecked"})
 List<String> read()throws Exception{
  var completion=new CompletableFuture<Object>();
  CompletableJob job=JobKt.Job((Job)null);
  Continuation<Object> next=new Continuation<>(){
   public CoroutineContext getContext(){return Dispatchers.getIO().plus(job);}
   public void resumeWith(Object r){
    try{ResultKt.throwOnFailure(r);completion.complete(r);}catch(Throwable e){completion.completeExceptionally(e);}
   }
  };
  try{
   var catalog=(Flow<?>)tracks.invoke(repository.invoke(null));
   Object all=FlowKt.first(catalog,next);
   if(all==IntrinsicsKt.getCOROUTINE_SUSPENDED())all=completion.get(5,TimeUnit.SECONDS);
   var fallback=(Enum<?>)defaultSort.get(null);
   Object config=settings.getField("INSTANCE").get(null);
   int ordinal=(int)settings.getMethod("decodeInt",String.class,int.class).invoke(config,"track_screen_sort",fallback.ordinal());
   boolean descending=(boolean)settings.getMethod("decodeBoolean",String.class,boolean.class).invoke(config,"track_screen_sort_descending",false);
   var options=fallback.getDeclaringClass().getEnumConstants();
   var sort=ordinal>=0&&ordinal<options.length?options[ordinal]:fallback;
   return project((List<?>)all,sort,descending);
  }finally{job.cancel((CancellationException)null);}
 }
 @SuppressWarnings({"unchecked","rawtypes"})
 List<String> project(List<?> all,Enum<?> sort,boolean descending)throws ReflectiveOperationException{
   Object block=filter.newInstance((Object)null);
   inputs.get(0).set(block,all);inputs.get(1).set(block,sort);
   inputs.get(2).setBoolean(block,descending);inputs.get(3).set(block,"");
   Object state=sortRows.invoke(block,kotlin.Unit.INSTANCE);
   var ids=new ArrayList<String>();
   for(Object group:(List<?>)lists.get(state.getClass()).get(state))
    for(Object track:(List<?>)lists.get(group.getClass()).get(group))ids.add((String)trackId.get(track));
   return List.copyOf(ids);
 }
 private static final class Holder {
  static final HostSongsOrder ORDER=resolve();
  static HostSongsOrder resolve(){
   try{var loader=HostSongsOrder.class.getClassLoader();return new HostSongsOrder(loader,HostClassDiscovery.current(loader).songs());}
   catch(Exception|LinkageError e){return null;}
  }
 }
 static List<String> current(){
  try{return Holder.ORDER==null?List.of():Holder.ORDER.read();}
  catch(Exception|LinkageError e){return List.of();}
 }
}
