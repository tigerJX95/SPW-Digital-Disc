package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.BroadcastFrameClock;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import kotlin.ResultKt;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import static io.github.tigerjx95.spwcdprobe.DiscTransition.Phase.*;

final class EntryTimingTest {
 public static void main(String[] args)throws Exception{
  var series=new EntryTiming.Series();
  var timing=series.begin(ms(100));
  timing.clock(ms(102));
  timing.handoff(ms(7));
  timing.handoff(ms(2));
  timing.clock(ms(142));
  timing.paint(WAITING,ms(150),ms(16),ms(4));
  timing.clock(ms(156));
  timing.paint(WAITING,ms(180),ms(3),ms(1));
  timing.clock(ms(186));
  timing.drawRequested();
  timing.paint(COVER,ms(196),ms(2),ms(1));
  timing.clock(ms(202));
  timing.hostFrame(ms(202));
  timing.hostFrame(ms(237));
  timing.drawRequested();
  timing.drawRequested();
  timing.discReflection(ms(237));
  timing.discReflection(ms(252));
  timing.paint(OPENING,ms(237),ms(3),ms(2));
  timing.clock(ms(243));
  timing.paint(OPEN,ms(253),ms(1),ms(1));
  String line=timing.summary(2);
  for(String expected:new String[]{
      "entry=2 draws=5 firstPaintAfterUs=50000",
      "maxPaintGapUs=41000 gapPhase=OPENING gapAtUs=137000 paintGaps25ms=1",
      "maxClockGapUs=41000 clockGapAtUs=143000 clockGaps25ms=2",
      "maxHandoffUs=7000 maxCanvasUs=16000 maxReflectionUs=4000",
      "drawRequests=3 coverGapUs=16000 openingGapUs=41000 openGapUs=16000 handoffPasses=2",
      "hostFrames=2 hostFrameGapUs=35000 discMirrorAtUs=137000"
  }){
   if(!line.contains(expected))throw new AssertionError(line);
  }
  if(!series.complete(timing).contains("entry=1"))throw new AssertionError("first completed entry");
  var old=series.begin(ms(300));
  int revision=series.restart();
  if(series.complete(old)!=null)throw new AssertionError("in-flight entry from the old style cannot consume the new sample");
  for(int i=1;i<=2;i++){
   var entry=series.begin(ms(300+i));
   entry.paint(OPEN,ms(400+i),ms(1),0);
   var next=series.complete(entry);
   if(!next.contains("entry="+i+" ")||!next.contains("series="+revision+" "))throw new AssertionError(next);
  }
  if(series.begin(ms(500))!=null)throw new AssertionError("two paired entries are sufficient");
  series.restart();
  if(series.begin(ms(600))==null)throw new AssertionError("a subsequent style change must rearm the timing");
  verifyComposeFrames();
  verifyTimerHandoff();
  verifyHoverClock();
  System.out.println("PASS: entry timing reports the largest draw and clock gaps independently");
 }

 private static void verifyHoverClock()throws Exception{
  javax.swing.SwingUtilities.invokeAndWait(()->{
   try{
    var plugin=new CdPageProbePlugin(new com.xuncorp.spw.workshop.api.PluginContext(
        "test","1.14.0",".","1.19.3",com.xuncorp.spw.workshop.api.Channel.MS));
    field(plugin,"running").setBoolean(plugin,true);
    var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
    var constructor=type.getDeclaredConstructors()[0];
    constructor.setAccessible(true);
    var frame=constructor.newInstance(plugin);
    @SuppressWarnings("unchecked") var ready=(androidx.compose.runtime.MutableState<Boolean>)field(frame,"ready").get(frame);
    @SuppressWarnings("unchecked") var painter=(androidx.compose.runtime.MutableState<Object>)field(frame,"passPainter").get(frame);
    var request=(androidx.compose.runtime.State<?>)field(frame,"hoverFrameRequest").get(frame);
    var tilt=(androidx.compose.runtime.State<?>)field(frame,"coverTilt").get(frame);
    ready.setValue(true);
    painter.setValue(new Object());
    var motion=(DiscTransition)field(frame,"motion").get(frame);
    motion.trackChanged();motion.trackReady(ms(1));motion.tick(ms(701));
    var hover=(CoverHover)field(frame,"coverHover").get(frame);
    hover.bounds(0,0,400,400);
    var pointer=type.getDeclaredMethod("moveCoverPointer",long.class);pointer.setAccessible(true);
    var leave=type.getDeclaredMethod("leaveCoverPointer");leave.setAccessible(true);
    var timer=type.getDeclaredMethod("advanceCoverHover",long.class);timer.setAccessible(true);
    var drive=type.getDeclaredMethod("driveHoverFrames",Object.class,Continuation.class);drive.setAccessible(true);
    var sample=type.getDeclaredMethod("sampleCoverHover",long.class);sample.setAccessible(true);

    pointer.invoke(frame,RootRenderer.pack(200,200));
    if(request.getValue()!=null)throw new AssertionError("a stationary center does not request frames");
    pointer.invoke(frame,RootRenderer.pack(350,50));
    Object first=request.getValue();
    if(first==null)throw new AssertionError("pointer movement requests deferred drawing");
    var entering=tilt.getValue();
    long last=field(frame,"lastHoverFrame").getLong(frame);
    timer.invoke(frame,last+ms(16));
    if(tilt.getValue()!=entering)throw new AssertionError("timer leaves the healthy Compose clock in charge");
    var clock=new BroadcastFrameClock();
    drive.invoke(frame,first,new Completion(clock));
    clock.sendFrame(System.nanoTime());
    var drawn=(CoverHover.Tilt)tilt.getValue();
    if(drawn.x()<=0||drawn.y()>=0||!clock.getHasAwaiters())throw new AssertionError("Compose advances the pointer tilt");
    last=field(frame,"lastHoverFrame").getLong(frame);
    timer.invoke(frame,last+ms(24));
    if(tilt.getValue()!=drawn)throw new AssertionError("the timer cannot advance a healthy Compose burst");

    leave.invoke(frame);
    if(request.getValue()!=first)throw new AssertionError("pointer updates share the active frame loop");
    for(int step=1;step<=44;step++)sample.invoke(frame,last+ms(step*16));
    if(request.getValue()!=null||tilt.getValue()!=CoverHover.Tilt.FLAT)
     throw new AssertionError("leaving returns to flat and releases the request");
    pointer.invoke(frame,RootRenderer.pack(40,360));
    Object second=request.getValue();
    if(second==null||second==first)throw new AssertionError("motion restarts even before the old effect is disposed");
    var beforeStale=tilt.getValue();
    clock.sendFrame(System.nanoTime());
    if(clock.getHasAwaiters()||tilt.getValue()!=beforeStale)
     throw new AssertionError("a stale Compose callback cannot draw a new request");

    drive.invoke(frame,second,new Completion(EmptyCoroutineContext.INSTANCE));
    last=field(frame,"lastHoverFrame").getLong(frame);
    timer.invoke(frame,last+ms(16));
    if(((CoverHover.Tilt)tilt.getValue()).x()>=0)throw new AssertionError("missing frame clock falls back to the timer");

    sample.invoke(frame,last+ms(650));
    pointer.invoke(frame,RootRenderer.pack(360,40));
    if(request.getValue()!=null||Math.abs(((CoverHover.Tilt)tilt.getValue()).x()-.8f)>.001f)
     throw new AssertionError("settled movement publishes the reversed pointer direction in the input callback");

    var heldTilt=tilt.getValue();
    var awaitCover=type.getDeclaredMethod("awaitCover");awaitCover.setAccessible(true);
    awaitCover.invoke(frame);
    motion.trackChanged();
    timer.invoke(frame,last+ms(670));
    if(tilt.getValue()!=heldTilt)throw new AssertionError("waiting for a track cover preserves the visible cover tilt");
    motion.trackReady(last+ms(680));
    timer.invoke(frame,last+ms(700));
    if(tilt.getValue()!=heldTilt)throw new AssertionError("outgoing and incoming overlays share the held cover tilt");
    motion.tick(last+ms(1380));

    var reset=type.getDeclaredMethod("resetCoverHover");reset.setAccessible(true);
    reset.invoke(frame);
    hover.bounds(0,0,400,400);
    pointer.invoke(frame,RootRenderer.pack(355,40));
    Object third=request.getValue();
    var stalled=new BroadcastFrameClock();
    drive.invoke(frame,third,new Completion(stalled));
    last=field(frame,"lastHoverFrame").getLong(frame);
    timer.invoke(frame,last+ms(80));
    drawn=(CoverHover.Tilt)tilt.getValue();
    stalled.sendFrame(System.nanoTime());
    if(drawn.x()<=0||tilt.getValue()!=drawn||stalled.getHasAwaiters())
     throw new AssertionError("a stalled Compose clock yields exclusively to the timer");
    reset.invoke(frame);
    if(request.getValue()!=null||tilt.getValue()!=CoverHover.Tilt.FLAT)
     throw new AssertionError("clearing a cover cancels hover and its pending redraw");
   }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
  });
  System.out.println("PASS: on-demand Compose hover frames, idle release, stale-frame rejection and exclusive timer fallback");
 }

 private static void verifyTimerHandoff()throws Exception{
  javax.swing.SwingUtilities.invokeAndWait(()->{
   try{
    var plugin=new CdPageProbePlugin(new com.xuncorp.spw.workshop.api.PluginContext(
        "test","1.12.0",".","1.19.3",com.xuncorp.spw.workshop.api.Channel.MS));
    field(plugin,"running").setBoolean(plugin,true);
    var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
    var constructor=type.getDeclaredConstructors()[0];constructor.setAccessible(true);
    var frame=constructor.newInstance(plugin);
    var coords=androidx.compose.ui.layout.LayoutCoordinates.class;
    field(frame,"widgetRoot").set(frame,java.lang.reflect.Proxy.newProxyInstance(coords.getClassLoader(),
        new Class<?>[]{coords},(object,method,args)->true));
    field(frame,"suppressionApplied").setBoolean(frame,true);
    @SuppressWarnings("unchecked") var ready=(androidx.compose.runtime.MutableState<Boolean>)field(frame,"ready").get(frame);
    ready.setValue(true);
    var motion=(DiscTransition)field(frame,"motion").get(frame);
    var timer=type.getDeclaredMethod("advanceFromTimer",long.class);timer.setAccessible(true);
    var drive=type.getDeclaredMethod("driveEntryFrames",Object.class,Continuation.class);drive.setAccessible(true);
    var drawn=field(frame,"drawnEntryPose");
    @SuppressWarnings("unchecked") var published=(androidx.compose.runtime.MutableState<DiscTransition.Pose>)field(frame,"pose").get(frame);
    long now=System.nanoTime();
    motion.enter();published.setValue(motion.pose());drawn.set(frame,motion.pose());motion.ready(now-ms(250));
    timer.invoke(frame,now);
    if(motion.phase()!=COVER||motion.pose().scale()<=DiscTransition.COVER_START_SCALE||motion.pose().exposed()!=0)
     throw new AssertionError("timer begins at the cover pose without skipping ahead when the first host callback is late");
    var clock=new BroadcastFrameClock();
    var request=(androidx.compose.runtime.MutableState<?>)field(frame,"entryFrameRequest").get(frame);
    var oldClock=new BroadcastFrameClock();
    var firstRequest=request.getValue();
    drive.invoke(frame,firstRequest,new Completion(oldClock));
    var visibility=type.getDeclaredMethod("syncVisibility",boolean.class);
    visibility.setAccessible(true);
    visibility.invoke(frame,true);
    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    now=System.nanoTime();
    drawn.set(frame,motion.pose());motion.ready(now-ms(250));
    timer.invoke(frame,now);
    var nextRequest=request.getValue();
    if(nextRequest==null||nextRequest==firstRequest)throw new AssertionError("reopened sheet requires its own clock");
    drive.invoke(frame,nextRequest,new Completion(clock));
    clock.sendFrame(System.nanoTime());
    long before=field(frame,"lastEntryFrame").getLong(frame);
    oldClock.sendFrame(System.nanoTime());
    if(oldClock.getHasAwaiters()||field(frame,"entryClockOwner").get(frame)!=nextRequest||
        before!=field(frame,"lastEntryFrame").getLong(frame))
     throw new AssertionError("a late frame from the previous opening must release without advancing the new one");
    clock.sendFrame(System.nanoTime());
    if(field(frame,"entryClockOwner").get(frame)==null)throw new AssertionError("native frame owns animation");
    long last=field(frame,"lastEntryFrame").getLong(frame);
    var pose=motion.pose();
    timer.invoke(frame,last+ms(100));
    if(!motion.pose().equals(pose))throw new AssertionError("timer cannot advance a native-owned animation");
    drawn.set(frame,pose);
    timer.invoke(frame,last+ms(510));
    if(field(frame,"entryClockOwner").get(frame)!=null||motion.pose().scale()<=pose.scale())
     throw new AssertionError("a stalled host clock must yield to the timer");
    clock.sendFrame(System.nanoTime());
    if(clock.getHasAwaiters())throw new AssertionError("timed-out effect must stop");

    // Open a fresh case presentation and exercise the return clock separately.
    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    now=System.nanoTime();
    motion.ready(now-ms(900));motion.tick(now);
    motion.close(now,()->{},true,true);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    timer.invoke(frame,now);
    Object returnRequest=request.getValue();
    if(returnRequest==null)throw new AssertionError("a closing case requests native frames");
    var returnClock=new BroadcastFrameClock();
    drive.invoke(frame,returnRequest,new Completion(returnClock));
    returnClock.sendFrame(System.nanoTime());
    last=field(frame,"lastEntryFrame").getLong(frame);
    pose=motion.pose();
    timer.invoke(frame,last+ms(48));
    if(field(frame,"entryClockOwner").get(frame)!=returnRequest||!motion.pose().equals(pose))
     throw new AssertionError("the timer does not compete with the active closing frame clock");
    timer.invoke(frame,last+ms(96));
    if(field(frame,"entryClockOwner").get(frame)!=null||motion.pose().exposed()>=pose.exposed())
     throw new AssertionError("a closing case resumes on the timer when host frames stall");
    returnClock.sendFrame(System.nanoTime());
    if(returnClock.getHasAwaiters())throw new AssertionError("a superseded closing clock releases its callback");

    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    now=System.nanoTime();
    motion.ready(now-ms(900));motion.tick(now);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    var showOrbit=type.getDeclaredMethod("showOrbit",boolean.class);showOrbit.setAccessible(true);
    showOrbit.invoke(frame,true);
    field(frame,"orbitFrameTime").setLong(frame,now-ms(16));
    var orbitTravel=(androidx.compose.runtime.State<?>)field(frame,"orbitTravel").get(frame);
    timer.invoke(frame,now);
    Object orbitRequest=request.getValue();
    if(orbitRequest==null||(Float)orbitTravel.getValue()<=0)
     throw new AssertionError("the viewer starts on the timer and asks for host frames");
    var orbitClock=new BroadcastFrameClock();
    drive.invoke(frame,orbitRequest,new Completion(orbitClock));
    orbitClock.sendFrame(System.nanoTime());
    last=field(frame,"lastEntryFrame").getLong(frame);
    float beforeStall=(Float)orbitTravel.getValue();
    timer.invoke(frame,last+ms(48));
    if(field(frame,"entryClockOwner").get(frame)!=orbitRequest||(Float)orbitTravel.getValue()!=beforeStall)
     throw new AssertionError("360-degree motion advances only on the active host clock");
    timer.invoke(frame,last+ms(140));
    float recovered=(Float)orbitTravel.getValue();
    if(field(frame,"entryClockOwner").get(frame)!=null||recovered<=beforeStall
        ||recovered-beforeStall>.069f)
     throw new AssertionError("a long viewer frame continues on the timer with a bounded step");
    orbitClock.sendFrame(System.nanoTime());
    if(orbitClock.getHasAwaiters()||(Float)orbitTravel.getValue()!=recovered)
     throw new AssertionError("late viewer callbacks cannot advance the fallback position again");
    showOrbit.invoke(frame,false);
    if((Float)orbitTravel.getValue()!=recovered)throw new AssertionError("reversal starts from the visible viewer position");
    timer.invoke(frame,field(frame,"orbitFrameTime").getLong(frame)+ms(16));
    if((Float)orbitTravel.getValue()>=recovered)throw new AssertionError("return progresses after the reversal");

   }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
  });
  System.out.println("PASS: source-ready timer start, exclusive Compose handoff, stalled-clock recovery and 360-degree reversal");
 }

 private static java.lang.reflect.Field field(Object instance,String name)throws ReflectiveOperationException{
  var field=instance.getClass().getDeclaredField(name);
  field.setAccessible(true);
  return field;
 }

 private static void verifyComposeFrames(){
  var clock=new BroadcastFrameClock();
  var completion=new Completion(clock);
  var frames=new AtomicInteger();
  var finished=new AtomicInteger();
  Object result=ComposeEntryFrames.run(completion,()->frames.incrementAndGet()<3,finished::incrementAndGet,
      error->{throw new AssertionError(error);});
  if(result!=IntrinsicsKt.getCOROUTINE_SUSPENDED()||!clock.getHasAwaiters())throw new AssertionError("wait for a native frame");
  for(int frame=1;frame<=3;frame++){
   clock.sendFrame(ms(frame*16));
   if(frames.get()!=frame||clock.getHasAwaiters()!=(frame<3))throw new AssertionError("exactly one step per native frame");
  }
  if(finished.get()!=1||completion.result!=Unit.INSTANCE)throw new AssertionError("finish once after the last frame");

  var unavailable=new Completion(EmptyCoroutineContext.INSTANCE);
  result=ComposeEntryFrames.run(unavailable,()->{throw new AssertionError("missing clock must leave the timer in control");},
      ()->{},error->{throw new AssertionError(error);});
  if(result!=Unit.INSTANCE||unavailable.result!=null)throw new AssertionError("no suspension without a clock");

  var cancelledClock=new BroadcastFrameClock();
  var cancelled=new Completion(cancelledClock);
  ComposeEntryFrames.run(cancelled,()->{throw new AssertionError("cancelled view must not advance");},
      finished::incrementAndGet,error->{throw new AssertionError(error);});
  cancelledClock.cancel(new CancellationException("view disposed"));
  try{ResultKt.throwOnFailure(cancelled.result);throw new AssertionError("cancellation must reach the composition");}
  catch(CancellationException expected){if(finished.get()!=2)throw new AssertionError("cancellation releases the clock");}
  System.out.println("PASS: Compose frame callbacks are one-shot, rescheduled per frame and released on cancellation");
 }

 private static final class Completion implements Continuation<Unit>{
  private final CoroutineContext context;
  Object result;
  Completion(CoroutineContext context){this.context=context;}
  public CoroutineContext getContext(){return context;}
  public void resumeWith(Object result){this.result=result;}
 }

 private static long ms(long value){return value*1_000_000L;}
}
