package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.graphics.Canvas;
import androidx.compose.ui.graphics.Paint;
import androidx.compose.ui.graphics.drawscope.ContentDrawScope;
import io.github.tigerjx95.spwcdprobe.SheetStateBinding.ArtworkStage;

/** Isolate the host's lyrics-page cover subtree, including its own mirror.
 *  Never replace the host painter or keep an image of the previous song. */
final class PrimaryArtworkLayer {
 private Paint paint;
 private Rect bounds;
 private long measured;
 private String backend;
 private boolean firstDraw,pending,inspectLayer;
 private ArtworkStage stage=ArtworkStage.HIDDEN;
 @FunctionalInterface interface Probe { String read(java.awt.Frame window,boolean inspectLayer); }
 private final Probe probe;
 PrimaryArtworkLayer(){this(CaseFrameRequest::probeBackend);}
 PrimaryArtworkLayer(Probe probe){this.probe=probe;}

 void reset(){backend=null;firstDraw=pending=inspectLayer=false;stage=ArtworkStage.HIDDEN;}
 boolean prepare(ArtworkStage next,java.awt.Frame window){
  if(next==ArtworkStage.HIDDEN){reset();return false;}
  if(next==stage){rearm();return false;}
  stage=next;
  if(backend==null||pending)select(probe.read(window,true));
  firstDraw=true;
  return true;
 }
 String backend(){return backend;}
 void select(String api){
  backend=api;firstDraw=true;
  pending=switch(api){
   case "NO_WINDOW","NOT_EDT","HIDDEN","NO_LAYER","UNAVAILABLE","UNKNOWN" -> true;
   default -> false;
  };
  inspectLayer=pending;
 }
 boolean firstDraw(){return firstDraw;}
 boolean needsModifier(){return pending||bypassPainter();}
 void rearm(){if(pending)inspectLayer=true;}

 // A hidden window is different from a collapsed sheet. Keeping the draw
 // callback installed lets the first visible draw resolve its own route,
 // even if Compose reuses the settled sheet without another composition.
 String resolveForDraw(java.awt.Frame window){
  if(!pending)return null;
  String api=probe.read(window,inspectLayer);
  if(api==null)return null;
  String previous=backend;
  boolean changed=!api.equals(previous);
  if(changed)select(api);
  // While hidden, the probe stops before the tree walk. On a visible window
  // allow one follow-up for a newly attaching layer. A repeated miss waits
  // for layout, composition or a visibility edge. Never request a frame.
  inspectLayer=pending&&(changed||"HIDDEN".equals(api)||"NO_WINDOW".equals(api)||"NOT_EDT".equals(api));
  return changed?previous:null;
 }

 boolean bypassPainter(){return "OPENGL".equals(backend);}
 private Canvas begin(ContentDrawScope scope){
  long size;
  try{size=RootRenderer.drawSize(scope);}
  catch(ReflectiveOperationException unavailable){return null;}
  if(bounds==null||size!=measured){
   float w=RootRenderer.x(size),h=RootRenderer.y(size);
   if(!(w>0&&h>0)||!Float.isFinite(w)||!Float.isFinite(h))return null;
   // The native mirror can extend half a sleeve below the layout. Leave
   // space for the shadow and hover tilt without adding a clip or relayout.
   float pad=Math.min(w,h)*.12f+2f;
   bounds=new Rect(-pad,-pad,w+pad,h*1.5f+pad);
   measured=size;
  }
  if(paint==null)paint=ComposeHostBindings.paint();
  Canvas canvas=scope.getDrawContext().getCanvas();
  canvas.saveLayer(bounds,paint);
  return canvas;
 }

 boolean draw(ContentDrawScope scope,ThreadLocal<Boolean> rawSource){
  firstDraw=false;
  if(!bypassPainter()){scope.drawContent();return false;}
  // Two overlapping native pages can share a Painter. During this draw
  // the secondary hook must neither capture nor suppress a primary Image.
  // Source observation stays live via the native layout nodes.
  Boolean previous=rawSource.get();
  Canvas layer=begin(scope);
  try{
   rawSource.set(true);
   scope.drawContent();
  }finally{
   if(previous==null)rawSource.remove();else rawSource.set(previous);
   if(layer!=null)layer.restore();
  }
  return layer!=null;
 }
}
