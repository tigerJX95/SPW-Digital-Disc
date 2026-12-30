package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.snapshots.Snapshot;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import javax.swing.SwingUtilities;

/** Optional public, read-only binding. This is a preference, not a GPU
 * activity indicator. Never subscribe the cover drawing node to it. */
final class CaseFlowLight {
 static final CaseFlowLight NONE=new CaseFlowLight(null,null);
 private final Field instance;
 private final Method getter;
 private CaseFlowLight(Field instance,Method getter){this.instance=instance;this.getter=getter;}
 static CaseFlowLight bind(ClassLoader loader){
  try{return bind(Class.forName("com.xuncorp.voxzen.util.AppConfig",false,loader));}
  catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){return NONE;}
 }
 static CaseFlowLight bind(Class<?> type){
  try{
   Field singleton=type.getField("INSTANCE");
   Method flag=type.getMethod("getDynamicFlowingLight");
   if(singleton.getType()!=type||!Modifier.isStatic(singleton.getModifiers())||
       !Modifier.isFinal(singleton.getModifiers())||flag.getReturnType()!=boolean.class||
       Modifier.isStatic(flag.getModifiers()))return NONE;
   return new CaseFlowLight(singleton,flag);
  }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){return NONE;}
 }
 String setting(){
  if(getter==null||!SwingUtilities.isEventDispatchThread())return "UNKNOWN";
  try{return Snapshot.Companion.withoutReadObservation(this::read);}
  catch(RuntimeException|LinkageError unavailable){return "UNKNOWN";}
 }
 private String read(){
  try{return Boolean.TRUE.equals(getter.invoke(instance.get(null)))?"ON":"OFF";}
  catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return "UNKNOWN";}
 }
}
