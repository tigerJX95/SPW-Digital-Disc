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
  var landing=new EntryTiming.PrimaryReturn(41,ms(10));
  if(landing.firstDraw(ms(11),ms(12))!=null)throw new AssertionError("before restore");
  landing.restored(ms(13),ms(15));
  landing.restored(ms(16),ms(17));
  String record=landing.firstDraw(ms(18),ms(19));
  if(!"CASE_PRIMARY_DRAW lidId=41 bindUs=3000 restoreUs=2000 toDrawUs=3000 drawUs=1000 totalUs=9000".equals(record)
       ||landing.firstDraw(ms(21),ms(25))!=null)throw new AssertionError(record);
  landing=new EntryTiming.PrimaryReturn(42,ms(10));
  landing.restored(ms(12),ms(15));
  if(landing.firstDraw(ms(2099),ms(2100))!=null)throw new AssertionError("stale window");
  System.out.println("PASS first primary draw, exact phase boundaries, duplicate and stale suppression");
  var series=new EntryTiming.Series();
  var timing=series.begin(ms(100),true);
  timing.clock(ms(102));
  timing.handoff(ms(7));
  timing.handoff(ms(2));
  timing.clock(ms(142));
  timing.paint(WAITING,ms(150),ms(16),ms(4),0);
  timing.clock(ms(156));
  timing.paint(WAITING,ms(180),ms(3),ms(1),0);
  timing.clock(ms(186));
  timing.drawRequested();
  timing.paint(COVER,ms(196),ms(2),ms(1),0);
  timing.clock(ms(202));
  timing.hostFrame(ms(202),ms(4000));
  timing.hostFrame(ms(237),ms(4016));
  timing.drawRequested();
  timing.drawRequested();
  timing.discReflection(ms(237));
  timing.discReflection(ms(252));
  timing.paint(OPENING,ms(237),ms(3),ms(2),.243f);
  timing.clock(ms(243));
  timing.paint(OPEN,ms(253),ms(1),ms(1),1);
  String line=timing.summary(2);
  for(String expected:new String[]{
      "entry=2 draws=5 firstPaintAfterUs=50000",
      "maxPaintGapUs=41000 gapPhase=OPENING gapAtUs=137000 paintGaps25ms=1",
      "maxClockGapUs=41000 clockGapAtUs=143000 clockGaps25ms=2",
      "maxHandoffUs=7000 maxCanvasUs=16000 maxReflectionUs=4000",
      "drawRequests=3 coverGapUs=16000 openingGapUs=41000 openGapUs=16000 handoffPasses=2",
      "hostFrames=2 hostFrameGapUs=35000 discMirrorAtUs=137000",
      "exposedFrom=0 exposedTo=243 beforeGapUs=2000 afterGapUs=3000",
      "gapTimerTicks=1 gapHostFrames=2 gapHostIntervalUs=16000 gapHostCallbackUs=35000 gapTimerIntervalUs=16000"
  }){
   if(!line.contains(expected))throw new AssertionError(line);
  }
  if(!series.complete(timing).contains("entry=1"))throw new AssertionError("first completed entry");
  if(line.contains("printGapUs="))throw new AssertionError("no paper transition");
  paperTransition();
  var old=series.begin(ms(300),true);
  int revision=series.restart();
  if(series.complete(old)!=null)throw new AssertionError("in-flight entry from the old style cannot consume the new sample");
  for(int i=1;i<=2;i++){
   var entry=series.begin(ms(300+i),true);
   entry.paint(OPEN,ms(400+i),ms(1),0,1);
   var next=series.complete(entry);
   if(!next.contains("entry="+i+" ")||!next.contains("series="+revision+" "))throw new AssertionError(next);
  }
  var fast=series.begin(ms(500),true);
  fast.paint(OPENING,ms(501),ms(1),0,.1f);
  fast.paint(OPEN,ms(525),ms(1),0,1);
  if(series.complete(fast)!=null)throw new AssertionError("suppress healthy repeats after the pair");
  var bar=series.begin(ms(600),false);
  bar.paint(OPEN,ms(604),ms(1),0,1);
  if(!series.complete(bar).contains("from=playbackBar routeEntry=1"))throw new AssertionError("independent routes");
  var stall=series.begin(ms(800),true);
  stall.paint(OPENING,ms(801),272_000L,0,.206f);
  stall.paint(OPENING,ms(801)+69_933_000L,384_000L,0,.253f);
  stall.paint(OPEN,ms(880),ms(1),0,1);
  String slow=series.complete(stall);
  if(!slow.contains("maxPaintGapUs=69933")||!slow.contains("entry=5 ")||!slow.contains("from=primary routeEntry=4"))
   throw new AssertionError(slow);
  var first=series.begin(ms(900),true);
  first.paint(OPEN,ms(925),ms(1),0,1);
  if(!series.complete(first).contains("firstPaintAfterUs=25000"))throw new AssertionError("slow handoff");
  series.restart();
  if(series.begin(ms(600),true)==null)throw new AssertionError("a subsequent style change must rearm the timing");
  var pending=series.begin(ms(100),true);
  pending.paint(OPENING,ms(100),214_000L,0,.204f);
  pending.hostFrame(ms(100),ms(5000));
  pending.updated(ms(124));pending.drawRequested();
  if(pending.needsRetry(ms(140)))throw new AssertionError("no retry on a healthy host");
  pending.bridge();
  if(pending.needsRetry(ms(135))||!pending.needsRetry(ms(140)))throw new AssertionError("allow one timer retry");
  pending.retryRequested();pending.drawRequested();
  if(pending.needsRetry(ms(157)))throw new AssertionError("no retry loop");
  if(pending.tryWake(ms(141))||!pending.tryWake(ms(157))||pending.tryWake(ms(180)))
   throw new AssertionError("single late case entry frame request");
  pending.wake.result(true);
  pending.hostFrame(ms(186),ms(5086));
  pending.paint(OPENING,ms(100)+86_897_000L,184_000L,0,.235f);
  if(!pending.summary(1).contains("gapWakeUs=57000 gapWakePosted=true wakePosts=1"))throw new AssertionError(pending.summary(1));
  if(!pending.summary(1).contains("retryDraws=1 gapRetried=true"))throw new AssertionError(pending.summary(1));
  pending.bridge();
  if(pending.needsRetry(ms(202)))throw new AssertionError("paint acknowledged");
  pending.updated(ms(203));
  if(!pending.needsRetry(ms(219)))throw new AssertionError("a new pose can retry");
  pending.hostFrame(ms(221),ms(5121));
  if(pending.needsRetry(ms(222)))throw new AssertionError("host resumed");
  pending.paint(OPENING,ms(300),200_000L,0,.280f);
  if(!pending.summary(1).contains("retryDraws=1 gapRetried=false"))throw new AssertionError("do not misattribute a retry");
  var openingGap=series.begin(ms(100),true);
  openingGap.paint(OPENING,ms(101),200_000L,0,.08f,false);
  openingGap.paint(OPENING,ms(111),137_000L,0,.194f,true);
  openingGap.updated(ms(111)+29_655_000L,ms(10));
  openingGap.updated(ms(158),0);
  openingGap.paint(OPENING,ms(111)+61_255_000L,104_000L,0,.212f,true);
  String gap=openingGap.summary(1);
  if(!gap.contains("firstExposeUs=1000")||!gap.contains("maxPaintGapUs=61255")||!gap.contains("gapPendingUs=31600")
      ||!gap.contains("gapStepUs=10000 firstVinylAtUs=11000 vinylBeforeGap=true vinylAfterGap=true"))
    throw new AssertionError(gap);
  openingGap.paint(OPENING,ms(250),104_000L,0,.33f,false);
  if(!openingGap.summary(1).contains("gapStepUs=-1 firstVinylAtUs=11000 vinylBeforeGap=true vinylAfterGap=false"))
    throw new AssertionError("pending steps must not leak into a later gap");
  var back=new EntryTiming.CaseReturn(ms(100));
  back.host(ms(108),ms(7000));back.timer(ms(116));back.paint(ms(117),ms(1),new DiscTransition.Pose(.9f,1f,0));
  back.timer(ms(164));back.bridge();back.updated(ms(165));
  if(back.tryWake(ms(170))||!back.tryWake(ms(184))||back.tryWake(ms(205)))
   throw new AssertionError("single late case return frame request");
  back.wake.result(false);
  back.host(ms(210),ms(7016));back.updated(ms(210));back.deferred();back.scan(ms(2));
  back.paint(ms(211),ms(3),new DiscTransition.Pose(.05f,.99f,.95f));
  back.paint(ms(225),ms(1),new DiscTransition.Pose(0,.94f,1));
  for(String item:new String[]{"draws=3 maxPaintGapUs=94000 gapStage=OVERLAP maxCanvasUs=3000",
       "maxHostGapUs=102000 maxTimerGapUs=48000 bridgedTicks=1 hostResumes=1 slotScans=1",
       "sourceProbesSkipped=1 maxSlotScanUs=2000 gapSlotScanUs=2000",
       "beforeGapUs=1000 afterGapUs=3000 gapTimerTicks=1 gapHostFrames=1",
       "gapHostIntervalUs=16000 gapHostCallbackUs=102000 gapTimerIntervalUs=48000 gapPendingUs=46000"})
   if(!back.summary().contains(item))throw new AssertionError(back.summary());
  if(!back.summary().contains("gapWakeUs=67000 gapWakePosted=false wakePosts=0"))throw new AssertionError(back.summary());
  // A later, smaller paint gap may carry the largest timer interval.
  back.timer(ms(230));back.scan(ms(4));
  back.paint(ms(236),ms(6),new DiscTransition.Pose(0,.94f,1));
  if(!back.summary().contains("maxTimerGapUs=66000")||!back.summary().contains("gapTimerIntervalUs=48000"))
   throw new AssertionError(back.summary());
  if(!back.summary().contains("maxSlotScanUs=4000 gapSlotScanUs=2000"))throw new AssertionError(back.summary());
  // A still larger gap with no callbacks must clear every paired field.
  back.paint(ms(337),ms(2),new DiscTransition.Pose(0,.94f,1));
  if(!back.summary().contains("beforeGapUs=6000 afterGapUs=2000 gapTimerTicks=0 gapHostFrames=0")
      ||!back.summary().contains("gapHostIntervalUs=-1 gapHostCallbackUs=-1 gapTimerIntervalUs=-1 gapPendingUs=-1"))
   throw new AssertionError(back.summary());
  if(!back.summary().contains("gapSlotScanUs=0"))throw new AssertionError(back.summary());
  var firstReturn=new EntryTiming.CaseReturn(ms(1));
  firstReturn.host(ms(37),ms(301));firstReturn.host(ms(38),ms(300));
  firstReturn.paint(ms(42),ms(3),new DiscTransition.Pose(.6f,1,0));
  if(!firstReturn.summary().contains("beforeGapUs=-1 afterGapUs=3000")
      ||!firstReturn.summary().contains("gapHostFrames=2 gapHostIntervalUs=-1 gapHostCallbackUs=1000"))
   throw new AssertionError(firstReturn.summary());
  verifyLongestInterval();
  verifyComposeFrames();
  // Exercise all original bridge assertions under the RC24 rollback policy.
  String previous=System.setProperty("spw.digitaldisc.rc24Timing","true");
  try{verifyTimerHandoff();}
  finally{
   if(previous==null)System.clearProperty("spw.digitaldisc.rc24Timing");
   else System.setProperty("spw.digitaldisc.rc24Timing",previous);
  }
  verifyHoverClock();
  System.out.println("PASS: entry timing reports the largest draw and clock gaps independently");
 }

 private static void verifyLongestInterval(){
  var t=new EntryTiming(0,1,true);
  t.clock(0);t.hostFrame(0,ms(5000));
  t.paint(WAITING,ms(1),ms(3),0,0);
  t.clock(ms(301));t.hostFrame(ms(310),ms(5310));
  t.paint(WAITING,ms(312),ms(1),0,0);
  t.paint(OPENING,316_492_000L,414_000,0,.25f);
  // Synthetic stamp, arrival and progress. Reuse only the observed gap length.
  for(int i=1;i<=16;i++){
   t.clock(ms(301+16*i));
   if(i>=4)t.updated(ms(301+16*i));
  }
  t.hostFrame(ms(557),ms(5550));
  t.paint(OPENING,557_924_000L,268_000,0,.30f);
  t.clock(ms(576));t.hostFrame(ms(577),ms(5566));
  t.paint(OPEN,ms(578),ms(5),0,1);
  String line=t.summary(1);
  for(String expected:new String[]{"maxPaintGapUs=241432 gapPhase=OPENING gapAtUs=557924",
       "maxClockGapUs=301000","hostFrameGapUs=310000","exposedFrom=250 exposedTo=300",
       "beforeGapUs=414 afterGapUs=268 gapTimerTicks=16 gapHostFrames=1",
       "gapHostIntervalUs=240000 gapHostCallbackUs=247000 gapTimerIntervalUs=16000 gapPendingUs=192924"})
   if(!line.contains(expected))throw new AssertionError(expected+" in "+line);
  var empty=new EntryTiming(0,2,true);
  empty.paint(OPENING,ms(1),ms(1),0,.1f);
  empty.hostFrame(ms(3),ms(10));empty.clock(ms(4));empty.updated(ms(6));
  empty.paint(OPENING,ms(10),ms(1),0,.2f);
  empty.paint(OPENING,ms(60),ms(1),0,.3f);
  empty.hostFrame(ms(70),ms(25));empty.clock(ms(80));
  empty.paint(OPEN,ms(110),ms(1),0,1);
  if(!empty.summary(1).contains("gapTimerTicks=0 gapHostFrames=0 gapHostIntervalUs=-1 gapHostCallbackUs=-1 gapTimerIntervalUs=-1 gapPendingUs=-1"))
   throw new AssertionError("empty gap and first equal maximum: "+empty.summary(1));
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

    // The case has a separate control overlay. Even a late move from the
    // previous screen must not restart the sleeve loop on either side.
    @SuppressWarnings("unchecked") var page=(androidx.compose.runtime.MutableState<JewelCaseRenderer.Sheet>)field(frame,"caseSheet").get(frame);
    for(var style:DiscMotionStyle.values()){
     motion.setStyle(style);motion.enter();motion.ready(ms(1));motion.tick(ms(1500));
     if(motion.phase()!=OPEN)throw new AssertionError("missing open case");
     for(var sheet:JewelCaseRenderer.Sheet.values()){
      if(style!=DiscMotionStyle.JEWEL_CASE&&sheet!=JewelCaseRenderer.Sheet.COVER)continue;
      reset.invoke(frame);page.setValue(sheet);hover.bounds(0,0,400,400);
      pointer.invoke(frame,RootRenderer.pack(24,36));
      if(style==DiscMotionStyle.JEWEL_CASE){
       for(int i=0;i<240;i++)pointer.invoke(frame,RootRenderer.pack(50+i,370-i));
       leave.invoke(frame);timer.invoke(frame,System.nanoTime()+ms(80));
       if(request.getValue()!=null||tilt.getValue()!=CoverHover.Tilt.FLAT||hover.moving())
        throw new AssertionError("a printed case sheet requested tilt frames: "+sheet);
      }else if(request.getValue()==null)throw new AssertionError("lost loose cover tilt: "+style);
     }
    }
    reset.invoke(frame);
   }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
  });
  System.out.println("PASS: on-demand Compose hover frames, idle release, stale-frame rejection, exclusive timer fallback and static case sheets");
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

    // Emulate a timer callback that observes the sheet before composition.
    class Clock extends javax.swing.Timer {
     int restarts;
     Clock(){super(100,null);}
     @Override public void restart(){restarts++;}
    }
    var activation=new Clock();
    for(int round=1;round<=5;round++){
     CdPageProbePlugin.setAnimationCadence(activation,true);
     CdPageProbePlugin.setAnimationCadence(activation,true);
     if(activation.restarts!=round||activation.getDelay()!=16||activation.getInitialDelay()!=16)
      throw new AssertionError("one rearm per idle exit, not per frame");
     CdPageProbePlugin.setAnimationCadence(activation,false);
     if(activation.restarts!=round||activation.getDelay()!=100)throw new AssertionError("idle cadence");
    }
    // An interrupted rolling callback can be bridged after the normal
    // threshold, without racing Compose or bypassing the paint gate.
    visibility.invoke(frame,false);visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.ROLLING);
    now=System.nanoTime();
    motion.ready(now-ms(300),true);motion.tick(now);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    var rollStats=new EntryTiming(now,41,true);
    field(frame,"entryTiming").set(frame,rollStats);
    timer.invoke(frame,now);
    var rollingRequest=request.getValue();
    var rollingClock=new BroadcastFrameClock();
    drive.invoke(frame,rollingRequest,new Completion(rollingClock));
    rollingClock.sendFrame(ms(3000));
    last=field(frame,"lastEntryFrame").getLong(frame);
    pose=motion.pose();drawn.set(frame,pose);
    rollStats.paint(OPENING,last,ms(1),0,pose.exposed());
    timer.invoke(frame,last+ms(33));
    if(!motion.pose().equals(pose))throw new AssertionError("healthy rolling clock");
    timer.invoke(frame,last+ms(34));
    var rolled=motion.pose();
    if(rolled.exposed()<=pose.exposed()||motion.entryStep()>ms(25)
        ||field(frame,"entryClockOwner").get(frame)!=rollingRequest)
     throw new AssertionError("rolling stall must keep its clock and bound the step");
    for(int step=50;step<=98;step+=16)timer.invoke(frame,last+ms(step));
    if(!motion.pose().equals(rolled))throw new AssertionError("rolling must wait for the Canvas");
    drawn.set(frame,rolled);
    rollStats.paint(OPENING,last+ms(106),ms(1),0,rolled.exposed(),true);
    timer.invoke(frame,last+ms(114));
    if(motion.pose().exposed()<=rolled.exposed()||motion.entryStep()!=ms(16))
     throw new AssertionError("rolling must not repay the stall after painting resumes");
    System.out.println("PASS recurring idle activation, rolling bridge, paint gate and no catch-up");

    // Keep Compose subscribed through the first opening stall, without
    // publishing a second step until the Canvas acknowledges the first.
    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    now=System.nanoTime();
    motion.ready(now-ms(300));motion.tick(now);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    var entryStats=new EntryTiming(now,42,true);
    field(frame,"entryTiming").set(frame,entryStats);
    timer.invoke(frame,now);
    Object openingRequest=request.getValue();
    var justOpened=motion.pose();
    rollingClock.sendFrame(ms(3120));
    if(rollingClock.getHasAwaiters()||!motion.pose().equals(justOpened)||request.getValue()!=openingRequest)
     throw new AssertionError("stale rolling callback after changing style");
    var openingClock=new BroadcastFrameClock();
    drive.invoke(frame,openingRequest,new Completion(openingClock));
    openingClock.sendFrame(ms(5000));
    last=field(frame,"lastEntryFrame").getLong(frame);
    pose=motion.pose();drawn.set(frame,pose);
    entryStats.paint(OPENING,last,ms(1),0,pose.exposed());
    timer.invoke(frame,last+ms(33));
    if(!motion.pose().equals(pose))throw new AssertionError("healthy opening clock");
    timer.invoke(frame,last+ms(34));
    var queued=motion.pose();
    if(queued.exposed()<=pose.exposed()||queued.exposed()-pose.exposed()>.058f
        ||field(frame,"entryClockOwner").get(frame)!=openingRequest)
     throw new AssertionError("opening bridge must keep the subscription and the 25 ms step cap");
    for(int step=50;step<=130;step+=16)timer.invoke(frame,last+ms(step));
    if(!motion.pose().equals(queued))throw new AssertionError("blocked opening cannot queue more travel");
    // The Canvas can draw while the animation listener is still missing.
    drawn.set(frame,queued);
    entryStats.paint(OPENING,last+ms(140),ms(1),0,queued.exposed());
    if(!entryStats.summary(1).contains("gapPendingUs=106000"))throw new AssertionError(entryStats.summary(1));
    timer.invoke(frame,last+ms(146));
    if(motion.pose().exposed()<=queued.exposed()||motion.pose().exposed()-queued.exposed()>.037f)
     throw new AssertionError("an acknowledged pose should allow the next 16 ms step");
    queued=motion.pose();
    for(int step=162;step<=226;step+=16)timer.invoke(frame,last+ms(step));
    if(!motion.pose().equals(queued))throw new AssertionError("limit still applies after painting resumes");
    long shift=System.nanoTime()-last-241_432_000L;
    for(String name:new String[]{"started","lastEntrySample"}){
     var time=field(motion,name);time.setLong(motion,time.getLong(motion)+shift);
    }
    openingClock.sendFrame(ms(5241));
    if(!motion.pose().equals(queued)||!openingClock.getHasAwaiters()||request.getValue()!=openingRequest||
        !entryStats.summary(1).contains("bridgedTicks=13 hostResumes=1"))
     throw new AssertionError("recovery cannot replay the queued step: "+entryStats.summary(1));
    drawn.set(frame,queued);
    last=field(frame,"lastEntryFrame").getLong(frame);
    timer.invoke(frame,last+ms(16));
    if(!motion.pose().equals(queued))throw new AssertionError("host regains exclusive ownership");
    timer.invoke(frame,last+ms(500));
    if(!field(frame,"entryClockTimedOut").getBoolean(frame)||request.getValue()!=null||
        motion.pose().exposed()<=queued.exposed())throw new AssertionError("500 ms fallback still operates");
    openingClock.sendFrame(ms(5742));
    if(openingClock.getHasAwaiters())throw new AssertionError("stale case entry subscription");

    // Open a fresh case presentation and exercise the return clock separately.
    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    now=System.nanoTime();
    motion.ready(now-ms(900));motion.tick(now);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    @SuppressWarnings("unchecked") var painter=(androidx.compose.runtime.MutableState<Object>)field(frame,"passPainter").get(frame);
    painter.setValue(new Object());
    var close=type.getDeclaredMethod("closeMotion",long.class,Runnable.class,boolean.class);close.setAccessible(true);
    var requests=new AtomicInteger();
    close.invoke(frame,now,(Runnable)requests::incrementAndGet,true);
    Object returnRequest=request.getValue();
    if(returnRequest==null)throw new AssertionError("a closing case requests frames before the first timer tick");
    timer.invoke(frame,now);
    if(requests.get()!=1||request.getValue()!=returnRequest)throw new AssertionError("prepare native layout immediately");
    var returnClock=new BroadcastFrameClock();
    drive.invoke(frame,returnRequest,new Completion(returnClock));
    returnClock.sendFrame(System.nanoTime());
    last=field(frame,"lastEntryFrame").getLong(frame);
    pose=motion.pose();
    drawn.set(frame,pose);
    timer.invoke(frame,last+ms(32));
    if(field(frame,"entryClockOwner").get(frame)!=returnRequest||!motion.pose().equals(pose))
     throw new AssertionError("the timer does not compete with the active closing frame clock");
    timer.invoke(frame,last+ms(48));
    var bridged=motion.pose();
    if(field(frame,"entryClockOwner").get(frame)!=returnRequest||bridged.exposed()>=pose.exposed())
     throw new AssertionError("bridge the delayed return without cancelling the live clock");
    for(int step=64;step<=144;step+=16)timer.invoke(frame,last+ms(step));
    if(!motion.pose().equals(bridged))throw new AssertionError("never skip a queued return pose during the gap");
    drawn.set(frame,bridged);
    // Restore the synthetic clock epoch while preserving the 2 ms since the timer.
    long offset=System.nanoTime()-last-ms(146);
    for(String name:new String[]{"started","lastReturnSample","lastReturnPaint"}){
     var time=field(motion,name);time.setLong(motion,time.getLong(motion)+offset);
    }
    returnClock.sendFrame(last+ms(146));
    var resumedReturn=motion.pose();
    var timingBack=(EntryTiming.CaseReturn)field(frame,"returnTiming").get(frame);
    if(!returnClock.getHasAwaiters()||field(frame,"entryClockOwner").get(frame)!=returnRequest
        ||resumedReturn.exposed()>=bridged.exposed()||!timingBack.summary().contains("bridgedTicks=7 hostResumes=1"))
     throw new AssertionError("a late closing clock resumes its original subscription: "+timingBack.summary());
    last=field(frame,"lastEntryFrame").getLong(frame);
    drawn.set(frame,resumedReturn);timer.invoke(frame,last+ms(16));
    if(!motion.pose().equals(resumedReturn))throw new AssertionError("no duplicate timer step after recovery");
    for(int step=32;step<1000&&request.getValue()!=null;step+=16){
     drawn.set(frame,motion.pose());timer.invoke(frame,last+ms(step));
    }
    if(!motion.finished()||request.getValue()!=null||field(frame,"entryClockOwner").get(frame)!=null||requests.get()!=1)
     throw new AssertionError("one return completes and releases the effect if the clock stops permanently");
    returnClock.sendFrame(last+ms(1100));
    if(returnClock.getHasAwaiters()||requests.get()!=1)throw new AssertionError("ignore a late frame after return");

    visibility.invoke(frame,false);
    visibility.invoke(frame,true);
    if(field(frame,"returnTiming").get(frame)!=null)throw new AssertionError("return metrics must not cross pages");
    field(frame,"suppressionApplied").setBoolean(frame,true);
    ready.setValue(true);
    motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    now=System.nanoTime();
    motion.ready(now-ms(900));motion.tick(now);
    published.setValue(motion.pose());drawn.set(frame,motion.pose());
    var showOrbit=type.getDeclaredMethod("showOrbit",boolean.class);showOrbit.setAccessible(true);
    showOrbit.invoke(frame,true);
    Object clickRequest=request.getValue();
    if(clickRequest==null)throw new AssertionError("the click must request frames before the first timer tick");
    field(frame,"orbitFrameTime").setLong(frame,now-ms(16));
    var orbitTravel=(androidx.compose.runtime.State<?>)field(frame,"orbitTravel").get(frame);
    timer.invoke(frame,now);
    Object orbitRequest=request.getValue();
    if(orbitRequest!=clickRequest||(Float)orbitTravel.getValue()<=0)
     throw new AssertionError("the viewer starts on the timer and asks for host frames");
    var orbitClock=new BroadcastFrameClock();
    drive.invoke(frame,orbitRequest,new Completion(orbitClock));
    orbitClock.sendFrame(System.nanoTime());
    last=field(frame,"lastEntryFrame").getLong(frame);
    var timing=(JewelCaseOrbit.Timing)field(frame,"orbitTiming").get(frame);
    float beforeStall=(Float)orbitTravel.getValue();
    timing.paint(last,ms(1),"LID",beforeStall);
    var paintedPacing=type.getDeclaredMethod("paintedPacing",long.class,DiscTransition.Phase.class,boolean.class);
    paintedPacing.setAccessible(true);
    paintedPacing.invoke(frame,last,DiscTransition.Phase.OPEN,true);
    timer.invoke(frame,last+ms(32));
    if(field(frame,"entryClockOwner").get(frame)!=orbitRequest||(Float)orbitTravel.getValue()!=beforeStall)
     throw new AssertionError("healthy host owns the animation");
    timer.invoke(frame,last+ms(48));
    float recovered=(Float)orbitTravel.getValue();
    if(request.getValue()!=orbitRequest||field(frame,"entryClockOwner").get(frame)!=orbitRequest||
       recovered<=beforeStall||recovered-beforeStall>.06801f)
     throw new AssertionError("bridge late frame without cancelling the host or jumping");
    for(int step=64;step<=160;step+=16)timer.invoke(frame,last+ms(step));
    if((Float)orbitTravel.getValue()!=recovered)throw new AssertionError("wait for the missing paint");
    timing.paint(last+ms(162),ms(3),"LID",recovered);
    paintedPacing.invoke(frame,last+ms(162),DiscTransition.Phase.OPEN,true);
    // Move simulated time back to the real callback epoch, retaining the
    // 2 ms since the most recent timer tick.
    field(frame,"orbitFrameTime").setLong(frame,System.nanoTime()-ms(2));
    orbitClock.sendFrame(last+ms(162));
    float resumed=(Float)orbitTravel.getValue();
    var actual=(FrameTrace)field(frame,"pacing").get(frame);
    String snapshot=actual.summary("CHECK");
    for(String detail:new String[]{"action=ENTER ","callbacks=2 draws=2 bridges=8 ",
        "drawPeakUs=162000 ","drawLong=1 ","drawBins=0/0/0/0/0/0/1"})
     if(!snapshot.contains(detail))throw new AssertionError(snapshot);
    if(!orbitClock.getHasAwaiters()||resumed<=recovered||resumed-recovered>.06801f||
        !timing.slow().contains("bridgedTicks=8 hostResumes=1"))
     throw new AssertionError("same effect must resume on the next host frame: "+timing.slow());
    last=field(frame,"lastEntryFrame").getLong(frame);
    timer.invoke(frame,last+ms(16));
    if((Float)orbitTravel.getValue()!=resumed)throw new AssertionError("timer stops after host recovery");
    // The preceding timer was simulated at last + 16 ms. Submit the
    // reversal on that clock too. Using wall time here can put the click
    // after the simulated 48 ms callback during a long scheduler pause.
    var reverse=type.getDeclaredMethod("showOrbit",boolean.class,long.class);
    reverse.setAccessible(true);
    reverse.invoke(frame,false,last+ms(16));
    if((Float)orbitTravel.getValue()!=resumed)throw new AssertionError("reversal starts from the viewer position");
    last=field(frame,"lastEntryFrame").getLong(frame);
    timer.invoke(frame,last+ms(48));
    if((Float)orbitTravel.getValue()>=resumed)throw new AssertionError("return also bridges a missed frame");
    var exitTiming=(JewelCaseOrbit.Timing)field(frame,"orbitTiming").get(frame);
    for(int step=64;step<400&&request.getValue()!=null;step+=16){
     exitTiming.paint(last+ms(step-1),ms(1),"LID",(Float)orbitTravel.getValue());
     timer.invoke(frame,last+ms(step));
    }
    if((Float)orbitTravel.getValue()!=0||request.getValue()!=null||field(frame,"entryClockOwner").get(frame)!=null)
     throw new AssertionError("timer must finish the exit when the host never resumes");
    orbitClock.sendFrame(last+ms(450));
    if(orbitClock.getHasAwaiters()||(Float)orbitTravel.getValue()!=0)
     throw new AssertionError("late frame after the exit must have no effect");
    verifyPrimaryLanding(constructor.newInstance(plugin),false);
    verifyPrimaryLanding(constructor.newInstance(plugin),true);

   }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
  });
  System.out.println("PASS: source-ready timer start, exclusive Compose handoff, stalled-clock recovery and 360-degree reversal");
 }

 private static void verifyPrimaryLanding(Object frame,boolean minimize)throws ReflectiveOperationException{
  // No live host image in this fixture. Complete through the bounded alignment fallback.
  var motion=(DiscTransition)field(frame,"motion").get(frame);
  long now=System.nanoTime();
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
  motion.close(now,()->{},false);
  if(!motion.finished())throw new AssertionError("fixture requires a terminal pose");
  for(String flag:new String[]{"nativeLyrics","secondary","casePlaceholderReturn","renderAllowed"})
   field(frame,flag).setBoolean(frame,true);
  field(frame,"returnId").setLong(frame,49);
  field(frame,"returnTiming").set(frame,new EntryTiming.CaseReturn(now-ms(2000)));
  field(frame,"nativeReturnStarted").setLong(frame,now-ms(1900));
  var type=frame.getClass();
  var observe=type.getDeclaredMethod("observeNativeReturn",long.class);
  observe.setAccessible(true);
  observe.invoke(frame,now);
  var pending=field(frame,"primaryReturn");
  var trace=(EntryTiming.PrimaryReturn)pending.get(frame);
  if(trace==null||field(frame,"returnTiming").get(frame)!=null)throw new AssertionError("missing handoff");
  var bind=type.getDeclaredMethod("bindCoverPage",boolean.class,boolean.class,
      SheetStateBinding.ArtworkStage.class,kotlin.jvm.functions.Function0.class,androidx.compose.runtime.Composer.class);
  bind.setAccessible(true);
  if(!(boolean)bind.invoke(frame,true,true,SheetStateBinding.ArtworkStage.SETTLED,null,null)
      ||pending.get(frame)!=trace||field(frame,"secondary").getBoolean(frame))
   throw new AssertionError("restoration must preserve the original lid id");
  if(minimize){
   var hold=type.getDeclaredMethod("holdWindowPresentation",boolean.class,long.class);
   hold.setAccessible(true);
   hold.invoke(frame,true,now);
   if(pending.get(frame)!=null)throw new AssertionError("discard on minimize");
  }else{
   long draw=System.nanoTime();
   String line=trace.firstDraw(draw,draw+ms(1));
   if(line==null||!line.startsWith("CASE_PRIMARY_DRAW lidId=49 ")||!line.contains(" drawUs=1000 "))
    throw new AssertionError("natural primary draw after restore: "+line);
  }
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

  var stamps=new java.util.ArrayList<Long>();
  ComposeEntryFrames.runTimed(new Completion(clock),stamp->{stamps.add(stamp);return stamps.size()<3;},
      ()->{},error->{throw new AssertionError(error);});
  for(long stamp:new long[]{ms(810),ms(826),ms(843)})clock.sendFrame(stamp);
  if(!stamps.equals(java.util.List.of(ms(810),ms(826),ms(843)))||clock.getHasAwaiters())
   throw new AssertionError("real Compose timestamps must reach the animation and release the frame clock");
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

 private static void paperTransition(){
  var series=new EntryTiming.Series();
  var paper=series.begin(ms(100),true);
  paper.hostFrame(ms(101),ms(5000));
  paper.paint(OPENING,ms(101),137_000L,0,.194f,true,EntryTiming.PaperFace.ROUND);
  paper.hostFrame(ms(101)+61_241_000L,ms(5000)+61_218_000L);
  long firstPrint=ms(101)+61_255_000L;
  paper.paint(OPENING,firstPrint,104_000L,0,.225f,true,EntryTiming.PaperFace.PRINT);
  paper.paint(OPENING,firstPrint+ms(10),100_000L,0,.233f,true,EntryTiming.PaperFace.PRINT);
  paper.paint(OPENING,firstPrint+ms(91),120_000L,0,.302f,true,EntryTiming.PaperFace.PRINT);
  String line=paper.summary(1);
  if(!line.contains("maxPaintGapUs=81000")||
     !line.contains("rimFrames=0 printGapUs=61255 printHostUs=61241 printBeforeUs=137 printAfterUs=104 printNextUs=10000"))
   throw new AssertionError(line);
  var rim=series.begin(ms(200),true);
  rim.paint(OPENING,ms(201),170_000L,0,.204f,true,EntryTiming.PaperFace.ROUND);
  rim.paint(OPENING,ms(212),145_000L,0,.206f,true,EntryTiming.PaperFace.RIM);
  rim.paint(OPENING,ms(221),101_000L,0,.213f,true,EntryTiming.PaperFace.PRINT);
  String partial=rim.summary(2);
  if(!partial.contains("rimFrames=1 printGapUs=9000 printHostUs=-1 printBeforeUs=145 printAfterUs=101 printNextUs=-1"))
   throw new AssertionError(partial);
  System.out.println("PASS paper timing with and without an opaque rounded frame, missing callbacks and a larger later gap");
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
