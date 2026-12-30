package io.github.tigerjx95.spwcdprobe;
import com.xuncorp.spw.workshop.api.WorkshopApi;
import java.lang.reflect.*;
import java.util.function.Consumer;
/** Per-host read-only binding. PlaybackService's base class name is not stable. */
final class PlaybackStateReader {
 private Field service;
 private Method player,isPlaying;
 private boolean useWorkshop;
 private boolean readFailed,unsupported;
 static Method resolvePlaying(Class<?> playerType)throws NoSuchMethodException{
  Method match=null;
  for(Method method:playerType.getDeclaredMethods()){
   int flags=method.getModifiers();
   if(!Modifier.isPublic(flags)||!Modifier.isAbstract(flags)||method.isSynthetic()
     ||method.getReturnType()!=boolean.class||method.getParameterCount()!=0)continue;
   if(match!=null)throw new NoSuchMethodException("Ambiguous playback state getter: "+playerType.getName());
   match=method;
  }
  if(match==null)throw new NoSuchMethodException("Missing playback state getter: "+playerType.getName());
  return match;
 }
 private void verifyHost(){HostCompatibility.current().verifyPlayback(getClass().getClassLoader());}
 boolean prepare(Consumer<String> report){
  if(unsupported)return false;
  if(service!=null||useWorkshop)return true;
  try{
   // A structural mismatch is stable for this plugin class loader.
   unsupported=true;
   try{
    var method=WorkshopApi.Playback.class.getMethod("isPlaying");
    if(method.getReturnType()!=boolean.class||Modifier.isStatic(method.getModifiers())){
     throw new IllegalStateException("Unexpected Workshop playback state signature");
    }
    useWorkshop=true;
    unsupported=false;
    return true;
   }catch(NoSuchMethodException legacy){
    if(HostCompatibility.current().playback().isEmpty())throw legacy;
   }
   verifyHost();
   ClassLoader loader=getClass().getClassLoader();
   Field next=Class.forName("com.xuncorp.voxzen.service.PlaybackController",false,loader).getDeclaredField("service");next.setAccessible(true);
   if(!Modifier.isStatic(next.getModifiers()))throw new NoSuchFieldException("Playback service is not static");
   player=next.getType().getMethod("getPlayer");
   isPlaying=resolvePlaying(player.getReturnType());
   service=next;
   unsupported=false;
   return true;
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){
   report.accept("ROTATION_STATE_UNAVAILABLE stage=bind cause="+unavailable.getClass().getSimpleName());return false;
  }
 }
 boolean playing(Consumer<String> report){
  if(!prepare(report))return false;
  try{
   boolean playing;
   if(useWorkshop){
    // Since dev24 the public getter is part of the host contract. Do not
    // cache a player across plugin restarts or invoke Method on each tick.
    playing=WorkshopApi.playback().isPlaying();
   }else{
    Object host=service.get(null);
    if(host==null)return false;
    Object activePlayer=player.invoke(host);
    if(activePlayer==null)return false;
    playing=Boolean.TRUE.equals(isPlaying.invoke(activePlayer));
   }
   if(readFailed){readFailed=false;report.accept("ROTATION_STATE_RECOVERED stage=read");}
   return playing;
  }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){
   if(!readFailed){
    readFailed=true;
    Throwable cause=unavailable instanceof InvocationTargetException invocation&&invocation.getCause()!=null?invocation.getCause():unavailable;
    report.accept("ROTATION_STATE_UNAVAILABLE stage=read cause="+cause.getClass().getSimpleName());
   }
   return false;
  }
 }
}
