package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.*;
import org.jetbrains.skia.Bitmap;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CopyOnWriteArrayList;
import static io.github.tigerjx95.spwcdprobe.OwnedCoverTest.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Replay the host's second painter arriving after the disc is already visible. */
public final class CaseCdHandoffTest extends CasePackagingTest {
 private static final String TRACK="same-track";
 private static final int FIRST=0xff177cef, NEXT=0xffb41825;
 private static final float[] POSES={.038f,.099f,.28f,.295f,.313f,.331f,.382f,.400f,.451f,.469f,
    .481f,.52f,.62f,1,.62f,.451f,.4f,.382f,.31f,.20f,.04f};
 CaseCdHandoffTest()throws Exception{super(630.96f);}
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var q=new CaseCdHandoffTest()){
   for(var group:new CaseTrial[]{CaseTrial.A,CaseTrial.J,CaseTrial.K,CaseTrial.L})q.prove(group);
  }
 }
 private static Method access(Class<?> type,String name,Class<?>... sig)throws Exception{
  Method m=type.getDeclaredMethod(name,sig);m.setAccessible(true);return m;
 }
 private static GeneratedCdRaster.Key key(DiscImage cover,CaseTrial trial){
  return GeneratedCdRaster.Key.of(cover,null,1,551,null,trial==CaseTrial.L);
 }
 private static void await(GeneratedCdRaster cache,GeneratedCdRaster.Key key,
       CopyOnWriteArrayList<String> messages,int expected)throws Exception{
  // Only this offline fixture waits. The UI must be able to paint on a cold miss.
  for(int i=0;i<1000&&(!cache.ready(key)||messages.size()<expected);i++)Thread.sleep(10);
  check(cache.ready(key)&&messages.size()==expected,"one new raster per capture "+messages);
  check(messages.get(expected-1).endsWith(expected==1?"origin=HIDDEN":"origin=VISIBLE"),"origin "+messages);
 }
 private void prove(CaseTrial trial)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.MS));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  field(plugin.getClass(),"caseTrial").set(plugin,trial);
  field(type,"observedSong").set(frame,TRACK);
  ((DiscTransition)field(type,"motion").get(frame)).setStyle(DiscMotionStyle.JEWEL_CASE);
  var resolve=access(type,"resolveCover",Object.class);var owned=field(type,"ownedCover");
  var begin=access(type,"beginPacing",String.class,long.class,long.class);
  var refresh=access(type,"maintainCaseCd",GeneratedCdRaster.class,GeneratedCdRaster.Key.class,
     LocalDiscService.class,String.class,boolean.class);
  var submit=access(type,"drawPreparedCd",GeneratedCdRaster.class,GeneratedCdRaster.Key.class,
     DrawScope.class,float.class,float.class,float.class);
  var painter=Class.forName(HostCompatibility.current().painter()).getDeclaredConstructor(Bitmap.class);
  painter.setAccessible(true);
  var messages=new CopyOnWriteArrayList<String>();
  var playing=new AtomicReference<>(TRACK);
  var folder=Files.createTempDirectory("case-cd-handoff");
  var custom=folder.resolve("cd.png");var song=folder.resolve("track.wav");
  try(var src1=new Bitmap();var src2=new Bitmap();var src3=new Bitmap();
      var cache=new GeneratedCdRaster(messages::add);
      var service=new LocalDiscService<DiscImage>(playing::get,DiscImage.decoder(),()->{},text->{})){
   field(plugin.getClass(),"generatedCdRaster").set(plugin,cache);
   for(var bitmap:new Bitmap[]{src1,src2,src3}){
    check(bitmap.allocN32Pixels(1024,1024,false),"source allocation");
    bitmap.erase(bitmap==src3?NEXT:FIRST);
   }
   try(var a=(AutoCloseable)painter.newInstance(src1);var b=(AutoCloseable)painter.newInstance(src2);
       var c=(AutoCloseable)painter.newInstance(src3)){
    check(resolve.invoke(frame,a)==a,"initial capture");
    var k1=key((DiscImage)owned.get(frame),trial);
    cache.prepare(k1);await(cache,k1,messages,1);
    check((boolean)submit.invoke(frame,cache,k1,scope,310f,310f,551f),"initial miss");
    check(resolve.invoke(frame,b)==b,"replaced painter");
    var k2=key((DiscImage)owned.get(frame),trial);
    check(!k1.equals(k2)&&!cache.requested(k1)&&!cache.requested(k2),"retire old identity");
    refresh.invoke(frame,cache,k2,service,TRACK,true);
    check(!cache.requested(k2),"do not race local artwork lookup");
    service.poll();
    refresh.invoke(frame,cache,k2,service,"other-track",true);
    refresh.invoke(frame,cache,k1,service,TRACK,true);
    check(!cache.requested(k1)&&!cache.requested(k2),"stale key or track");
    // Prevent publication during this draw. The first pass must fall back without blocking.
    synchronized(cache){
     refresh.invoke(frame,cache,k2,service,TRACK,true);
     check(cache.requested(k2),"missing replacement request");
     check(!(boolean)submit.invoke(frame,cache,k2,scope,310f,310f,551f),"stale print");
    }
    await(cache,k2,messages,2);
    refresh.invoke(frame,cache,k2,service,TRACK,false);
    check(!(boolean)submit.invoke(frame,cache,k2,scope,310f,310f,551f),"must not switch during travel");
    begin.invoke(frame,"ENTER",3L,System.nanoTime());
    check((boolean)submit.invoke(frame,cache,k2,scope,310f,310f,551f),"ENTER missed late raster");
    begin.invoke(frame,"OPEN",4L,System.nanoTime());
    class Print implements RootRenderer.Disc {
     int hits,hidden;
     public boolean draw(DrawScope s,float x,float y,float d){return false;}
     public boolean roundedCd(){return k2.round();}
     public boolean drawCoverCd(DrawScope s,float x,float y,float d){
      try{
       check((boolean)submit.invoke(frame,cache,k2,s,x,y,d),"direct pass in "+trial);
       hits++;return true;
      }catch(ReflectiveOperationException e){throw new AssertionError(e);}
     }
     public void coveredMount(){hidden++;}
    }
    var print=new Print();
    try(var stock=new JewelCaseMaterial(Packaging.JEWEL,true);var renderer=new JewelCaseRenderer(stock,true,true)){
     renderer.useTrial(trial);prepare(renderer);
     int depth=surface.getCanvas().getSaveCount();
     for(int i=0;i<POSES.length;i++){
      if(i==14)begin.invoke(frame,"CLOSE",5L,System.nanoTime());
      refresh.invoke(frame,cache,k2,service,TRACK,false);
      var view=JewelCaseHinge.assemble(JewelCaseOrbit.HOME,POSES[i],0);
      surface.getCanvas().clear(background);
      renderer.drawSpread(scope,cover,print,layer,layout,1,0,view,box,area,null,false,0,
        Style.CD,VinylColor.BLUE,ReelColor.SILVER,album,item,-1,false,false,false,0,11,null);
      check((renderer.trialFlags()&FrameTrace.CD_FALLBACK)==0,"trial fallback");
      check(depth==surface.getCanvas().getSaveCount(),"unbalanced frame");
     }
     check(print.hits>0&&print.hidden>0&&print.hits+print.hidden==POSES.length,
       "wrong number of draws "+print.hits+" hidden "+print.hidden);
    }
    var observe=access(type,"observe",String.class,DiscSettings.AlbumKey.class);
    playing.set("next-track");observe.invoke(frame,playing.get(),null);
    check(owned.get(frame)==null&&field(type,"pendingCover").get(frame)==k2.cover(),"pending pixels");
    service.poll();
    refresh.invoke(frame,cache,k1,service,playing.get(),true);
    check(!cache.requested(k1),"stale while waiting");
    check(resolve.invoke(frame,c)==c,"different pixels");
    var k3=key((DiscImage)owned.get(frame),trial);
    check(!cache.ready(k2)&&!cache.requested(k3),"previous image retained");
    synchronized(cache){
     refresh.invoke(frame,cache,k3,service,playing.get(),true);
     check(!(boolean)submit.invoke(frame,cache,k3,scope,310f,310f,551f),"different cover stale print");
    }
    await(cache,k3,messages,3);
    refresh.invoke(frame,cache,k3,service,playing.get(),true);
    surface.getCanvas().clear(0);
    check((boolean)submit.invoke(frame,cache,k3,scope,310f,310f,551f),"flat draw never recovered");
    try(var snap=surface.makeImageSnapshot();var out=Bitmap.Companion.makeFromImage(snap)){
     check(out.getColor(170,310)==NEXT,"wrong cover pixels");
    }
    Files.write(song,new byte[]{1,2,3});
    try(var png=getClass().getResourceAsStream("/cd-material/hub.png")){
     Files.copy(png,custom);
    }
    playing.set(song.toString());observe.invoke(frame,playing.get(),null);service.poll();
    check("cd.png".equals(service.artworkStatus(playing.get()).fileName()),"local image not found");
    check(resolve.invoke(frame,a)==a,"custom track cover missing");
    var k4=key((DiscImage)owned.get(frame),trial);
    refresh.invoke(frame,cache,k4,service,playing.get(),true);
    check(!cache.requested(k3)&&!cache.requested(k4)&&messages.size()==3,"local CD overwritten");
    access(type,"clearCover").invoke(frame);
    check(owned.get(frame)==null&&!cache.requested(k4),"cover not released");
    System.out.println("PASS "+trial+" painter handoff, ENTER hit, swing hits="+print.hits
        +" hidden="+print.hidden+" direct=0, song switch, fresh pixels, local priority, release");
   }
  }finally{
   plugin.stop();
   Files.deleteIfExists(custom);Files.deleteIfExists(song);Files.deleteIfExists(folder);
  }
 }
}
