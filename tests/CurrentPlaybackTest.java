package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

public class CurrentPlaybackTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}

 private static Field field(String name)throws Exception{
  var field=CdPageProbePlugin.class.getDeclaredField(name);field.setAccessible(true);return field;
 }

 private static Method method(String name)throws Exception{
  var method=CdPageProbePlugin.class.getDeclaredMethod(name);method.setAccessible(true);return method;
 }

 public static void main(String[] args)throws Exception{
  var first=BookletQueueTest.item("one",1);
  var plugin=new CdPageProbePlugin(new PluginContext("test","test",Files.createTempDirectory("spw-sampler").toString(),"1.20.0",Channel.Steam));
  var started=new CountDownLatch(1);
  var release=new CountDownLatch(1);
  try(var playback=new CurrentPlayback(()->{
   check(!SwingUtilities.isEventDispatchThread(),"Workshop lookup runs on a background thread");
   started.countDown();
   try{release.await();}
   catch(InterruptedException interrupted){throw new IllegalStateException(interrupted);}
   return first;
  })){
   field("running").setBoolean(plugin,true);
   field("coverStatusAttempted").setBoolean(plugin,true);
   field("currentPlayback").set(plugin,playback);
   playback.start();
   check(started.await(3,TimeUnit.SECONDS),"sampler entered blocking Workshop query");

   var clock=method("animateFrames");
   var observe=method("observeSources");
   var render=method("discPlayback");
   var painting=new FutureTask<>(()->{
    observe.invoke(plugin);clock.invoke(plugin);
    check(render.invoke(plugin)==null,"rendering can run while first query is still blocked");
    return null;
   });
   SwingUtilities.invokeLater(painting);
   painting.get(3,TimeUnit.SECONDS);
   release.countDown();
   long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
   while(!playback.latest().available()&&System.nanoTime()<limit)Thread.sleep(5);
   check(render.invoke(plugin)==first,"next frame consumes the published track");
  }finally{release.countDown();}

  var step=new java.util.concurrent.atomic.AtomicInteger();
  try(var playback=new CurrentPlayback(()->switch(step.getAndIncrement()){
   case 0 -> first;
   case 1 -> throw new IllegalStateException("query failed");
   default -> null;
  })){
   playback.sample();playback.sample();
   check(!playback.latest().available()&&playback.latest().item()==first,"failure retains last good track");
   playback.sample();
   check(playback.latest().available()&&playback.latest().item()==null,"successful empty query clears the old track");
  }
  System.out.println("PASS: animation and rendering complete while Workshop lookup is blocked, retained track and empty result");
 }
}
