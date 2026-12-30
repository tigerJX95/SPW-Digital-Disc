package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Drive actual page and viewer commands at the two RC22 timer boundaries. */
public final class CaseLidBoundaryTest {
 static final long MS=1_000_000L;
 final LidSpinSequenceTest h;
 final DiscTransition motion;
 final DiscSpeed speed;
 CaseLidBoundaryTest(CdPageProbePlugin plugin,DiscSettings.Packaging packaging,DiscSpeed speed)throws Exception{
  h=new LidSpinSequenceTest(plugin,packaging,speed);
  motion=(DiscTransition)value(h.frame,"motion");
  this.speed=speed;motion.setSpeed(speed);
 }
 void set(String name,Object v)throws Exception{
  var field=h.type.getDeclaredField(name);field.setAccessible(true);field.set(h.frame,v);
 }
 void pageFrame(long at)throws Exception{
  method(h.type,"advanceMotion",long.class).invoke(h.frame,at);
 }
 @SuppressWarnings("unchecked")
 void painted()throws Exception{
  ((androidx.compose.runtime.MutableState<DiscTransition.Pose>)value(h.frame,"pose")).setValue(motion.pose());
  set("drawnEntryPose",motion.pose());
 }
 void page(boolean playing,boolean fromBar,boolean coalesced)throws Exception{
  h.playing=false;h.timer();
  if(fromBar)motion.enterFromPlaybackBar();else motion.enter();
  motion.ready(h.now);
  set("suppressionApplied",true);
  if(coalesced){
   // An opening sample can round to exactly the terminal pose.
   motion.tick(h.now+=speed.duration(820*MS)-1000);
   check(motion.phase()==DiscTransition.Phase.OPENING&&motion.pose().exposed()==1,"rounded pose");
  }
  for(int i=0;i<100&&motion.entryAnimating();i++){
   painted();
   pageFrame(h.now+=20*MS);
  }
  check(motion.phase()==DiscTransition.Phase.OPEN&&h.rotation.parked(),"phase change holds rotation");
  h.playing=playing;h.timer();
  if(!coalesced){
   h.now+=500*MS;h.timer();
   check(h.rotation.parked(),"full page awaiting paint");
   h.draw(true);
  }
  long end=(long)value(h.frame,"openEnd");
  check(end!=0,"painted opening acknowledged");
  h.now=end+80*MS-1;h.timer();h.draw(true);
  check(h.rotation.parked(),"79.999999 ms still on page");
  h.now++;h.timer();check(h.rotation.spinning()==playing&&!h.rotation.parked(),"page released at 80ms");
  h.now+=40*MS;h.timer();h.draw(true);
  h.now+=200*MS;h.timer();h.draw(true);
  float painted=h.angle();
  h.now+=70*MS;h.timer();
  check((h.angle()!=painted)==playing,"unpainted page sample");
  set("suppressionApplied",false);
  AtomicInteger calls=new AtomicInteger();
  var close=method(h.type,"closeMotion",long.class,Runnable.class,boolean.class);
  close.invoke(h.frame,h.now,(Runnable)calls::incrementAndGet,true);
  close.invoke(h.frame,h.now+MS,(Runnable)calls::incrementAndGet,true);
  check(motion.closing()&&h.angle()==painted&&!h.rotation.spinning(),"return at displayed angle");
  pageFrame(h.now+32*MS);
  check((motion.pose().exposed()==1)==playing,"33ms only when spinning");
  if(playing){
   pageFrame(h.now+33*MS);
   check(motion.pose().exposed()==1,"no elapsed time at hold boundary");
  }
  pageFrame(h.now+50*MS);
  check(motion.pose().exposed()<1&&h.angle()==painted,"return motion without spin");
  pageFrame(h.now+2_000*MS);pageFrame(h.now+3_000*MS);
  check(motion.finished()&&calls.get()==1&&value(h.frame,"fold")==null,"return completes exactly once");
 }
 void viewer()throws Exception{
  h.draw(true);h.command("showOrbit",true);
  h.advanceHeld(h.angle(),false);
  h.command("toggleHinge",true);
  for(int i=0;i<60&&h.moving();i++){h.tick();h.draw(true);}
  check((long)value(h.frame,"openEnd")!=0,"viewer awaiting spin");
  h.now+=40*MS;h.command("toggleHinge",false);h.tick();h.draw(true);
  check(h.read("orbitLift")<1,"no 33 ms when closing during hold");
  h.command("toggleHinge",true);
  for(int i=0;i<60&&h.moving();i++){h.tick();h.draw(true);}
  h.now+=50*MS;h.timer();check(h.rotation.parked(),"old release cancelled on reversal");
  method(h.type,"observe",String.class,DiscSettings.AlbumKey.class).invoke(h.frame,"track B",null);
  h.now+=50*MS;h.timer();
  check(h.rotation.parked()&&(long)value(h.frame,"openEnd")==0,"old paint cancelled on switch");
  h.draw(true);h.now+=900*MS;float parked=h.angle();h.timer();
  check(h.rotation.spinning()&&h.angle()==parked,"late timer cannot replay hidden motion");
  h.now+=100*MS;h.timer();h.draw(true);
  h.command("toggleHinge",false);h.tick();h.draw(true);
  check(h.read("orbitLift")==1,"20 ms hold on close");
  h.command("toggleDisc",true);
  for(int i=0;i<100&&h.moving();i++){h.tick();h.draw(true);}
  check(h.read("discTravel")==1&&h.read("orbitLift")==1&&h.rotation.spinning(),"take cancels stale close");
  h.command("toggleHinge",false);
  h.advanceHeld(h.angle(),false);
  h.command("toggleHinge",true);
  for(int i=0;i<60&&h.moving();i++){h.tick();h.draw(true);}
  h.command("showOrbit",false);
  h.advanceHeld(h.angle(),true);
  check(h.read("orbitTravel")==0&&h.rotation.spinning(),"exit during 80 ms re-arms only at booklet");
  method(h.type,"restoreNative").invoke(h.frame);
  check(!h.rotation.spinning()&&!h.rotation.parked()&&(long)value(h.frame,"openEnd")==0,"no state on teardown");
 }
 public static void main(String[] args)throws Exception{
  // A 50 ms first draw includes 33 ms hold. The later 31 ms interval
  // is the maximum active one, not 50 minus 33.
  long t=5_000*MS;
  var orbit=new JewelCaseOrbit.Timing("ENTER",t);
  orbit.afterHold(t+33*MS);
  var page=new EntryTiming.CaseReturn(t,t+33*MS);
  for(int i:new int[]{50,81}){
   orbit.paint(t+i*MS,MS,"LID");
   page.paint(t+i*MS,MS,new DiscTransition.Pose(1,1,0));
  }
  check(orbit.completed(false).contains("maxGapUs=50000")&&orbit.context().contains("activeGapUs=31000"),"raw and moving gaps");
  check(page.summary().contains("maxPaintGapUs=50000")&&page.summary().contains("activeGapUs=31000"),"raw and moving return gaps");
  var dir=Files.createTempDirectory("rc22-lid-");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",dir.resolve("test.spmod").toString(),"1.20.0",Channel.Steam));
  var writer=(ExecutorService)value(plugin,"logWriter");
  try{
   for(var pack:DiscSettings.Packaging.values())for(var speed:DiscSpeed.values()){
    for(boolean playing:new boolean[]{false,true})for(boolean bar:new boolean[]{false,true})
     new CaseLidBoundaryTest(plugin,pack,speed).page(playing,bar,false);
    new CaseLidBoundaryTest(plugin,pack,speed).page(true,false,true);
    new CaseLidBoundaryTest(plugin,pack,speed).viewer();
    writer.submit(()->{}).get(10,TimeUnit.SECONDS);
   }
   var lines=Files.readAllLines(dir.resolve("cd-sample.log"));
   check(lines.stream().filter(l->l.contains("phase=RAMP_END ")&&l.contains("maxGapUs=200000")).count()==12,"separate 240ms ramp sample");
   check(lines.stream().filter(l->l.contains("action=RETURN ")&&l.contains("phase=CLOSE_END ")).count()==30,"completed page folds");
   System.out.println("PASS 30 page sequences + 6 viewer interruption sequences, both packages, 3 speeds, coalesced endpoint, pause, navigation, late tick and ramp log");
  }finally{
   writer.shutdown();writer.awaitTermination(5,TimeUnit.SECONDS);
   Files.deleteIfExists(dir.resolve("cd-sample.log"));Files.deleteIfExists(dir);
  }
 }
}
