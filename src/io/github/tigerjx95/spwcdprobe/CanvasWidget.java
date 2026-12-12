package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.Modifier;
import androidx.compose.foundation.layout.*;
import androidx.compose.foundation.ClickableKt;
import androidx.compose.ui.graphics.GraphicsLayerModifierKt;
import androidx.compose.ui.graphics.GraphicsLayerScope;
import androidx.compose.ui.input.pointer.PointerMoveFilter_desktopKt;
import androidx.compose.ui.layout.LayoutCoordinates;
import androidx.compose.ui.node.NodeCoordinator;
import androidx.compose.ui.unit.*;
import java.lang.reflect.Method;
import java.util.function.LongConsumer;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
/** Our sibling Canvas has real width/height and its own matching click rectangle. */
final class CanvasWidget {
 private static final Method SIZE,BOX,CLICK;
 static {
  try{
   SIZE=SizeKt.class.getMethod("requiredSize-VpY3zN4",Modifier.class,float.class,float.class);
   BOX=IntOffset.class.getMethod("box-impl",long.class);
   CLICK=ClickableKt.class.getMethod("clickable-O2vRcR0",Modifier.class,androidx.compose.foundation.interaction.MutableInteractionSource.class,androidx.compose.foundation.Indication.class,boolean.class,String.class,androidx.compose.ui.semantics.Role.class,Function0.class);
  }catch(Exception e){throw new ExceptionInInitializerError(e);}
 }
 static Modifier modifier(SelfDrawLayout plan,float density,Function0<Unit> click)throws Exception{
  return modifier(plan,density,click,layer->Unit.INSTANCE);
 }
 static Modifier modifier(SelfDrawLayout plan,float density,Function0<Unit> click,
     Function1<GraphicsLayerScope,Unit> layerTransform)throws Exception{
  // Keep hit testing inside the transformed recording layer.
  Modifier layer=surface(plan,density,layerTransform);
  return (Modifier)CLICK.invoke(null,layer,null,null,true,null,null,click);
 }
 static Modifier surface(SelfDrawLayout plan,float density,Function1<GraphicsLayerScope,Unit> layerTransform)throws Exception{
  return GraphicsLayerModifierKt.graphicsLayer(position(plan.left(),plan.top(),plan.width(),plan.height(),density),layerTransform);
 }
 static Modifier position(float x,float y,float width,float height,float density)throws Exception{
  Modifier offset=OffsetKt.absoluteOffset(Modifier.Companion,(Density d)->{
   try{return (IntOffset)BOX.invoke(null,((long)Math.round(x)<<32)|(Math.round(y)&0xffffffffL));}
   catch(Exception e){throw new IllegalStateException(e);}
  });
  return (Modifier)SIZE.invoke(null,offset,width/density,height/density);
 }
 static Modifier hover(Modifier modifier,LongConsumer move,Runnable leave){
  return hover(modifier,move,()->{},leave);
 }
 @SuppressWarnings("deprecation")
 static Modifier hover(Modifier modifier,LongConsumer move,Runnable enter,Runnable leave){
  // Hover is optional on a desktop host. Keep the existing clickable modifier on older clients.
  try{return PointerMoveFilter_desktopKt.pointerMoveFilter(modifier,
      point->{move.accept(point.getPackedValue());return false;},
      ()->{leave.run();return false;},()->{enter.run();return false;});}
  catch(LinkageError unavailable){return modifier;}
 }
 static boolean hasDrawingLayer(LayoutCoordinates coordinates){
  return coordinates instanceof NodeCoordinator coordinator&&coordinator.isAttached()
      &&ComposeHostBindings.hasInnerLayer(coordinator.getLayoutNode());
 }
 static boolean requestDraw(LayoutCoordinates coordinates){
  if(!(coordinates instanceof NodeCoordinator coordinator)||!coordinator.isAttached())return false;
  ComposeHostBindings.invalidateLayer(coordinator.getLayoutNode());
  return true;
 }
}
