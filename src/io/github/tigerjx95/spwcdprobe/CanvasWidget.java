package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.GraphicsLayerScope;
import androidx.compose.ui.layout.LayoutCoordinates;
import androidx.compose.ui.node.NodeCoordinator;
import java.util.function.LongConsumer;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
/** Our sibling Canvas has real width/height and its own matching click rectangle. */
final class CanvasWidget {
 static Modifier modifier(SelfDrawLayout plan,float density,Function0<Unit> click){
  return modifier(plan,density,click,layer->Unit.INSTANCE);
 }
 static Modifier modifier(SelfDrawLayout plan,float density,Function0<Unit> click,
     Function1<GraphicsLayerScope,Unit> layerTransform){
  Modifier bounds=position(plan.left(),plan.top(),plan.width(),plan.height(),density);
  return DiscInput.discSurface(bounds,layerTransform,click);
 }
 static Modifier surface(SelfDrawLayout plan,float density,Function1<GraphicsLayerScope,Unit> layerTransform){
  return modifier(plan,density,null,layerTransform);
 }
 static Modifier position(float x,float y,float width,float height,float density){
  return DiscInput.position(x,y,width,height,density);
 }
 static Modifier hover(Modifier modifier,LongConsumer move,Runnable leave){
  return hover(modifier,move,null,leave);
 }
 static Modifier hover(Modifier modifier,LongConsumer move,Runnable enter,Runnable leave){
  // Hover is optional on a desktop host. Keep the existing clickable modifier on older clients.
  try{return DiscInput.observeHover(modifier,move,enter,leave);}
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
