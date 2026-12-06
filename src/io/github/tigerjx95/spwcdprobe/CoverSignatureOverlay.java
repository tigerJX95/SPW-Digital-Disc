package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.geometry.Rect;
import androidx.compose.ui.graphics.Brush;
import androidx.compose.ui.graphics.Canvas;
import androidx.compose.ui.graphics.Color;
import androidx.compose.ui.graphics.ColorFilter;
import androidx.compose.ui.graphics.ColorKt;
import androidx.compose.ui.graphics.Paint;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.drawscope.DrawStyle;
import androidx.compose.ui.graphics.drawscope.Fill;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;

/** Owns the texture drawn inside the sleeve's existing Canvas transform. */
final class CoverSignatureOverlay {
 private CoverSignature.Artwork art;
 private DiscImage cover;
 private CoverWhiteBorders.Bounds crop;
 private float aspect;
 private DiscImage texture;
 private CoverSignature.Edge edge;
 private CoverSignatureFade.Sample lastPainted;
 private CoverSignatureFade.Sample returnFrom;
 private long returnStarted;

 private Mask mask;
 private boolean maskUnavailable;

 boolean directional(){return art!=null&&art.direction()!=null;}

 boolean beginReturn(DiscImage source,long now) {
  returnFrom=cover==source?lastPainted:null;
  returnStarted=now;
  return returnFrom!=null;
 }

 boolean returning(long now){return returnFrom!=null&&now-returnStarted<CoverSignatureFade.RETURN_DURATION_NS;}

 boolean drawReturning(DrawScope scope,float width,float height,DiscImage source,long now) {
  return cover==source&&returnFrom!=null
      &&draw(scope,width,height,CoverSignatureFade.returning(returnFrom,now-returnStarted));
 }

 boolean drawRetained(DrawScope scope,float width,float height,DiscImage source) {
  // Keep the outgoing ink paired with the exact cover it was painted on.
  return cover==source&&lastPainted!=null&&draw(scope,width,height,lastPainted);
 }

 boolean draw(DrawScope scope,float width,float height,CoverSignatureFade.Sample reveal) {
  lastPainted=null;
  if(texture==null||!reveal.visible())return false;
  try{
   drawInk(scope,art.place(width,height),reveal);
   lastPainted=reveal;
   return true;
  }catch(Exception|LinkageError unavailable){
   // An optional signature must not interrupt sleeve drawing.
   var failed=texture;
   texture=null;
   try{failed.close();}catch(RuntimeException|LinkageError ignored){}
   return false;
  }
 }

 private void drawInk(DrawScope scope,CoverSignature.Placement at,CoverSignatureFade.Sample reveal)throws Exception{
  if(reveal.sweep()&&directional()&&reveal.progress()<1f){
   int left=Math.round(at.x()),top=Math.round(at.y());
   int widthPx=Math.max(1,Math.round(at.width())),heightPx=Math.max(1,Math.round(at.height()));
   var bounds=new Rect(left,top,left+widthPx,top+heightPx);
   var axis=art.direction();
   Mask.Ink ink=()->texture.drawOverlay(scope,at,reveal.opacity());
   if(axis.x()==0||axis.y()==0){
    drawAxial(scope,bounds,axis,art.width(),art.height(),reveal.progress(),ink);
    return;
   }
   if(drawFeathered(scope,bounds,axis,art.width(),art.height(),reveal.progress(),ink))return;
  }
  texture.drawOverlay(scope,at,reveal.opacity()*reveal.progress());
 }

 private boolean drawFeathered(DrawScope scope,Rect bounds,CoverSignatureDirection axis,int width,int height,
     float progress,Mask.Ink ink)throws Exception{
  if(maskUnavailable)return false;
  try{
   if(mask==null)mask=new Mask(ComposeHostBindings.paint());
   mask.draw(scope,bounds,axis,width,height,progress,ink);
   return true;
  }catch(java.lang.reflect.InvocationTargetException unavailable){
   maskUnavailable=true;
   return false;
  }catch(RuntimeException|LinkageError unavailable){
   maskUnavailable=true;
   return false;
  }
 }

 private void drawAxial(DrawScope scope,Rect bounds,CoverSignatureDirection axis,int width,int height,
     float progress,Mask.Ink ink)throws Exception{
  float head=axis.opaqueUntil(progress)+axis.feather();
  float right=bounds.getRight(),bottom=bounds.getBottom();
  if(axis.y()==0)right=bounds.getLeft()+bounds.getWidth()*Math.clamp(head/width,0f,1f);
  else bottom=bounds.getTop()+bounds.getHeight()*Math.clamp(head/height,0f,1f);
  var canvas=scope.getDrawContext().getCanvas();
  // With or without feathering, keep unrevealed ink outside the clip.
  canvas.save();
  try{
   Mask.CLIP_RECT.invoke(canvas,bounds.getLeft(),bounds.getTop(),right,bottom,1);
   if(!drawFeathered(scope,bounds,axis,width,height,progress,ink))ink.draw();
  }finally{canvas.restore();}
 }

 static final class Mask {
  @FunctionalInterface interface Ink {void draw()throws Exception;}
  private static final Method LINEAR, DRAW_RECT, CLIP_RECT;
  private static final List<?> COLORS;
  static{
   try{
    CLIP_RECT=Canvas.class.getMethod("clipRect-N_I0leg",float.class,float.class,float.class,float.class,int.class);
    LINEAR=Brush.Companion.getClass().getMethod("linearGradient-mHitzGk",List.class,long.class,long.class,int.class);
    DRAW_RECT=DrawScope.class.getMethod("drawRect-AsUm42w",Brush.class,long.class,long.class,float.class,
        DrawStyle.class,ColorFilter.class,int.class);
    var box=Color.class.getMethod("box-impl",long.class);
    COLORS=List.of(box.invoke(null,ColorKt.Color(0xff000000)),box.invoke(null,ColorKt.Color(0x00000000)));
   }catch(ReflectiveOperationException error){throw new ExceptionInInitializerError(error);}
  }
  private final Paint layer;
  private Brush gradient;
  private long first,last;

  Mask(Paint layer){this.layer=layer;}

  void draw(DrawScope scope,Rect bounds,CoverSignatureDirection axis,int inkWidth,int inkHeight,
      float progress,Ink ink)throws Exception{
   float left=bounds.getLeft(),top=bounds.getTop();
   float width=bounds.getWidth(),height=bounds.getHeight();
   float xScale=axis.x()*width/inkWidth,yScale=axis.y()*height/inkHeight;
   float opaque=axis.opaqueUntil(progress),clear=opaque+axis.feather();
   var brush=gradient(RootRenderer.pack(left+xScale*opaque,top+yScale*opaque),
       RootRenderer.pack(left+xScale*clear,top+yScale*clear));
   var canvas=scope.getDrawContext().getCanvas();
   // Isolate the signature so DstIn cannot dim the artwork or its cover.
   canvas.saveLayer(bounds,layer);
   try{
    ink.draw();
    DRAW_RECT.invoke(scope,brush,RootRenderer.pack(left,top),RootRenderer.pack(width,height),
        1f,Fill.INSTANCE,null,6); // DstIn
   }finally{canvas.restore();}
  }

  private Brush gradient(long start,long end)throws ReflectiveOperationException{
   if(gradient==null||first!=start||last!=end){
    gradient=(Brush)LINEAR.invoke(Brush.Companion,COLORS,start,end,0);
    first=start;
    last=end;
   }
   return gradient;
  }
 }

 boolean prepare(CoverSignature.Artwork artwork, DiscImage source, CoverWhiteBorders.Bounds bounds, float ratio) {
  if (art == artwork && cover == source && Objects.equals(crop, bounds) && aspect == ratio) return texture != null;
  lastPainted=null;
  if (artwork == null || source == null || !Float.isFinite(ratio) || ratio <= 0) {
   clear();
   return false;
  }
  try {
   var pose = artwork.place(ratio, 1);
   var selected = artwork.edge(pose, (x, y) -> source.colorAt(x / ratio, y, bounds));
   // A track can provide a new cover texture with the same contrast beneath the same logo.
   if (art != artwork || edge != selected || texture == null) {
    clear();
    texture = DiscImage.fromPixels(artwork.pixels(selected), artwork.width(), artwork.height());
   }
   edge = selected;
  } catch (RuntimeException | LinkageError unavailable) {
   clear();
  }
  art = artwork;
  cover = source;
  crop = bounds;
  aspect = ratio;
  return texture != null;
 }

 void clear() {
  var retired = texture;
  texture = null;
  art = null;
  cover = null;
  crop = null;
  edge = null;
  lastPainted = null;
  returnFrom = null;
  maskUnavailable = false;
  if (retired == null) return;
  try { retired.close(); } catch (RuntimeException | LinkageError ignored) {}
 }
}
