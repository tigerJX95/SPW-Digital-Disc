package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.jetbrains.skia.FilterMipmap;
import org.jetbrains.skia.FilterMode;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.MipmapMode;
import org.jetbrains.skia.RRect;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Surface;

/** One background-rendered surface. The worker never reads the host Canvas. */
final class DiscSurfaceRaster<C> implements AutoCloseable {
 static final int SIZE=1024;
 static final long RETRY_NS=5_000_000_000L;
 interface Raster extends AutoCloseable {
  void draw(DrawScope scope,float x,float y,float diameter)throws Exception;
  default void draw(DrawScope scope,float x,float y,float diameter,float angle)throws Exception{
   draw(scope,x,y,diameter);
  }
  @Override void close();
 }
 interface Factory<C> {
  Raster prepare(C color)throws Exception;
  default void close(){}
 }
 private interface Painter {void draw(DrawScope scope)throws Exception;}
 private record Request<C>(C color){}
 private final ScheduledThreadPoolExecutor worker=new ScheduledThreadPoolExecutor(1,task->{
  var thread=new Thread(task,"SPW Digital Disc surface preparation");
  thread.setDaemon(true);
  return thread;
 });
 // Production always uses the same pigment opacity. Only the offline material proof varies it.
 private int transparency=DiscSettings.PATTERN_TRANSPARENCY;
 void setTransparency(int percent){transparency=Math.clamp(percent,0,100);}
 private final Factory<C> factory;
 private final Consumer<String> report;
 private final LongSupplier clock;
 private final String logName;
 private final LinkedHashMap<C,Long> retryAt=new LinkedHashMap<>();
 private Consumer<DiscSurfaceRaster<C>> onReady;
 private void retryLater(C color){
  retryAt.put(color,clock.getAsLong()+RETRY_NS);
  if(retryAt.size()>16)retryAt.pollFirstEntry();
 }
 private Request<C> requested;
 private Future<?> pending;
 private C readyColor;
 private Raster ready;
 private boolean closed;

 static DiscSurfaceRaster<DiscSettings.ReelColor> reel(Consumer<String> report){
  return new DiscSurfaceRaster<>(DiscSurfaceRaster::bakeReel,report,System::nanoTime,"REEL_RASTER");
 }

 static DiscSurfaceRaster<DiscSettings.ReelColor> tape(Consumer<String> report){
  return new DiscSurfaceRaster<>(color->bakeImage(scope->
      RootRenderer.bakeReelTape(scope,SIZE*.5f,ComposeHostBindings::path)),
      report,System::nanoTime,"REEL_TAPE_RASTER");
 }

 static DiscSurfaceRaster<DiscSettings.VinylDye> vinyl(Consumer<String> report){
  return new DiscSurfaceRaster<>(color->bakeImage(scope->
      RootRenderer.bakeVinylSurface(scope,SIZE*.5f,ComposeHostBindings::path,color)),
      report,System::nanoTime,"VINYL_SURFACE_RASTER");
 }

 static DiscSurfaceRaster<VinylPattern.Key> patterns(Consumer<String> report,
     Consumer<DiscSurfaceRaster<VinylPattern.Key>> onReady){
  var cache=new DiscSurfaceRaster<VinylPattern.Key>(new PressedVinyl(),
      report,System::nanoTime,"VINYL_PATTERN");
  cache.onReady=onReady;
  return cache;
 }

 DiscSurfaceRaster(Factory<C> factory,Consumer<String> report,LongSupplier clock,String logName){
  this.factory=factory;
  this.logName=logName;
  this.report=report;
  this.clock=clock;
  worker.setRemoveOnCancelPolicy(true);
 }

 // Prewarm the first selected surface only. Another finish is created
 // lazily if a later choice actually needs it, off the render thread.
 private boolean reliefQueued;
 synchronized void warmPatternSurface(VinylPattern.Shape initial,int pigment){
  if(closed||reliefQueued||!(factory instanceof PressedVinyl vinyl))return;
  reliefQueued=true;
  if(ready!=null||requested!=null)return;
  worker.execute(()->{
   try{vinyl.finish(new VinylPattern.Key(initial,pigment));}
   catch(InterruptedException stopped){Thread.currentThread().interrupt();}
   catch(Exception|LinkageError unavailable){report.accept("VINYL_RELIEF_FALLBACK "+unavailable.getClass().getSimpleName());}
  });
 }
 synchronized void prepare(C color){
  if(closed||Objects.equals(requested==null?readyColor:requested.color(),color))return;
  if(pending!=null)pending.cancel(false);
  pending=null;requested=null;
  Long retry=retryAt.get(color);
  if(Objects.equals(readyColor,color)||retry!=null&&clock.getAsLong()-retry<0)return;
  Request<C> request=new Request<>(color);
  requested=request;
  pending=worker.submit(()->prepare(request));
 }

 private void prepare(Request<C> request){
  long started=System.nanoTime();
  try{
   Raster raster=Objects.requireNonNull(factory.prepare(request.color()));
   Raster previous;
   synchronized(this){
    if(closed||requested!=request){releaseRetired(raster);return;}
    previous=ready;
    ready=raster;
    readyColor=request.color();
    retryAt.remove(readyColor);
    requested=null;pending=null;
   }
   releaseRetired(previous);
   if(onReady!=null)onReady.accept(this);
   report.accept(logName+"_READY color="+request.color()+" elapsedUs="+(System.nanoTime()-started)/1_000);
  }catch(Exception|LinkageError unavailable){
   synchronized(this){
    if(closed||requested!=request)return;
    retryLater(request.color());
    requested=null;pending=null;
   }
   report.accept(logName+"_FALLBACK "+unavailable.getClass().getSimpleName());
  }
 }

 synchronized boolean ready(C color,float diameter){
  return !closed&&Objects.equals(readyColor,color)&&ready!=null&&diameter>0
      &&(diameter<=SIZE||color instanceof VinylPattern.Key&&Float.isFinite(diameter));
 }

 // Only the baked vinyl surface has transparent square corners and a
 // stationary center at the local origin. The label and rim are separate.
 static final int GUARD_DIAMETER=192;
 private RRect vinylClip;
 private float clipRadius;
 synchronized boolean drawMountedVinyl(C color,DrawScope scope,float radius){
  return drawVinyl(color,scope,radius,0,true);
 }

 // The circular guard reduces overdraw outside the disc, it does not
 // define the silhouette. The original raster contains transparent corners.
 // A projected strip already has both the lid cut and a tight local clip.
 // SWING keeps all the per-disc masks in RootRenderer and omits only
 // the extra overdraw guard around the transparent, baked texture.
 enum PatternPass {
  PLANAR, FULL, STRIP, SWING;
  boolean draw(DiscSurfaceRaster<VinylPattern.Key> cache,VinylPattern.Key key,DrawScope scope,float radius,float angle){
   if(this==STRIP||this==SWING)return cache.draw(key,scope,0,0,radius*2,angle);
   return cache.drawVinyl(key,scope,radius,angle,this==PLANAR);
  }
 }

 synchronized boolean drawVinyl(C color,DrawScope scope,float radius,float angle,boolean planar){
  float diameter=radius*2;
  if(!ready(color,diameter))return false;
  // Clip in the stationary local coordinates before rotating the texture.
  // The projected square can otherwise be much larger than the disc in flight.
  boolean patterned=color instanceof VinylPattern.Key;
  if(!(patterned||planar&&color instanceof DiscSettings.VinylDye)||diameter<GUARD_DIAMETER
      ||!(scope.getDrawContext().getCanvas() instanceof SkiaBackedCanvas backed))
   return draw(color,scope,0,0,diameter,angle);
  if(vinylClip==null||clipRadius!=radius){
   // Leave space for the filtered edge, including downscaled mip levels
   // during the final part of the hinge motion. Keep sampling unchanged.
   float guard=patterned?radius*1.02f+3:radius*1.04f+5;
   vinylClip=RRect.Companion.makeXYWH(-guard,-guard,guard*2,guard*2,guard);
   clipRadius=radius;
  }
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(backed);
  canvas.save();
  try{
   canvas.clipRRect(vinylClip,false);
   return draw(color,scope,0,0,diameter,angle);
  }finally{canvas.restore();}
 }

 synchronized boolean draw(C color,DrawScope scope,float x,float y,float diameter){
  return draw(color,scope,x,y,diameter,0);
 }

 synchronized boolean draw(C color,DrawScope scope,float x,float y,float diameter,float angle){
  if(!ready(color,diameter))return false;
  try{
   if(ready instanceof PressedLayers layers)layers.paintLayers(scope,x,y,diameter,angle,transparency);
   else ready.draw(scope,x,y,diameter,angle);
   return true;
  }
  catch(Exception|LinkageError unavailable){
   Raster failed=ready;
   ready=null;readyColor=null;
   releaseRetired(failed);
   retryLater(color);
   report.accept(logName+"_FALLBACK "+unavailable.getClass().getSimpleName());
   return false;
  }
 }

 private void releaseRetired(Raster raster){
  if(raster==null)return;
  try{raster.close();}
  catch(RuntimeException|LinkageError unavailable){
   report.accept(logName+"_CLOSE_ERROR "+unavailable.getClass().getSimpleName());
  }
 }

 @Override public synchronized void close(){
  closed=true;
  worker.shutdownNow();
  requested=null;pending=null;retryAt.clear();
  Raster previous=ready;
  ready=null;readyColor=null;
  try{if(previous!=null)previous.close();}
  finally{factory.close();}
 }

 // One static light map per active family. The single surface worker
 // creates it outside the rendering lock. Switching dye retires only the dye.
 private static final class PressedVinyl implements Factory<VinylPattern.Key> {
  private ImageRaster finish,polishedFinish,backlitFinish;
  private Paint softLight;
  // The single worker retains at most one 1 MiB index map. Cover changes
  // recolor directly from this map; no archive reads under the draw lock.
  private byte[] density;
  private VinylPattern.Shape densityShape;
  private byte[] density(VinylPattern.Shape shape)throws Exception{
   synchronized(this){
    if(closed)throw new InterruptedException();
    if(shape==densityShape)return density;
   }
   var candidate=readMask(shape.resource);
   synchronized(this){
    if(closed)throw new InterruptedException();
    densityShape=shape;
    return density=candidate;
   }
  }
  private boolean closed;
  private ImageRaster finish(VinylPattern.Key key)throws Exception{
   boolean polished=VinylPattern.polished(key.shape()),backlit=key.lightRelief();
   synchronized(this){
    if(closed)throw new InterruptedException();
    var cached=polished?polishedFinish:backlit?backlitFinish:finish;
    if(cached!=null)return cached;
   }
   var candidate=bakeMap(VinylPattern.surface(polished,backlit),VinylPattern.reflections(polished),true);
   synchronized(this){
    if(closed){candidate.close();throw new InterruptedException();}
    if(polished)polishedFinish=candidate;
    else if(backlit)backlitFinish=candidate;
    else finish=candidate;
    return candidate;
   }
  }
  // The softer maps both encode their light at the same opacity.
  private synchronized Paint softLight()throws InterruptedException{
   if(closed)throw new InterruptedException();
   if(softLight==null)softLight=new Paint().setAlphaf(VinylPattern.SOFT_RELIEF);
   return softLight;
  }
  @Override public Raster prepare(VinylPattern.Key key)throws Exception{
   ImageRaster fixed=finish(key);
   var light=VinylPattern.softRelief(key.shape())?softLight():null;
   var pigment=colorMap(density(key.shape()),VinylPattern.palette(key),false);
   try{return new PressedLayers(pigment,fixed,light,new Paint(),key.amberGold());}
   catch(RuntimeException|Error failed){pigment.close();throw failed;}
  }
  @Override public synchronized void close(){
   closed=true;
   density=null;densityShape=null;
   if(finish!=null){finish.close();finish=null;}
   if(polishedFinish!=null){polishedFinish.close();polishedFinish=null;}
   if(softLight!=null){softLight.close();softLight=null;}
   if(backlitFinish!=null){backlitFinish.close();backlitFinish=null;}
  }
 }

 private record PressedLayers(ImageRaster pigment,ImageRaster relief,Paint light,Paint ink,boolean amberGold) implements Raster {
  @Override public void draw(DrawScope scope,float x,float y,float diameter)throws Exception{
   draw(scope,x,y,diameter,0);
  }
  @Override public void draw(DrawScope scope,float x,float y,float diameter,float angle)throws Exception{
   // Rotation is local to the dye. Both layers retain the very same case
   // transform, clip, spindle and outer rim, including when the LP is lifted.
   paintLayers(scope,x,y,diameter,angle,DiscSettings.PATTERN_TRANSPARENCY);
  }
  void paintLayers(DrawScope scope,float x,float y,float diameter,float angle,int transparency){
   if(transparency<100){
    Paint opacity=null;
    if(transparency>0){
     int alpha=VinylPattern.strength(amberGold,transparency);
     if(ink.getAlpha()!=alpha)ink.setAlpha(alpha);
     opacity=ink;
    }
    pigment.drawRotated(scope,x,y,diameter,angle,opacity);
   }
   relief.drawWithPaint(scope,x,y,diameter,light);
  }
  @Override public void close(){try{pigment.close();}finally{ink.close();}}
 }

 // A fixed light is consumed once. Retain a full 8-bit mask only for reusable dyes.
 static final int BAND_BYTES=SIZE*16;
 private static ImageRaster bakeMap(String resource,int[] colors,boolean fixedLight)throws Exception{
  var band=new byte[BAND_BYTES];
  var bytes=new byte[SIZE*SIZE*4];
  premultiply(colors);
  readMask(resource,band,offset->expand(band,offset,colors,bytes));
  return mappedImage(bytes,fixedLight);
 }
 static byte[] readMask(String resource)throws java.io.IOException{
  byte[] mask=new byte[SIZE*SIZE];
  readMask(resource,mask,offset->{});
  return mask;
 }
 // Offsets are absolute pixel indices. The callback must consume the band synchronously.
 static void readMask(String resource,byte[] band,java.util.function.IntConsumer consume)throws java.io.IOException{
  if(band.length==0||SIZE*SIZE%band.length!=0)throw new IllegalArgumentException("Invalid material band");
  try(var in=DiscSurfaceRaster.class.getResourceAsStream(resource+".dat")){
   if(in==null)throw new java.io.IOException("Missing vinyl material");
   for(int offset=0;offset<SIZE*SIZE;offset+=band.length){
    if(in.readNBytes(band,0,band.length)!=band.length)throw new java.io.IOException("Truncated vinyl material");
    consume.accept(offset);
   }
   if(in.read()!=-1)throw new java.io.IOException("Oversized vinyl material");
  }
 }
 private static ImageRaster colorMap(byte[] mask,int[] colors,boolean fixedLight){
  var bytes=new byte[SIZE*SIZE*4];
  premultiply(colors);
  expand(mask,0,colors,bytes);
  return mappedImage(bytes,fixedLight);
 }
 private static void premultiply(int[] colors){
  for(int i=0;i<colors.length;i++){
   int c=colors[i],a=c>>>24;
   colors[i]=a<<24|((c>>16&255)*a+127)/255<<16|((c>>8&255)*a+127)/255<<8|((c&255)*a+127)/255;
  }
 }
 private static void expand(byte[] mask,int offset,int[] colors,byte[] bytes){
  boolean preserveLabel=colors.length>VinylPattern.UNDER_LABEL;
  for(int n=0,j=offset*4;n<mask.length;n++){
   int tone=mask[n]&255;
   // The 0.365-radius paper backing uses tone 104. The same tone in
   // the exposed vinyl must still use the new ramp.
   if(preserveLabel&&tone==104){
    int i=offset+n;
    int x=2*(i%SIZE)+1-SIZE,y=2*(i/SIZE)+1-SIZE;
    if(x*x+y*y<.365*.365*SIZE*SIZE)tone=VinylPattern.UNDER_LABEL;
   }
   int p=colors[tone];
   bytes[j++]=(byte)p;bytes[j++]=(byte)(p>>8);bytes[j++]=(byte)(p>>16);bytes[j++]=(byte)(p>>>24);
  }
 }
 private static ImageRaster mappedImage(byte[] bytes,boolean fixedLight){
  var info=new org.jetbrains.skia.ImageInfo(SIZE,SIZE,org.jetbrains.skia.ColorType.BGRA_8888,
      org.jetbrains.skia.ColorAlphaType.PREMUL);
  // Allow whole-image filtering even during rotation. Strict sampling forces a
  // per-pixel subrect check and disables minification on this path.
  return new ImageRaster(Image.Companion.makeRaster(info,bytes,SIZE*4),true,fixedLight);
 }

 private static Raster bakeReel(DiscSettings.ReelColor color)throws Exception{
  try(var fixed=Surface.Companion.makeRasterN32Premul(SIZE,SIZE);
      var rotating=Surface.Companion.makeRasterN32Premul(SIZE,SIZE)){
   RootRenderer.bakeSolidReel(rasterScope(fixed),rasterScope(rotating),SIZE*.5f,ComposeHostBindings::path,color);
   var base=new ImageRaster(fixed.makeImageSnapshot(),false);
   try{return new ReelLayers(base,new ImageRaster(rotating.makeImageSnapshot(),true));}
   catch(RuntimeException|LinkageError unavailable){base.close();throw unavailable;}
  }
 }

 private static Raster bakeImage(Painter painter)throws Exception{
  try(var surface=Surface.Companion.makeRasterN32Premul(SIZE,SIZE)){
   painter.draw(rasterScope(surface));
   return new ImageRaster(surface.makeImageSnapshot(),true);
  }
 }

 private static CanvasDrawScope rasterScope(Surface surface)throws Exception{
  surface.getCanvas().clear(0);
  var scope=new CanvasDrawScope();
  var params=scope.getDrawParams();
  params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  ComposeHostBindings.setRasterSize(params,RootRenderer.pack(SIZE,SIZE));
  return scope;
 }

 record ReelLayers(Raster fixed,Raster rotating) implements Raster {
  @Override public void draw(DrawScope scope,float x,float y,float diameter)throws Exception{
   draw(scope,x,y,diameter,0);
  }
  @Override public void draw(DrawScope scope,float x,float y,float diameter,float angle)throws Exception{
   // The caller has already rotated the reel. Undo it only for the fixed lighting.
   var canvas=scope.getDrawContext().getCanvas();
   canvas.save();
   try{
    if(angle!=0){
     canvas.translate(x,y);
     canvas.rotate(-angle);
     canvas.translate(-x,-y);
    }
    fixed.draw(scope,x,y,diameter);
   }finally{canvas.restore();}
   rotating.draw(scope,x,y,diameter);
  }
  @Override public void close(){
   try{fixed.close();}finally{rotating.close();}
  }
 }

 record ImageRaster(Image image,boolean mipmapped,boolean fixed) implements Raster {
  ImageRaster(Image image,boolean mipmapped){this(image,mipmapped,false);}
  @Override public void draw(DrawScope scope,float x,float y,float diameter,float angle){
   drawRotated(scope,x,y,diameter,angle,null);
  }
  void drawRotated(DrawScope scope,float x,float y,float diameter,float angle,Paint paint){
   if(angle==0){drawWithPaint(scope,x,y,diameter,paint);return;}
   var canvas=scope.getDrawContext().getCanvas();
   canvas.save();
   try{
    canvas.translate(x,y);
    canvas.rotate(angle);
    drawWithPaint(scope,0,0,diameter,paint);
   }finally{canvas.restore();}
  }
  // The stationary surface contains filtered cuts and no color boundaries.
  // Blend adjacent mip levels during zoom. The rotating dye still needs
  // full linear filtering within each level to avoid crawling edges.
  private static final SamplingMode LIGHT=new FilterMipmap(FilterMode.NEAREST,MipmapMode.LINEAR);
  private static final SamplingMode MINIFICATION=new FilterMipmap(FilterMode.LINEAR,MipmapMode.LINEAR);
  @Override public void draw(DrawScope scope,float x,float y,float diameter){
   drawWithPaint(scope,x,y,diameter,null);
  }
  void drawWithPaint(DrawScope scope,float x,float y,float diameter,Paint paint){
   var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(scope.getDrawContext().getCanvas());
   float radius=diameter*.5f;
   // The whole image is the source. Strict subrect sampling disables mipmaps.
   canvas.drawImageRect(image,0,0,SIZE,SIZE,x-radius,y-radius,x+radius,y+radius,
       fixed?LIGHT:mipmapped?MINIFICATION:SamplingMode.Companion.getLINEAR(),paint,!mipmapped);
  }
  @Override public void close(){image.close();}
 }
}
