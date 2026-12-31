package io.github.tigerjx95.spwcdprobe;
import java.util.concurrent.atomic.AtomicInteger;
import androidx.compose.runtime.MutableState;
import androidx.compose.ui.layout.LayoutCoordinates;
import java.lang.reflect.Proxy;
import com.xuncorp.spw.workshop.api.*;
public class ProductionResumeTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static Object field(Object value,String name)throws Exception{var f=value.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(value);}
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","0.4.10.2",".","1.19.0",Channel.MS));
  // The cover lead and the 700 ms eject below are specific to the slide.
  var settings=(MutableState<DiscSettings.Values>)field(plugin,"displaySettings");
  var d=settings.getValue();
  settings.setValue(new DiscSettings.Values(d.amount(),d.front(),d.rotate(),d.appearance(),d.motionSpeed(),
      d.rotationSpeed(),d.lookupOrder(),d.trimCover(),d.albumStyles(),d.albumFramings(),
      DiscMotionStyle.CLASSIC,d.packaging()));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);sync.setAccessible(true);
  var pass=(MutableState<Object>)field(frame,"passPainter");var ready=(MutableState<Boolean>)field(frame,"ready");var pending=(MutableState<Boolean>)field(frame,"trackPending");
  var retained=(MutableState<Boolean>)field(frame,"retainingReturn");var motion=(DiscTransition)field(frame,"motion");var pose=(MutableState<DiscTransition.Pose>)field(frame,"pose");
  var primary=type.getDeclaredField("enteringFromPrimary");primary.setAccessible(true);
  for(var speed:DiscSpeed.values()){
   motion.setSpeed(speed);
   primary.setBoolean(frame,true);
   sync.invoke(frame,true);
   long origin=1_000_000_000L;
   motion.ready(origin);motion.tick(origin+speed.duration(150_000_000L));
   check(motion.phase()==DiscTransition.Phase.COVER,"primary cover gets the full lead");
   sync.invoke(frame,false);sync.invoke(frame,true);
   motion.tick(origin+10_000_000_000L);
   check(motion.phase()==DiscTransition.Phase.WAITING,"bar waits for actual artwork and layout");
   motion.ready(origin);
   motion.tick(origin+speed.duration(100_000_000L)-1);
   motion.tick(origin+speed.duration(110_000_000L));
   check(motion.phase()==DiscTransition.Phase.OPENING&&motion.pose().exposed()>0,"direct return starts eject sooner");
   motion.tick(origin+speed.duration(100_000_000L)+speed.duration(700_000_000L));
   check(motion.phase()==DiscTransition.Phase.OPEN,"complete normal-speed eject");
   sync.invoke(frame,false);
  }
  motion.setSpeed(DiscSpeed.STANDARD);
  AtomicInteger navigation=new AtomicInteger();long now=1_000_000_000L;
  for(int i=0;i<100;i++){
   sync.invoke(frame,true);motion.ready(now);motion.tick(now+DiscTransition.PRIMARY_COVER_NS+DiscTransition.DISC_TRAVEL_NS);pass.setValue(new Object());ready.setValue(true);pending.setValue(true);retained.setValue(true);
   motion.close(now+1_000_000_000L,navigation::incrementAndGet);
   sync.invoke(frame,false);check(pass.getValue()==null&&!pending.getValue()&&!retained.getValue(),"collapse clears old painter and pending requests");
   check(ready.getValue(),"reused layout readiness retained; no dependence on a fresh position callback");
   motion.tick(now+3_000_000_000L);check(navigation.get()==0,"hidden scene cannot execute stale deferred return");
   sync.invoke(frame,true);check(motion.phase()==DiscTransition.Phase.WAITING&&pose.getValue().exposed()==0,"production frame arms new entry with no stale disc");
   motion.ready(now+4_000_000_000L);motion.tick(now+4_590_000_000L);float half=motion.pose().exposed();
   sync.invoke(frame,true);check(motion.pose().exposed()==half,"same-visible update does not rewind");
   sync.invoke(frame,false);now+=6_000_000_000L;
  }
  verifyMinimize(frame,type,sync);
  System.out.println("PASS production Frame visibility lifecycle: 100 collapse/resume cycles clear stale painter/pending navigation, retain layout readiness, start new entry only once and cancel hidden callbacks");
 }

 @SuppressWarnings("unchecked")
 private static void verifyMinimize(Object frame,Class<?> type,java.lang.reflect.Method sync)throws Exception{
  var secondary=type.getDeclaredField("secondary");secondary.setAccessible(true);secondary.setBoolean(frame,true);
  var nativeRoot=type.getDeclaredField("nativeRoot");nativeRoot.setAccessible(true);
  boolean[] attached={true};
  nativeRoot.set(frame,Proxy.newProxyInstance(type.getClassLoader(),new Class[]{LayoutCoordinates.class},(p,m,a)->attached[0]));
  var painted=type.getDeclaredField("paintedSpinAngle");painted.setAccessible(true);
  var hold=type.getDeclaredMethod("holdWindowPresentation",boolean.class,long.class);hold.setAccessible(true);
  var motion=(DiscTransition)field(frame,"motion");
  var rotation=(DiscRotation)field(frame,"rotation");
  var pass=(MutableState<Object>)field(frame,"passPainter");
  var angle=(MutableState<Float>)field(frame,"rotationAngle");
  for(var style:DiscMotionStyle.values()){
   long time=1_000_000_000L;
   attached[0]=true;
   sync.invoke(frame,false);sync.invoke(frame,true);
   motion.setStyle(style);motion.ready(time);motion.tick(time+2_000_000_000L);
   check(motion.phase()==DiscTransition.Phase.OPEN,"minimize test starts settled");
   var passBefore=new Object();pass.setValue(passBefore);
   rotation.reset();rotation.sample("same track",true,true,true,time);
   angle.setValue(rotation.sample("same track",true,true,true,time+4_000_000_000L));
   painted.set(frame,70f);
   check((boolean)hold.invoke(frame,true,time+4_010_000_000L)&&angle.getValue()==70f,
       "minimize holds the painted angle rather than a queued update");
   attached[0]=false;
   check((boolean)hold.invoke(frame,false,time+40_000_000_000L),"transient detachment holds previous scene after restore");
   check(motion.phase()==DiscTransition.Phase.OPEN&&pass.getValue()==passBefore,"no re-eject or painter reset on minimize");
   attached[0]=true;
   long restore=time+40_030_000_000L;
   check(!(boolean)hold.invoke(frame,false,restore),"reattachment releases the hold");
   check(rotation.sample("same track",true,true,true,restore)==70f,"first restored tick preserves the painted angle");
   float next=rotation.sample("same track",true,true,true,restore+32_000_000L);
   check(next>=70f&&next<71f,"spin resumes without catching up hidden time");
  }
  System.out.println("PASS window minimize and restore preserve the drawn disc pose and painter across all three styles");
 }
}
