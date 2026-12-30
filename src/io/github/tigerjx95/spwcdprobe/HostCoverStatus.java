package io.github.tigerjx95.spwcdprobe;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import com.xuncorp.spw.workshop.api.hook.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Supplier;
import net.bytebuddy.jar.asm.*;
/** Observes the host's final artwork publication, after its current-track check. */
final class HostCoverStatus {
 private final String taskName;
 private final Map<Object,CoverAvailability.Ticket> tickets=Collections.synchronizedMap(new WeakHashMap<>());
 private final CoverAvailability state;
 private final Supplier<String> current;
 private final Field media,owner,label,bitmap,service,tierChange;
 private final Method path,refresh;
 HostCoverStatus(CoverAvailability state,Supplier<String> current)throws Exception{
  this.state=state;this.current=current;
  ClassLoader loader=getClass().getClassLoader();
  var profile=HostCompatibility.current();
  profile.verifyArtwork(loader);
  taskName=profile.artwork().task().name();
  Class<?> task=Class.forName(taskName,false,loader);
  tierChange=profile.artwork().tiered()?field(task,"$isTierChange"):null;
  media=field(task,"$mediaItem");owner=field(task,"this$0");label=field(task,"label");
  path=resolveArtworkPath(loader,task,media.getType());
  bitmap=field(owner.getType(),"imageBitmapOwner");refresh=owner.getType().getMethod("refreshCurrentCover");
  service=field(Class.forName("com.xuncorp.voxzen.service.PlaybackController",false,loader),"service");
 }
 private static Method resolveArtworkPath(ClassLoader loader,Class<?> task,Class<?> item)throws Exception{
  String itemName=net.bytebuddy.jar.asm.Type.getInternalName(item);
  var calls=new LinkedHashSet<String>();
  var imagePaths=new LinkedHashSet<String>();
  try(var in=loader.getResourceAsStream(task.getName().replace('.','/')+".class")){
   if(in==null)throw new IllegalStateException("Missing artwork task class");
   new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int access,String name,String desc,String signature,String[] exceptions){
     if(!name.equals("invokeSuspend")||!desc.equals("(Ljava/lang/Object;)Ljava/lang/Object;"))return null;
     return new MethodVisitor(Opcodes.ASM9){
      private String mediaGetter;
      @Override public void visitMethodInsn(int opcode,String owner,String name,String desc,boolean itf){
       if(opcode==Opcodes.INVOKEVIRTUAL&&!itf&&owner.equals(itemName)&&desc.equals("()Ljava/lang/String;")){
        calls.add(name);
        mediaGetter=name;
       }else{
        if(mediaGetter!=null&&opcode==Opcodes.INVOKEVIRTUAL&&owner.equals("com/xuncorp/voxzen/tag/TagParser")
           &&name.startsWith("readImage-")&&desc.equals("(Ljava/lang/String;II)Ljava/lang/Object;")){
         imagePaths.add(mediaGetter);
        }
        mediaGetter=null;
       }
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  // Newer tasks use a separate ID for streams and a file path for the tag reader.
  var candidates=calls.size()==1?calls:imagePaths;
  if(candidates.size()!=1)throw new IllegalStateException("Expected one artwork path getter, found "+candidates.size());
  Method method=item.getDeclaredMethod(candidates.getFirst());
  int flags=method.getModifiers();
  if(!Modifier.isPublic(flags)||Modifier.isStatic(flags)||method.getReturnType()!=String.class)
   throw new IllegalStateException("Invalid artwork path getter signature");
  return method;
 }
 HookHandle install(){
  return WorkshopApi.hookRegistrar().hookMethod(taskName,"invokeSuspend",List.of("java.lang.Object"),new MethodHook(50){
   @Override public void before(MethodHookParam call){
    try{Object task=call.getThisObject();
     // Alpha can return Unit without publishing anything on a size-tier change.
     // Keep the current track's readiness while the host resizes its own painter.
     if(tierChange!=null&&tierChange.getBoolean(task))return;
     if(label.getInt(task)==0){Object item=media.get(task);
     CoverAvailability.Ticket ticket=state.begin(item==null?null:(String)path.invoke(item),current.get(),System.nanoTime());
     if(ticket!=null)tickets.put(task,ticket);
    }}catch(ReflectiveOperationException|RuntimeException ignored){}
   }
   @Override public void after(MethodHookParam call){
    Object task=call.getThisObject();
    if(call.getThrowable()!=null){tickets.remove(task);return;}
    // A suspended coroutine has not produced a result, even if it took seconds.
    if(call.getResult()!=kotlin.Unit.INSTANCE)return;
    CoverAvailability.Ticket ticket=tickets.remove(task);
    if(ticket==null)return;
    try{state.complete(ticket,current.get(),bitmap.get(owner.get(task))==null);}
    catch(ReflectiveOperationException|RuntimeException ignored){}
   }
  });
 }
 void refreshCurrent()throws Exception{Object value=service.get(null);if(value!=null)refresh.invoke(value);}
 java.awt.image.BufferedImage labelPreview(String song)throws ReflectiveOperationException{
  return readPublished(song,DiscImage::labelPreview);
 }
 Integer dominant(String song)throws ReflectiveOperationException{
  return readPublished(song,DiscImage::dominant);
 }
 private <T> T readPublished(String song,java.util.function.Function<org.jetbrains.skia.Bitmap,T> read)
     throws ReflectiveOperationException{
  if(!state.available(song)||!Objects.equals(song,current.get()))return null;
  Object playback=service.get(null);
  if(playback==null)return null;
  if(!(bitmap.get(playback) instanceof com.xuncorp.voxzen.image.RefCountedImageBitmap cover))return null;
  try(var reference=cover.acquire()){
   var preview=read.apply(androidx.compose.ui.graphics.SkiaImageAsset_skikoKt.asSkiaBitmap(reference.getBitmap()));
   return state.available(song)&&Objects.equals(song,current.get())&&bitmap.get(playback)==cover?preview:null;
  }
 }
 private static Field field(Class<?> type,String name)throws Exception{Field value=type.getDeclaredField(name);value.setAccessible(true);return value;}
}
