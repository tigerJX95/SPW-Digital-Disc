package io.github.tigerjx95.spwcdprobe;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicInteger;
import androidx.compose.runtime.MutableState;
import androidx.compose.runtime.snapshots.*;
import com.xuncorp.spw.workshop.api.*;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;
public class ObservableHandoffTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception{
  var observer=new SnapshotStateObserver(callback->{callback.invoke();return Unit.INSTANCE;});observer.start();
  Object[] oldPlain={null};AtomicInteger oldRefresh=new AtomicInteger();Object oldScope=new Object();
  observer.observeReads(oldScope,s->{oldRefresh.incrementAndGet();return Unit.INSTANCE;},()->{if(oldPlain[0]==null)return Unit.INSTANCE;return Unit.INSTANCE;});
  oldPlain[0]=new Object();Snapshot.Companion.sendApplyNotifications();
  check(oldRefresh.get()==0,"old plain handoff never invalidates an empty cached draw");observer.clear(oldScope);
  var plugin=new CdPageProbePlugin(new PluginContext("test","0.4.9.8",".","1.19.0",Channel.MS));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);Object frame=ctor.newInstance(plugin);
  var field=type.getDeclaredField("passPainter");field.setAccessible(true);MutableState<Object> source=(MutableState<Object>)field.get(frame);
  Snapshot.Companion.notifyObjectsInitialized();Snapshot.Companion.sendApplyNotifications();
  Object nativeScope=new Object(),canvasScope=new Object();AtomicInteger nativeRefresh=new AtomicInteger(),canvasRefresh=new AtomicInteger();
  Function1<Object,Unit> nativeChanged=s->{nativeRefresh.incrementAndGet();return Unit.INSTANCE;};
  Function1<Object,Unit> canvasChanged=s->{canvasRefresh.incrementAndGet();return Unit.INSTANCE;};
  Runnable recordDraws=()->{
   observer.observeReads(nativeScope,nativeChanged,()->{source.getValue();return Unit.INSTANCE;});
   observer.observeReads(canvasScope,canvasChanged,()->{Object p=source.getValue();if(p==null)return Unit.INSTANCE;return Unit.INSTANCE;});
  };
  recordDraws.run();source.setValue(new Object());Snapshot.Companion.sendApplyNotifications();
  check(nativeRefresh.get()==1&&canvasRefresh.get()==1,"initial null-to-ready wakes both native and custom cached draws");
  for(int i=0;i<100;i++){
   recordDraws.run();source.setValue(null);Snapshot.Companion.sendApplyNotifications();
   int n=nativeRefresh.get(),c=canvasRefresh.get();
   recordDraws.run();source.setValue(new Object());Snapshot.Companion.sendApplyNotifications();
   check(nativeRefresh.get()==n+1&&canvasRefresh.get()==c+1,"empty draw stays subscribed on track "+i);
  }
  verifyCaseRotation(observer,type,frame);
  observer.stop();observer.clear();
  System.out.println("PASS actual host SnapshotStateObserver reproduces old plain-field missed invalidation, then production Frame.passPainter wakes native and Canvas scopes after initial empty draw and 100 pending-to-ready track transitions");
  System.out.println("Framework invalidation regression; not a Windows SPW playback test.");
 }

 @SuppressWarnings("unchecked")
 private static void verifyCaseRotation(SnapshotStateObserver observer,Class<?> type,Object frame)throws Exception{
  var angleField=type.getDeclaredField("rotationAngle");angleField.setAccessible(true);
  var travelField=type.getDeclaredField("orbitTravel");travelField.setAccessible(true);
  var motionField=type.getDeclaredField("motion");motionField.setAccessible(true);
  var orbitField=type.getDeclaredField("orbitPose");orbitField.setAccessible(true);
  var angle=(MutableState<Float>)angleField.get(frame);
  var travel=(MutableState<Float>)travelField.get(frame);
  var orbit=(MutableState<JewelCaseOrbit.Pose>)orbitField.get(frame);
  var motion=(DiscTransition)motionField.get(frame);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  var read=type.getDeclaredMethod("discAngleForDraw",float.class);read.setAccessible(true);
  var publish=type.getDeclaredMethod("publishRotation",float.class,long.class,boolean.class);publish.setAccessible(true);
  var redraws=new AtomicInteger();
  var draw=new Object();
  Function1<Object,Unit> changed=ignored->{redraws.incrementAndGet();return Unit.INSTANCE;};
  Runnable drawCase=()->observer.observeReads(draw,changed,()->{
   try{read.invoke(frame,travel.getValue());}
   catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
   orbit.getValue();
   return Unit.INSTANCE;
  });

  long start=1_000_000_000L, step=16_000_000L;
  travel.setValue(JewelCaseOrbit.LATCH_POINT);Snapshot.Companion.sendApplyNotifications();
  drawCase.run();
  for(int tick=1;tick<=62;tick++)publish.invoke(frame,(float)tick,start+tick*step,true);
  Snapshot.Companion.sendApplyNotifications();
  check(angle.getValue()==0f&&redraws.get()==0,"hidden disc does not publish its angle");
  angle.setValue(10f);Snapshot.Companion.sendApplyNotifications();
  check(redraws.get()==0,"closed 360 drawing does not subscribe to disc rotation, including during reorientation");
  orbit.setValue(orbit.getValue().drag(10,5,500));Snapshot.Companion.sendApplyNotifications();
  check(redraws.get()==1,"rotating the actual box still redraws");
  travel.setValue(.5f);publish.invoke(frame,65f,start+65*step,true);
  Snapshot.Companion.sendApplyNotifications();drawCase.run();
  check(angle.getValue()==65f,"reopening resumes the current angle immediately");
  publish.invoke(frame,66f,start+66*step,true);
  check(angle.getValue()==66f,"transition updates stay unpaced");

  travel.setValue(0f);Snapshot.Companion.sendApplyNotifications();redraws.set(0);
  for(int tick=1;tick<=62;tick++){
   drawCase.run();
   publish.invoke(frame,(float)tick,start+(70L+tick)*step,true);
   Snapshot.Companion.sendApplyNotifications();
  }
  check(redraws.get()==31&&angle.getValue()==61f,"open case publishes roughly 30 visual angle updates per second");
  publish.invoke(frame,62f,start+133*step,false);
  check(angle.getValue()==62f,"pause sets the final angle immediately");
  motion.setStyle(DiscMotionStyle.ROLLING);
  publish.invoke(frame,70f,start+134*step,true);
  publish.invoke(frame,72f,start+135*step,true);
  check(angle.getValue()==72f,"rolling keeps its existing refresh rate");
  System.out.println("PASS production rotation publication: idle 360, live drag, unpaced transition, 31 open-case redraws and immediate pause");
 }
}
