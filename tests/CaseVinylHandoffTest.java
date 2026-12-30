package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.lang.reflect.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.Shape;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** A physical record stays in an open case during an album track handoff.
 * Exercise both orderings of host cover publication and artwork lookup. */
public class CaseVinylHandoffTest {
 private static final Class<?> FRAME=Arrays.stream(CdPageProbePlugin.class.getDeclaredClasses())
     .filter(c->c.getSimpleName().equals("Frame")).findFirst().orElseThrow();
 private static Object frame()throws Exception{
  var ctor=FRAME.getDeclaredConstructors()[0];ctor.setAccessible(true);
  return ctor.newInstance(new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam)));
 }
 private static void set(Object frame,String name,Object value)throws Exception{
  var f=FRAME.getDeclaredField(name);f.setAccessible(true);f.set(frame,value);
 }
 private static Object call(Object frame,String name,Object... args)throws Exception{
  for(Method m:FRAME.getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){
   m.setAccessible(true);return m.invoke(frame,args);
  }
  throw new NoSuchMethodException(name);
 }
 private static MediaItem track(String path,int n){
  return new MediaItem("Track "+n,"Band","?","Band",path,""+n,2019,"",n,192000,false,true);
 }
 private static DiscImage sleeve(){
  byte[] pixels=new byte[64*64*4];
  for(int i=0;i<pixels.length;i+=4){
   pixels[i]=57;pixels[i+1]=85;pixels[i+2]=(byte)211;pixels[i+3]=(byte)255;
  }
  return DiscImage.fromPixels(pixels,64,64);
 }
 private static final AlbumKey ALBUM=AlbumKey.of("?","Band","Band",2019,"");
 private static final LocalDiscService.Draw<DiscImage> DEFAULT=image->{throw new AssertionError("unexpected custom image");};
 private static final String ROOT=java.nio.file.Path.of("test-album-"+java.util.UUID.randomUUID()).toAbsolutePath().toString();
 private static final MediaItem A=track(ROOT+"/1.flac",1),B=track(ROOT+"/2.flac",2),C=track(ROOT+"/3.flac",3);
 private final AtomicReference<String> current=new AtomicReference<>(A.getPath());
 private final Appearance look;
 private final VinylDye base;
 private final Object f;
 private final java.util.concurrent.BlockingQueue<String> ready=new java.util.concurrent.LinkedBlockingQueue<>();
 private VinylPattern.Key expected;
 private int frames;
 CaseVinylHandoffTest(Appearance look)throws Exception{
  f=frame();this.look=look;
  base=look.renderBase()==VinylColor.RANDOM?VinylColor.randomFor(ALBUM.colorHash(),VINYL_COLOR_SALT):look.renderBase();
 }
 private byte[] paint(VinylPatternRasterTest t,JewelCaseRenderer r,LocalDiscService<DiscImage> local,
     DiscSurfaceRaster<VinylPattern.Key> cache,String observed,MediaItem playing,boolean pending)throws Exception{
  boolean outgoing=!playing.getPath().equals(observed);
  var cover=(DiscImage)call(f,"visualCover");
  var last=(CdPageProbePlugin.CasePressing)call(f,"continuingPressing",playing,look);
  boolean live=(boolean)call(f,"currentVinyl",cover,local,observed,outgoing);
  if(outgoing||pending)check(!live,"pending image never marks the song ready");
  var dye=last!=null&&!live?last.dye():look.followCover()?cover.solidColor(base,live,ALBUM.colorHash()):base;
  var key=(VinylPattern.Key)call(f,"patternFor",cover,live,observed,ALBUM,base,look,true,playing,outgoing,last);
  check(key!=null,"plain vinyl before lookup, frame "+frames);
  cache.prepare(key);
  if(expected==null){
   expected=key;
   check(ready.poll(10,java.util.concurrent.TimeUnit.SECONDS)!=null&&cache.ready(key,t.side),"initial raster");
  }
  check(expected.equals(key),"pattern or dye changed on handoff");
  var disc=new RootRenderer.Disc(){
   public boolean draw(DrawScope target,float x,float y,float d){throw new AssertionError("flat path");}
   public RootRenderer.LocalFace localFace(DrawScope target,float x,float y,float d)throws Exception{
    var mounted=(RootRenderer.LocalFace)call(f,"drawCaseDisc",local,outgoing||pending?null:observed,playing,DEFAULT);
    check(mounted==RootRenderer.LocalFace.GENERATED,"unexpected blank or custom disc");
    return mounted;
   }
   public VinylPattern.Key drawVinylPattern(DrawScope target,float radius,float angle){
    try{
     var result=(VinylPattern.Key)call(f,"drawCasePattern",cache,key,target,radius,angle,DiscSurfaceRaster.PatternPass.PLANAR,false,last,look,dye);
     check(expected.equals(result),"untextured draw");frames++;return result;
    }catch(Exception e){throw new AssertionError(e);}
   }
   public boolean drawVinylSurface(DrawScope scope,float radius){throw new AssertionError("solid fallback");}
  };
  t.surface.getCanvas().clear(t.background);
  // Keep rotation and list selection fixed to isolate the material in pixel comparisons.
  r.draw(t.scope,(scope,w,h)->cover.drawCover(scope,w,h),disc,t.layer,t.side,1,0,1,37,
      Style.COLORED_VINYL,dye,ReelColor.DEFAULT,t.album,t.item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
      false,false,0,11,null,null,null);
  return PickupBackingProbe.bytes(t);
 }
 private void run(Packaging kind)throws Exception{
  try(var t=new VinylPatternRasterTest(320);var m=new JewelCaseMaterial(kind,true);var r=new JewelCaseRenderer(m,true,true);
      var local=new LocalDiscService<DiscImage>(current::get,DiscImage.decoder(),()->{},msg->{});
      var cache=DiscSurfaceRaster.patterns(ready::add,raster->{})){
   t.prepare(r);cache.setTransparency(PATTERN_TRANSPARENCY);set(f,"casePackaging",kind);set(f,"ownedCover",sleeve());
   local.request(A.getPath());local.poll();
   byte[] first=paint(t,r,local,cache,A.getPath(),A,false);
   check(frames==1,"painted first face");
   current.set(B.getPath());
   check(Arrays.equals(first,paint(t,r,local,cache,A.getPath(),B,false)),"before source observer");
   local.request(B.getPath());call(f,"awaitCover");
   check(Arrays.equals(first,paint(t,r,local,cache,B.getPath(),B,true)),"both pending");
   // A fresh bitmap may be installed before disc resolution. It has no sampled colour or key.
   var old=(DiscImage)call(f,"visualCover");set(f,"pendingCover",null);set(f,"ownedCover",sleeve());old.close();
   check(Arrays.equals(first,paint(t,r,local,cache,B.getPath(),B,false)),"new cover, lookup pending");
   // A second cover arrives and is superseded before a single draw.
   old=(DiscImage)call(f,"visualCover");set(f,"ownedCover",sleeve());old.close();
   current.set(C.getPath());local.request(C.getPath());call(f,"awaitCover");local.poll();
   for(int i=0;i<3;i++)check(Arrays.equals(first,paint(t,r,local,cache,C.getPath(),C,true)),"untouched placeholder "+i);
   var placeholder=(DiscImage)call(f,"visualCover");
   check(placeholder.retainedPattern(ALBUM.colorHash(),base.shade(85),look.fixedPattern(),look.followCover())==null,
       "old pixels must not be sampled");
   set(f,"pendingCover",null);set(f,"ownedCover",sleeve());placeholder.close();
   check(Arrays.equals(first,paint(t,r,local,cache,C.getPath(),C,false)),"final handoff");
   check(frames==8&&ready.isEmpty(),"one bake per album");
   check(call(f,"continuingPressing",track(ROOT+"-other/2.flac",2),look)==null,"another directory");
   check(call(f,"continuingPressing",null,look)==null,"no media");
   check(call(f,"continuingPressing",C,new Appearance(Style.COLORED_VINYL,VinylColor.BLUE))==null,"explicit solid");
   check(call(f,"continuingPressing",C,new Appearance(Style.COLORED_VINYL,VinylColor.BLUE,ReelColor.DEFAULT,
       VinylLabelFraming.DEFAULT,true,Shape.MARBLE))==null,"explicit change");
   set(f,"fallbackActive",true);check(call(f,"continuingPressing",C,look)==null,"missing sleeve");set(f,"fallbackActive",false);
   check(call(f,"continuingPressing",C,look)!=null,"still active");
   call(f,"clearCover");check(call(f,"continuingPressing",C,look)==null,"released");
  }
 }
 private void latePigmentAndCustom()throws Exception{
  var folder=java.nio.file.Files.createTempDirectory("case-vinyl-");
  var cd=folder.resolve("cd.png");
  var a=track(folder.resolve("01.flac").toString(),1);
  var b=track(folder.resolve("02.flac").toString(),2);
  java.nio.file.Files.write(folder.resolve("01.flac"),new byte[]{1});
  java.nio.file.Files.write(folder.resolve("02.flac"),new byte[]{2});
  current.set(a.getPath());
  var started=new java.util.concurrent.CountDownLatch(1);
  var resume=new java.util.concurrent.CountDownLatch(1);
  var first=new VinylPatternTest.Fake();var next=new VinylPatternTest.Fake();
  var k1=new VinylPattern.Key(Shape.AMBER,0xf4a8cb);
  var k2=new VinylPattern.Key(Shape.AMBER,0x3665d8);
  var scope=new RootRasterTest.Raster(480,240).scope;
  try(var local=new LocalDiscService<DiscImage>(current::get,DiscImage.decoder(),()->{},msg->{});
      var cache=new DiscSurfaceRaster<VinylPattern.Key>(key->{
       if(key.equals(k1))return first;
       started.countDown();check(resume.await(15,java.util.concurrent.TimeUnit.SECONDS),"worker timeout");
       return next;
      },ready::add,System::nanoTime,"DYE")){
   local.request(a.getPath());local.poll();
   check(call(f,"drawCaseDisc",local,a.getPath(),a,DEFAULT)==RootRenderer.LocalFace.GENERATED,"generated at start");
   cache.prepare(k1);check(ready.poll(10,java.util.concurrent.TimeUnit.SECONDS)!=null,"first dye");
   var pink=VinylDye.fromCover(k1.pigment(),ALBUM.colorHash());
   var blue=VinylDye.fromCover(k2.pigment(),ALBUM.colorHash());
   check(k1.equals(call(f,"drawCasePattern",cache,k1,scope,80f,22f,DiscSurfaceRaster.PatternPass.PLANAR,false,null,look,pink)),"first paint");
   var prior=call(f,"continuingPressing",b,look);check(prior!=null,"same album");
   cache.prepare(k2);check(started.await(10,java.util.concurrent.TimeUnit.SECONDS),"dye worker started");
   var passes=DiscSurfaceRaster.PatternPass.values();
   for(int i=0;i<120;i++){
    var pass=passes[i%passes.length];
    check(k1.equals(call(f,"drawCasePattern",cache,k2,scope,120f,i*.4f,pass,true,prior,look,blue)),"no blank while baking "+pass);
   }
   check(first.draws==121&&next.draws==0&&call(f,"continuingPressing",b,look)==prior,"hold exact painted key");
   resume.countDown();check(ready.poll(10,java.util.concurrent.TimeUnit.SECONDS)!=null,"second dye");
   check(k2.equals(call(f,"drawCasePattern",cache,k2,scope,80f,48f,DiscSurfaceRaster.PatternPass.PLANAR,false,prior,look,blue)),"switch without solid");
   var latest=(CdPageProbePlugin.CasePressing)call(f,"continuingPressing",b,look);
   check(latest.pattern().equals(k2)&&latest.dye().equals(blue)&&next.draws==1,"new dye and texture published together");
   var img=new java.awt.image.BufferedImage(128,128,java.awt.image.BufferedImage.TYPE_INT_ARGB);
   var g=img.createGraphics();g.setColor(java.awt.Color.CYAN);g.fillRect(0,0,128,128);g.dispose();
   javax.imageio.ImageIO.write(img,"png",cd.toFile());
   current.set(b.getPath());local.request(b.getPath());local.poll();
   int[] draws={0};
   LocalDiscService.Draw<DiscImage> custom=image->draws[0]++;
   check(call(f,"drawCaseDisc",local,null,b,custom)==RootRenderer.LocalFace.CUSTOM&&draws[0]==1,"custom wins without a new sleeve");
   check(call(f,"continuingPressing",b,look)==null,"custom clears previous pressing");
  }finally{
   resume.countDown();java.nio.file.Files.deleteIfExists(cd);
   java.nio.file.Files.deleteIfExists(folder.resolve("01.flac"));java.nio.file.Files.deleteIfExists(folder.resolve("02.flac"));
   java.nio.file.Files.deleteIfExists(folder);
  }
  check(first.closes==1&&next.closes==1,"release each raster once");
  System.out.println("PASS held last visible dye over 120 draws, atomic publication and local cd.png priority");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  new CaseVinylHandoffTest(new Appearance(Style.COLORED_VINYL,VinylColor.RANDOM,ReelColor.DEFAULT,
      VinylLabelFraming.DEFAULT,true,Shape.AMBER,true)).latePigmentAndCustom();
  for(var kind:Packaging.values())for(int i=0;i<3;i++){
   var look=new Appearance(Style.COLORED_VINYL,VinylColor.RANDOM,ReelColor.DEFAULT,
       VinylLabelFraming.DEFAULT,true,i==0?Shape.AMBER:null,i==2);
   new CaseVinylHandoffTest(look).run(kind);
  }
  System.out.println("PASS case vinyl handoff: 48 native frames, both packages, preset shape, random and cover dye, fast A-B-C, held cover, folder and setting isolation");
 }
}
