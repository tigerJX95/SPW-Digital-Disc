package io.github.tigerjx95.spwcdprobe;

/** Bounded UI-thread timings for opening and returning to the player. */
final class EntryTiming {
 final CasePhaseTrace.Swing swing=new CasePhaseTrace.Swing();
 // Actual paper-renderer decisions, not estimates from the rounded progress log.
 enum PaperFace { ROUND,RIM,PRINT }
 private PaperFace previousFace;
 private int rimFrames;
 private long printGap,printHost,printBefore,printAfter,printNext;
 private boolean awaitPrintNext;
 // Trace only the natural first lyrics draw. No artwork, native handles or redraw request.
 static final class PrimaryReturn {
  private final long id,handed;
  private long restoreAt,restored;
  private boolean ready,reported;
  PrimaryReturn(long id,long handed){this.id=id;this.handed=handed;}
  void restored(long start,long end){
   if(ready||start-handed<0||end-start<0)return;
   restoreAt=start;restored=end;ready=true;
  }
  String firstDraw(long start,long end){
   if(!ready||reported)return null;
   reported=true;
   // Ignore stale samples, e.g. an occluded window. Never wait for this deadline.
   if(start-restored<0||end-start<0||end-handed>2_000_000_000L)return null;
   return "CASE_PRIMARY_DRAW lidId="+id+" bindUs="+(restoreAt-handed)/1000
       +" restoreUs="+(restored-restoreAt)/1000+" toDrawUs="+(start-restored)/1000
       +" drawUs="+(end-start)/1000+" totalUs="+(end-handed)/1000;
  }
 }
 // One sample per return. Reuse the existing handoff log, never log per frame.
 static final class CaseReturn {
  final CasePhaseTrace.Swing swing=new CasePhaseTrace.Swing();
  private long lastPaint,lastHost,lastTimer,maxPaintGap,maxHostGap,maxTimerGap,maxCanvas;
  // A late callback or timer tick can belong to a different paint gap.
  // Snapshot only intervals ending between the same two draws. Host frame
  // timestamps and callback arrival times are independent clocks.
  private long lastStamp,stampInterval,hostInterval,timerInterval,lastCost,pendingSince;
  private long gapStamp,gapHost,gapTimer,gapWait=-1,beforeGap=-1,afterGap=-1;
  private int draws,bridges,resumes,scans,hosts,timers,gapHosts,gapTimers;
  int rimDraws;
  private int deferred;
  private long scanCost,gapScanCost,maxScanCost;
  private boolean bridging;
  private String stage="NONE";
  final CaseFrameRequest wake=new CaseFrameRequest();
  boolean tryWake(long now){return tryWake(now,0);}
  boolean tryWake(long now,long delay){return wake.due(now,lastPaint,pendingSince,delay);}
  private final long activeFrom;
  private long activeGap;
  CaseReturn(long start){this(start,start);}
  CaseReturn(long start,long afterHold){lastPaint=lastTimer=start;activeFrom=afterHold;}
  void timer(long now){
   timerInterval=Math.max(timerInterval,now-lastTimer);
   maxTimerGap=Math.max(maxTimerGap,timerInterval);
   lastTimer=now;
   timers++;
  }
  void bridge(){bridging=true;bridges++;}
  void host(long now,long stamp){
   if(lastHost!=0){
    hostInterval=Math.max(hostInterval,now-lastHost);
    maxHostGap=Math.max(maxHostGap,hostInterval);
    if(lastStamp!=0&&stamp>lastStamp)stampInterval=Math.max(stampInterval,stamp-lastStamp);
   }
   lastHost=now;lastStamp=stamp;hosts++;
   if(bridging){resumes++;bridging=false;}
  }
  void deferred(){deferred++;}
  void scan(long cost){
   scans++;
   scanCost+=cost;
   maxScanCost=Math.max(maxScanCost,cost);
  }
  void updated(long now){if(pendingSince==0)pendingSince=now;}
  void paint(long start,long duration,DiscTransition.Pose pose){
   activeGap=Math.max(activeGap,start-Math.max(lastPaint,activeFrom));
   wake.painted(lastPaint,start,start-lastPaint>maxPaintGap);
   if(start-lastPaint>maxPaintGap){
    maxPaintGap=start-lastPaint;
    gapScanCost=scanCost;
    stage=pose.exposed()==0?"COVER":pose.scale()<1?"OVERLAP":"LID";
    gapHosts=hosts;gapTimers=timers;
    gapStamp=stampInterval;gapHost=hostInterval;gapTimer=timerInterval;
    gapWait=pendingSince!=0&&start>=pendingSince?micros(start-pendingSince):-1;
    beforeGap=draws==0?-1:micros(lastCost);afterGap=micros(duration);
   }
   hosts=timers=0;
   stampInterval=hostInterval=timerInterval=pendingSince=0;
   scanCost=0;
   lastPaint=start;lastCost=duration;draws++;
   maxCanvas=Math.max(maxCanvas,duration);
  }
  String summary(){
   return " draws="+draws+" maxPaintGapUs="+micros(maxPaintGap)+" gapStage="+stage
       +" maxCanvasUs="+micros(maxCanvas)+" maxHostGapUs="+micros(maxHostGap)
       +" maxTimerGapUs="+micros(maxTimerGap)+" bridgedTicks="+bridges
       +" hostResumes="+resumes+" slotScans="+scans
       +" rimDraws="+rimDraws+swing.summary()+" sourceProbesSkipped="+deferred+" maxSlotScanUs="+micros(maxScanCost)+" gapSlotScanUs="+micros(gapScanCost)
       +" beforeGapUs="+beforeGap+" afterGapUs="+afterGap
       +" gapTimerTicks="+gapTimers+" gapHostFrames="+gapHosts
       +" gapHostIntervalUs="+intervalUs(gapStamp)+" gapHostCallbackUs="+intervalUs(gapHost)
       +" gapTimerIntervalUs="+intervalUs(gapTimer)+" gapPendingUs="+gapWait+" activeGapUs="+micros(activeGap)+wake.summary();
  }
 }
 static final class Series {
  private int generation,completed,primary,bar,attempt;
  int restart(){completed=primary=bar=attempt=0;return ++generation;}
  EntryTiming begin(long now,boolean fromPrimary){return new EntryTiming(now,generation,fromPrimary);}
  EntryTiming beginCase(long now,DiscSettings.Packaging packaging){
   var timing=begin(now,true);
   timing.trace=new Trace(++attempt,packaging);
   return timing;
  }
  boolean finish(EntryTiming timing){
   if(timing.generation!=generation||timing.id!=0)return false;
   timing.route=timing.fromPrimary?++primary:++bar;
   timing.id=++completed;
   // Keep fast primary case openings as controls, including the third and later attempts.
   return timing.trace!=null||timing.route<=2||timing.maxPaintGap>=GAP_THRESHOLD_NS
       ||timing.firstPaint-timing.shown>=GAP_THRESHOLD_NS;
  }
  String complete(EntryTiming timing){
   return finish(timing)?timing.completedLine():null;
  }
 }
 private String completedLine(){
  return summary(id)+" from="+(fromPrimary?"primary":"playbackBar")+" routeEntry="+route;
 }
 private int id,route;
 int rimDraws,sourceChanges,trackChanges;
 private Trace trace;
 Trace trace(){return trace;}
 // A trace owns only bounded counters, enum names and elapsed times. Never keep
 // a renderer, page, media item, image or callback alive on the log thread.
 enum End { OPEN, RETURN, HIDDEN, RESET, SOURCE, TRACK, ERROR }
 static final class Trace {
  private static final int BEFORE=6,AFTER=5,SIZE=BEFORE+1+AFTER;
  private static final class Sample {
   int draw,from,to,hosts,ticks,bridges,requests;
   long at,gap,host,stamp,timer,pending,step,previous,canvas,prep,tray,disc,lid,lastHost;
   boolean retry,vinyl;
   PaperFace face;
   String page;
   void save(EntryTiming t,long now,long cost,float p,boolean mounted,PaperFace state){
    Trace tr=t.trace;
    draw=t.draws+1;from=Math.round(10000*t.previousExposure);to=Math.round(10000*p);
    at=now-t.shown;gap=t.draws==0?-1:now-t.previousPaint;
    hosts=t.hosts;ticks=t.timers;bridges=t.bridgedTicks-tr.previousBridges;
    requests=t.drawRequests-tr.previousRequests;retry=t.retried;
    host=t.callbackInterval;stamp=t.hostInterval;timer=t.timerInterval;
    lastHost=t.hostFrames==0||now<t.previousHostFrame?-1:now-t.previousHostFrame;
    pending=t.pendingSince==0||now<t.pendingSince?-1:now-t.pendingSince;
    step=t.pendingStep;previous=t.previousCanvas;canvas=cost;face=state;vinyl=mounted;
    page=tr.page;prep=tr.prep;tray=tr.tray;disc=tr.disc;lid=tr.lid;
   }
   String line(String tag,String key){
    return "ENTRY_FRAME "+key+" sample="+tag+" draw="+draw+" atUs="+micros(at)
        +" fromBp="+from+" toBp="+to+" face="+(face==null?"NA":face)+" gapUs="+intervalUs(gap)
        +" hosts="+hosts+" hostUs="+intervalUs(host)+" stampUs="+intervalUs(stamp)
        +" hostAgeUs="+optional(lastHost)+" ticks="+ticks+" timerUs="+intervalUs(timer)
        +" bridges="+bridges+" requests="+requests+" retry="+retry
        +" pendingUs="+optional(pending)+" stepUs="+intervalUs(step)
        +" beforeUs="+intervalUs(previous)+" canvasUs="+micros(canvas)
        +" page="+page+" prepUs="+optional(prep)+" trayUs="+optional(tray)
        +" discUs="+optional(disc)+" lidUs="+optional(lid)+" vinyl="+vinyl;
   }
   private static long optional(long ns){return ns<0?-1:micros(ns);}
  }
  private final int attempt;
  private final DiscSettings.Packaging packaging;
  private final Sample[] ring=new Sample[SIZE];
  private final Sample near=new Sample(),slow=new Sample(),pageChange=new Sample();
  private int center,last,previousBridges,previousRequests,focusGaps,above16,above25,above50;
  // The renderer only updates these counters while drawing the traced case.
  String page="NONE";
  long prep=-1,tray=-1,disc=-1,lid=-1;
  Trace(int attempt,DiscSettings.Packaging packaging){
   this.attempt=attempt;this.packaging=packaging;
   for(int i=0;i<SIZE;i++)ring[i]=new Sample();
  }
  private void record(EntryTiming t,DiscTransition.Phase phase,long now,long cost,float p,boolean vinyl,PaperFace face){
   int n=t.draws+1;
   boolean opening=phase==DiscTransition.Phase.OPENING||phase==DiscTransition.Phase.OPEN;
   if(center==0&&opening&&p>=.21f)center=n;
   // Keep contiguous draws on both sides even when one interval skips the
   // entire region. Other outliers must not evict the transition itself.
   if(center==0||n<=center+AFTER){
    ring[(n-1)%SIZE].save(t,now,cost,p,vinyl,face);
    last=n;
   }
   if(t.draws>0&&opening){
    long gap=now-t.previousPaint;
    if(p>=.15f&&t.previousExposure<=.27f){
     focusGaps++;
     if(gap>=16_666_667L)above16++;
     if(gap>=25_000_000L)above25++;
     if(gap>=50_000_000L)above50++;
     if(gap>near.gap)near.save(t,now,cost,p,vinyl,face);
    }
    if(gap>slow.gap)slow.save(t,now,cost,p,vinyl,face);
   }
   if(!page.equals("NONE")&&!page.equals("QUEUED")&&pageChange.draw==0)
    pageChange.save(t,now,cost,p,vinyl,face);
   previousBridges=t.bridgedTicks;previousRequests=t.drawRequests;
   prep=tray=disc=lid=-1;
  }
  private void emit(EntryTiming t,End end,java.util.function.Consumer<String> out){
   String key="series="+t.generation+" attempt="+attempt+" entry="+t.id;
   int first=Math.max(1,center==0?last-SIZE+1:center-BEFORE);
   if(end==End.OPEN)out.accept(t.completedLine()+" casePagePrep="+page+" attempt="+attempt);
   out.accept("ENTRY_TRACE "+key+" from=primary result="+end+" packaging="+packaging+" draws="+t.draws
       +" centerDraw="+center+" windowDraws="+(last-first+1)+" nearDraw="+near.draw
       +" nearFromBp="+near.from+" nearToBp="+near.to+" nearGapUs="+intervalUs(near.gap)
       +" nearHostUs="+intervalUs(near.host)+" nearTimerUs="+intervalUs(near.timer)
       +" nearSamples="+focusGaps+" nearGe16_7ms="+above16+" nearGe25ms="+above25
       +" nearGe50ms="+above50+" slowDraw="+slow.draw+" pageDraw="+pageChange.draw
       +" lastBp="+Math.round(10000*t.previousExposure));
   for(int n=first;n<=last;n++)out.accept(ring[(n-1)%SIZE].line("window",key));
   if(outside(near,first))out.accept(near.line("near",key));
   if(outside(slow,first)&&slow.draw!=near.draw&&slow.gap>=GAP_THRESHOLD_NS)out.accept(slow.line("slow",key));
   if(outside(pageChange,first)&&pageChange.draw!=near.draw&&
       (pageChange.draw!=slow.draw||slow.gap<GAP_THRESHOLD_NS))out.accept(pageChange.line("page",key));
  }
  private boolean outside(Sample sample,int first){
   return sample.draw>0&&(sample.draw<first||sample.draw>last);
  }
 }
 void emitTrace(End end,java.util.function.Consumer<String> out){
  if(trace!=null)trace.emit(this,end,out);
 }
 private static final long GAP_THRESHOLD_NS=25_000_000L;
 private final long shown;
 private final int generation;
 private final boolean fromPrimary;
 private long firstPaint,previousPaint,previousClock;
 private long maxPaintGap,maxClockGap,maxHandoff,maxPaint,maxReflection;
 private long maxPaintGapAt,maxClockGapAt;
 private long maxCoverGap,maxOpeningGap,openGap,discReflectionAt=-1;
 private long previousHostFrame,maxHostFrameGap;
 private int hostFrames;
 // Count callbacks since the preceding paint. Compare deltas within one
 // clock only. Host stamps and callback arrival times can disagree.
 private long previousStamp,hostInterval,callbackInterval,timerInterval,previousCanvas;
 private long gapHostInterval,gapCallbackInterval,gapTimerInterval,beforeGap,afterGap;
 private long pendingSince,gapPendingUs=-1;
 private int timers,hosts,gapTimerTicks,gapHostFrames,bridgedTicks,hostResumes;
 private boolean bridging,clockSeen;
 private boolean retried,gapRetried;
 private int retryDraws,deferredScans;
 private long pendingStep,gapStep,firstVinylAt=-1,firstExposeAt=-1;
 private boolean previousVinyl,vinylBeforeGap,vinylAfterGap;
 private float previousExposure,exposedFrom,exposedTo;
 private int draws,longPaintGaps,longClockGaps,drawRequests,handoffPasses;
 private DiscTransition.Phase maxPaintGapPhase;

 final CaseFrameRequest wake=new CaseFrameRequest();
 boolean tryWake(long now){return tryWake(now,0);}
 boolean tryWake(long now,long delay){return wake.due(now,previousPaint,pendingSince,delay);}
 EntryTiming(long shown,int generation,boolean fromPrimary){
  this.shown=shown;this.generation=generation;this.fromPrimary=fromPrimary;
 }

 void handoff(long duration){handoffPasses++;maxHandoff=Math.max(maxHandoff,duration);}

 void drawRequested(){drawRequests++;}
 void deferred(){deferredScans++;}
 boolean needsRetry(long now){
  return bridging&&!retried&&pendingSince!=0&&now-pendingSince>=12_000_000L;
 }
 void retryRequested(){retried=true;retryDraws++;}
 void updated(long now){updated(now,0);}
 void updated(long now,long step){
  if(pendingSince==0){pendingSince=now;pendingStep=step;}
 }

 void discReflection(long now){
  if(discReflectionAt<0)discReflectionAt=now-shown;
 }

 void bridge(){bridgedTicks++;bridging=true;}

 void hostFrame(long now,long stamp){
  if(hostFrames++>0){
   long arrival=now-previousHostFrame;
   maxHostFrameGap=Math.max(maxHostFrameGap,arrival);
   callbackInterval=Math.max(callbackInterval,arrival);
   if(previousStamp!=0&&stamp>previousStamp)hostInterval=Math.max(hostInterval,stamp-previousStamp);
  }
  previousStamp=stamp;
  previousHostFrame=now;
  hosts++;
  if(bridging){hostResumes++;bridging=false;}
 }

 void clock(long now){
  timers++;
  if(draws!=0&&clockSeen){
   long gap=now-previousClock;
   timerInterval=Math.max(timerInterval,gap);
   if(gap>maxClockGap){maxClockGap=gap;maxClockGapAt=now-shown;}
   if(gap>=GAP_THRESHOLD_NS)longClockGaps++;
  }
  previousClock=now;
  clockSeen=true;
 }

 void paint(DiscTransition.Phase phase,long now,long duration,long reflection,float exposure){
  paint(phase,now,duration,reflection,exposure,false);
 }
 void paint(DiscTransition.Phase phase,long now,long duration,long reflection,float exposure,boolean vinyl){
  paint(phase,now,duration,reflection,exposure,vinyl,null);
 }
 void paint(DiscTransition.Phase phase,long now,long duration,long reflection,float exposure,boolean vinyl,PaperFace face){
  if(trace!=null)trace.record(this,phase,now,duration,exposure,vinyl,face);
  if(exposure>0&&firstExposeAt<0)firstExposeAt=now-shown;
  if(vinyl&&firstVinylAt<0)firstVinylAt=now-shown;
  if(face==PaperFace.RIM)rimFrames++;
  // Distinguish a delay before the first square cover from the interval
  // after submitting it. Keep this pair even if another gap is longer.
  if(awaitPrintNext){printNext=now-previousPaint;awaitPrintNext=false;}
  if(printGap==0&&face==PaperFace.PRINT&&(previousFace==PaperFace.ROUND||previousFace==PaperFace.RIM)){
   printGap=now-previousPaint;printHost=callbackInterval;
   printBefore=previousCanvas;printAfter=duration;awaitPrintNext=true;
  }
  previousFace=face;
  wake.painted(previousPaint,now,draws>0&&phase!=DiscTransition.Phase.WAITING&&now-previousPaint>maxPaintGap);
  if(draws++==0)firstPaint=now;
  else if(phase!=DiscTransition.Phase.WAITING){
   long gap=now-previousPaint;
   switch(phase){
    case COVER -> maxCoverGap=Math.max(maxCoverGap,gap);
    case OPENING -> maxOpeningGap=Math.max(maxOpeningGap,gap);
    case OPEN -> openGap=gap;
    default -> {}
   }
   if(gap>maxPaintGap){
    maxPaintGap=gap;maxPaintGapAt=now-shown;maxPaintGapPhase=phase;
    gapTimerTicks=timers;gapHostFrames=hosts;
    gapHostInterval=hostInterval;gapTimerInterval=timerInterval;gapCallbackInterval=callbackInterval;
    beforeGap=previousCanvas;afterGap=duration;
    gapPendingUs=pendingSince!=0&&now>=pendingSince?micros(now-pendingSince):-1;
    gapRetried=retried;gapStep=pendingStep;
    vinylBeforeGap=previousVinyl;vinylAfterGap=vinyl;
    exposedFrom=previousExposure;exposedTo=exposure;
   }
   if(gap>=GAP_THRESHOLD_NS)longPaintGaps++;
  }
  timers=hosts=0;
  timerInterval=hostInterval=callbackInterval=pendingSince=0;
  retried=false;
  previousPaint=now;previousCanvas=duration;previousExposure=exposure;
  pendingStep=0;previousVinyl=vinyl;
  maxPaint=Math.max(maxPaint,duration);
  maxReflection=Math.max(maxReflection,reflection);
 }

 String summary(int entry){
  return "ENTRY_TIMING entry="+entry+" draws="+draws+" firstPaintAfterUs="+micros(firstPaint-shown)
      +" maxPaintGapUs="+micros(maxPaintGap)+" gapPhase="+maxPaintGapPhase+" gapAtUs="+micros(maxPaintGapAt)
      +" paintGaps25ms="+longPaintGaps+" maxClockGapUs="+micros(maxClockGap)+" clockGapAtUs="+micros(maxClockGapAt)+" clockGaps25ms="+longClockGaps
      +" maxHandoffUs="+micros(maxHandoff)+" maxCanvasUs="+micros(maxPaint)+" maxReflectionUs="+micros(maxReflection)
      +" drawRequests="+drawRequests+" coverGapUs="+micros(maxCoverGap)
      +" openingGapUs="+micros(maxOpeningGap)+" openGapUs="+micros(openGap)+" handoffPasses="+handoffPasses+" series="+generation
      +" hostFrames="+hostFrames+" hostFrameGapUs="+micros(maxHostFrameGap)
      +" discMirrorAtUs="+(discReflectionAt<0?-1:micros(discReflectionAt))
      +" exposedFrom="+Math.round(1000*exposedFrom)+" exposedTo="+Math.round(1000*exposedTo)
      +" beforeGapUs="+micros(beforeGap)+" afterGapUs="+micros(afterGap)
      +" gapTimerTicks="+gapTimerTicks+" gapHostFrames="+gapHostFrames
      +" gapHostIntervalUs="+intervalUs(gapHostInterval)+" gapHostCallbackUs="+intervalUs(gapCallbackInterval)
      +" gapTimerIntervalUs="+intervalUs(gapTimerInterval)+" gapPendingUs="+gapPendingUs
      +" bridgedTicks="+bridgedTicks+" hostResumes="+hostResumes
      +" rimDraws="+rimDraws+swing.summary()+" sourceChanges="+sourceChanges+" trackChanges="+trackChanges
      +" retryDraws="+retryDraws+" gapRetried="+gapRetried+" sourceProbesSkipped="+deferredScans
      +" gapStepUs="+intervalUs(gapStep)+" firstVinylAtUs="+(firstVinylAt<0?-1:micros(firstVinylAt))
      +" vinylBeforeGap="+vinylBeforeGap+" vinylAfterGap="+vinylAfterGap
      +" firstExposeUs="+(firstExposeAt<0?-1:micros(firstExposeAt))
      +(printGap==0&&rimFrames==0?"":" rimFrames="+rimFrames+" printGapUs="+intervalUs(printGap)
          +" printHostUs="+intervalUs(printHost)+" printBeforeUs="+intervalUs(printBefore)
          +" printAfterUs="+intervalUs(printAfter)+" printNextUs="+intervalUs(printNext))+wake.summary();
 }

 private static long intervalUs(long value){return value>0?micros(value):-1;}
 private static long micros(long nanos){return nanos/1_000;}
}
