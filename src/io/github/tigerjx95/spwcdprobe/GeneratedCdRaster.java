package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Surface;

/** One prepared CD artwork layer, shared by the screen and its reflection. */
final class GeneratedCdRaster implements AutoCloseable {
 private static final int MAX_SIDE=1536;
 record Key(DiscImage cover,CoverWhiteBorders.Bounds crop,float aspect,int size,VinylLabelFraming framing,boolean round){
  static Key of(DiscImage cover,CoverWhiteBorders.Bounds crop,float aspect,float diameter,VinylLabelFraming framing){
   return of(cover,crop,aspect,diameter,framing,false);
  }
  static Key of(DiscImage cover,CoverWhiteBorders.Bounds crop,float aspect,float diameter,VinylLabelFraming framing,boolean round){
   if(cover==null||!Float.isFinite(diameter)||diameter<=0||diameter>MAX_SIDE)return null;
   return new Key(cover,crop,aspect,(int)Math.ceil(diameter),framing,round);
  }
 }
 // Ownership transfers to the worker at dequeue. Draw and retirement share
 // one lock, but baking never runs under it. Only the latest pending snapshot
 // and one published print can be held in addition to an in-flight bake.
 interface Snapshot extends AutoCloseable {
  DiscSurfaceRaster.Raster bake(Key key)throws Exception;
  @Override void close();
 }
 interface Capture { Snapshot snapshot(Key key); }
 private record Source(Image pixels) implements Snapshot {
  public DiscSurfaceRaster.Raster bake(Key key)throws Exception{
   return new Print(Objects.requireNonNull(GeneratedCdRaster.bake(key,pixels)),key.size());
  }
  public void close(){pixels.close();}
 }
 private record Print(Image pixels,int size) implements DiscSurfaceRaster.Raster {
  public void draw(DrawScope scope,float cx,float cy,float diameter){
   var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(scope.getDrawContext().getCanvas());
   float r=diameter*.5f;
   canvas.drawImageRect(pixels,0,0,size,size,cx-r,cy-r,cx+r,cy+r,
       SamplingMode.Companion.getLINEAR(),null,true);
  }
  public void close(){pixels.close();}
 }
 private record Job(Key key,Snapshot source,boolean visible,long generation){}
 private enum Phase { EMPTY, QUEUED, BAKING, READY, COOLING, EXHAUSTED }
 private final ExecutorService worker=Executors.newSingleThreadExecutor(task->{
  var thread=new Thread(task,"SPW Digital Disc cover CD preparation");
  thread.setDaemon(true);
  return thread;
 });
 private final Consumer<String> report;
 private final LongSupplier clock;
 private final Capture capture;
 private Key requested;
 private Job queued;
 private DiscSurfaceRaster.Raster ready;
 private Phase phase=Phase.EMPTY;
 private long generation,retryAt;
 private int failures;
 private boolean active,closed,disabled;

 GeneratedCdRaster(Consumer<String> report){this(report,System::nanoTime);}
 GeneratedCdRaster(Consumer<String> report,LongSupplier clock){
  this(report,clock,key->new Source(Objects.requireNonNull(key.cover().snapshot())));
 }
 GeneratedCdRaster(Consumer<String> report,LongSupplier clock,Capture capture){
  this.report=report;this.clock=clock;this.capture=capture;
 }

 synchronized boolean requested(Key key){
  return key!=null&&key.equals(requested)&&!needsPreparation(key,true);
 }
 // The caller may discover a new image in motion. A *retry* must wait for
 // an eligible stationary draw. There is no timer and no per-frame allocation.
 synchronized boolean needsPreparation(Key key,boolean stable){
  if(closed||disabled||key==null)return false;
  if(!key.equals(requested))return true;
  return stable&&phase==Phase.COOLING&&clock.getAsLong()-retryAt>=0;
 }
 synchronized boolean recovering(Key key){
  return failures>0&&phase!=Phase.EXHAUSTED&&key!=null&&key.equals(requested);
 }
 void prepare(Key key){prepare(key,false,true);}
 void prepare(Key key,boolean visible){prepare(key,visible,true);}
 synchronized void prepare(Key key,boolean visible,boolean stable){
  if(!needsPreparation(key,stable))return;
  if(!key.equals(requested))clear();
  requested=key;
  long ticket=++generation;
  try{
   var source=Objects.requireNonNull(capture.snapshot(key));
   queued=new Job(key,source,visible,ticket);
   phase=Phase.QUEUED;
  }catch(RuntimeException|LinkageError error){
   failed("SNAPSHOT",error);return;
  }
  if(!active){
   active=true;
   try{worker.execute(this::drain);}
   catch(RuntimeException|LinkageError rejected){
    active=false;
    var discarded=queued;queued=null;
    dispose(discarded.source());
    failed("SUBMIT",rejected);
   }
  }
 }

 private void drain(){
  for(;;){
   Job next;
   synchronized(this){
    next=queued;
    queued=null;
    if(next==null){active=false;return;}
    phase=Phase.BAKING;
   }
   long started=System.nanoTime();
   DiscSurfaceRaster.Raster result;
   try{result=Objects.requireNonNull(next.source().bake(next.key()));}
   catch(Exception|LinkageError error){
    synchronized(this){if(current(next))failed("BAKE",error);}
    continue;
   }finally{dispose(next.source());}
   synchronized(this){
    if(current(next)){
     ready=result;
     phase=Phase.READY;
     log("COVER_CD_RASTER_READY size="+next.key().size()+" elapsedUs="+(System.nanoTime()-started)/1_000
         +(next.key().round()?" shape=ROUND":"")+(next.visible()?" origin=VISIBLE":" origin=HIDDEN"));
     continue;
    }
   }
   dispose(result);
  }
 }

 // Key identity alone cannot distinguish an A -> B -> same A sequence.
 private boolean current(Job job){
  return !closed&&job.generation()==generation&&job.key()==requested;
 }
 private void failed(String stage,Throwable error){
  if(error instanceof java.lang.reflect.InvocationTargetException wrapped&&wrapped.getCause()!=null)
   error=wrapped.getCause();
  disabled=error instanceof LinkageError||error instanceof ReflectiveOperationException;
  failures++;
  // Three demand-driven retries (5, 10, 20 s). Keep charging consecutive
  // failures until a successful draw, so repeated submit errors also stop.
  boolean retry=!disabled&&failures<=3;
  long delay=retry?DiscSurfaceRaster.RETRY_NS<<(failures-1):0;
  retryAt=clock.getAsLong()+delay;
  phase=retry?Phase.COOLING:Phase.EXHAUSTED;
  log("COVER_CD_RASTER_FALLBACK "+error.getClass().getSimpleName()+" stage="+stage+
      " failures="+failures+" retryMs="+delay/1_000_000+" disabled="+disabled);
 }

 synchronized boolean ready(Key key){return phase==Phase.READY&&key!=null&&key.equals(requested);}

 synchronized boolean draw(Key key,DrawScope scope,float cx,float cy,float diameter){
  if(!ready(key))return false;
  try{
   ready.draw(scope,cx,cy,diameter);
   failures=0;
   return true;
  }catch(Exception|LinkageError error){
   var discarded=ready;ready=null;
   failed("DRAW",error);
   dispose(discarded);
   return false;
  }
 }

 synchronized void release(DiscImage cover){
  if(requested!=null&&requested.cover()==cover)clear();
 }

 private void clear(){
  generation++;
  phase=Phase.EMPTY;failures=0;retryAt=0;
  requested=null;
  Job discarded=queued;queued=null;
  var previous=ready;ready=null;
  if(discarded!=null)dispose(discarded.source());
  if(previous!=null)dispose(previous);
 }
 private void dispose(AutoCloseable resource){
  try{resource.close();}
  catch(Exception|LinkageError error){log("COVER_CD_RASTER_RELEASE_ERROR "+error.getClass().getSimpleName());}
 }
 private void log(String value){
  try{report.accept(value);}catch(RuntimeException|LinkageError ignored){/* A diagnostic cannot strand the worker. */}
 }
 @Override public synchronized void close(){
  if(closed)return;
  closed=true;
  try{clear();}finally{worker.shutdownNow();}
 }
 private static Image bake(Key key,Image pixels)throws Exception{
  try(var surface=Surface.Companion.makeRasterN32Premul(key.size(),key.size())){
   var canvas=surface.getCanvas();
   canvas.clear(0);
   var scope=new CanvasDrawScope();
   var params=scope.getDrawParams();
   params.setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(canvas));
   ComposeHostBindings.setRasterSize(params,RootRenderer.pack(key.size(),key.size()));
   var crop=key.crop();
   int left=crop==null?0:crop.x(),top=crop==null?0:crop.y();
   int width=crop==null?pixels.getWidth():crop.width(),height=crop==null?pixels.getHeight():crop.height();
   RootRenderer.Source image=(target,w,h)->canvas.drawImageRect(pixels,left,top,left+width,top+height,
       0,0,Math.max(1,Math.round(w)),Math.max(1,Math.round(h)),SamplingMode.Companion.getLINEAR(),null,true);
   var source=new RootRenderer.Source(){
    @Override public void draw(DrawScope target,float w,float h)throws Exception{image.draw(target,w,h);}
    @Override public RootRenderer.FramedArtwork discArtwork(){
     return key.framing()==null?null:new RootRenderer.FramedArtwork(image,key.aspect(),key.framing());
    }
   };
   RootRenderer.bakeCdArtwork(scope,source,key.aspect(),key.size(),ComposeHostBindings::path,key.round());
   return surface.makeImageSnapshot();
  }
 }
}
