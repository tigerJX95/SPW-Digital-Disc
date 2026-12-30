package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.lang.reflect.Method;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import static io.github.tigerjx95.spwcdprobe.OwnedCoverTest.*;

/** Exercise the actual frame's request gate and per-action print choice with owned Skia images. */
public final class GeneratedCdRecoveryNativeTest {
 private static Method method(Class<?> type,String name,Class<?>... sig)throws Exception{
  var m=type.getDeclaredMethod(name,sig);m.setAccessible(true);return m;
 }
 private static void await(LinkedBlockingQueue<String> log,String message)throws Exception{
  var line=log.poll(10,TimeUnit.SECONDS);
  check(line!=null&&line.contains(message),"expected "+message+", got "+line);
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  ComposeHostBindings.verifyRasterSize();
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.MS));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  String track="generated-track";
  var now=new AtomicLong(1);
  var log=new LinkedBlockingQueue<String>();
  var maintain=method(type,"maintainCaseCd",GeneratedCdRaster.class,GeneratedCdRaster.Key.class,
      LocalDiscService.class,String.class,boolean.class);
  var draw=method(type,"drawPreparedCd",GeneratedCdRaster.class,GeneratedCdRaster.Key.class,
      DrawScope.class,float.class,float.class,float.class);
  try(var scene=new CasePackagingTest(320);
      var service=new LocalDiscService<DiscImage>(()->track,DiscImage.decoder(),()->{},s->{});
      var cache=new GeneratedCdRaster(log::add,now::get)){
   field(type,"observedSong").set(frame,track);
   field(type,"ownedCover").set(frame,scene.art);
   var key=GeneratedCdRaster.Key.of(scene.art,null,1,260,null);
   service.poll();
   cache.prepare(key);
   await(log,"origin=HIDDEN");
   check((boolean)draw.invoke(frame,cache,key,scene.scope,160f,160f,260f),"initial raster");
   // Drop the draw target to exercise real Print.draw() failure and the live fallback signal.
   check(!(boolean)draw.invoke(frame,cache,key,null,160f,160f,260f),"draw fallback");
   await(log,"stage=DRAW");
   now.addAndGet(4_999_999_999L);
   for(int i=0;i<100;i++)maintain.invoke(frame,cache,key,service,track,true);
   now.incrementAndGet();
   maintain.invoke(frame,cache,key,service,track,false);
   check(!cache.requested(key)&&log.isEmpty(),"no retry while moving");
   synchronized(cache){
    maintain.invoke(frame,cache,key,service,track,true);
    check(cache.requested(key)&&!cache.ready(key),"stable frame resubmitted without waiting");
   }
   await(log,"origin=VISIBLE");
   maintain.invoke(frame,cache,key,service,track,false);
   check(!(boolean)draw.invoke(frame,cache,key,scene.scope,160f,160f,260f),"no mid-travel switch");
   maintain.invoke(frame,cache,key,service,track,true);
   check((boolean)draw.invoke(frame,cache,key,scene.scope,160f,160f,260f),"stable frame adopted retry");
   check(!cache.recovering(key)&&log.isEmpty(),"no duplicate retry");
   cache.release(scene.art);
   check(!cache.requested(key)&&!cache.ready(key),"retire source");
   field(type,"ownedCover").set(frame,null);
  }finally{plugin.stop();}
  System.out.println("PASS generated CD native submission fallback, frame retry at 5 seconds, stationary adoption and release");
 }
}
