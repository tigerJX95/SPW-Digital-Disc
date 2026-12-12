package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.Modifier;
import androidx.compose.ui.input.pointer.AwaitPointerEventScope;
import androidx.compose.ui.input.pointer.PointerEvent;
import androidx.compose.ui.input.pointer.PointerEventPass;
import androidx.compose.ui.input.pointer.PointerEventType;
import androidx.compose.ui.input.pointer.PointerEvent_skikoKt;
import androidx.compose.ui.input.pointer.PointerInputChange;
import androidx.compose.ui.input.pointer.SuspendingPointerInputFilter_skikoKt;
import java.lang.reflect.Method;
import java.util.function.UnaryOperator;
import kotlin.Unit;
import kotlin.jvm.functions.Function2;

/** Desktop pointer input, installed only while the space viewer is active. */
final class OrbitGestures {
 private static final OrbitGestures BINDINGS=resolve();
 private final Method listener,position,previous,delta,buttons,primary;
 private final int move,scroll;

 private OrbitGestures()throws ReflectiveOperationException{
  listener=SuspendingPointerInputFilter_skikoKt.class.getMethod("onPointerEvent-88W8MhQ",
      Modifier.class,int.class,PointerEventPass.class,Function2.class);
  position=PointerInputChange.class.getMethod("getPosition-F1C5BW0");
  previous=PointerInputChange.class.getMethod("getPreviousPosition-F1C5BW0");
  delta=PointerInputChange.class.getMethod("getScrollDelta-F1C5BW0");
  buttons=PointerEvent.class.getMethod("getButtons-ry648PA");
  primary=PointerEvent_skikoKt.class.getMethod("isPrimaryPressed-aHzCx-E",int.class);
  var companion=PointerEventType.Companion;
  move=(int)companion.getClass().getMethod("getMove-7fucELk").invoke(companion);
  scroll=(int)companion.getClass().getMethod("getScroll-7fucELk").invoke(companion);
 }
 private static OrbitGestures resolve(){
  try{return new OrbitGestures();}
  catch(ReflectiveOperationException|LinkageError unavailable){return null;}
 }
 static boolean available(){return BINDINGS!=null;}
 static Modifier attach(Modifier base,float side,java.util.function.Consumer<UnaryOperator<JewelCaseOrbit.Pose>> change)
     throws ReflectiveOperationException{
  if(BINDINGS==null)return base;
  return BINDINGS.install(base,side,change);
 }
 private Modifier install(Modifier base,float side,java.util.function.Consumer<UnaryOperator<JewelCaseOrbit.Pose>> update)
     throws ReflectiveOperationException{
  Function2<AwaitPointerEventScope,PointerEvent,Unit> drag=(scope,event)->{
   if(!primaryPressed(event))return Unit.INSTANCE;
   for(var pointer:event.getChanges()){
    if(pointer.isConsumed()||!pointer.getPressed()||!pointer.getPreviousPressed())continue;
    long now=offset(position,pointer),before=offset(previous,pointer);
    float dx=RootRenderer.x(now)-RootRenderer.x(before),dy=RootRenderer.y(now)-RootRenderer.y(before);
    if(dx==0&&dy==0)continue;
    update.accept(pose->pose.drag(dx,dy,side));
    pointer.consume();
    break;
   }
   return Unit.INSTANCE;
  };
  Function2<AwaitPointerEventScope,PointerEvent,Unit> wheel=(scope,event)->{
   for(var pointer:event.getChanges()){
    if(pointer.isConsumed())continue;
    float scrollY=RootRenderer.y(offset(delta,pointer));
    if(scrollY==0)continue;
    update.accept(pose->pose.wheel(scrollY));
    pointer.consume();
    break;
   }
   return Unit.INSTANCE;
  };
  Modifier draggable=(Modifier)listener.invoke(null,base,move,PointerEventPass.Main,drag);
  return (Modifier)listener.invoke(null,draggable,scroll,PointerEventPass.Main,wheel);
 }
 private boolean primaryPressed(PointerEvent event){
  try{return (boolean)primary.invoke(null,buttons.invoke(event));}
  catch(ReflectiveOperationException unavailable){return false;}
 }
 private static long offset(Method getter,PointerInputChange pointer){
  try{return (long)getter.invoke(pointer);}
  catch(ReflectiveOperationException unavailable){return 0L;}
 }
}
