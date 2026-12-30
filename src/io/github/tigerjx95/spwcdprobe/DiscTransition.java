package io.github.tigerjx95.spwcdprobe;

/** UI-thread, monotonic-time choreography. No file loading or host calls in draw. */
final class DiscTransition {
 static final float COVER_START_SCALE=.94f;
 static final long PRIMARY_COVER_NS=260_000_000L;
 static final long DISC_TRAVEL_NS=700_000_000L;
 private static final long MAX_DRAW_STEP_NS=25_000_000L;
 static final long MAX_CASE_DRAW_STEP_NS=34_000_000L;
 private final FramePacing.Cadence cadence=new FramePacing.Cadence();
 void displayHz(int hz){cadence.displayHz(hz);}
 private static final long RETURN_DRAW_TIMEOUT_NS=120_000_000L;
 private static final long CASE_RETURN_OVERLAP_NS=160_000_000L;
 static final long PLACEHOLDER_LAYOUT_WAIT_NS=100_000_000L;
 enum Phase { IDLE, WAITING, TRACK_WAIT, COVER, OPENING, OPEN, CLOSING, FINISHED }
 record Pose(float exposed,float scale,float centered) {}
 static float coverReturnFraction(float animatedScale){
  return Math.max(0f,Math.min(1f,(1-animatedScale)/(1-COVER_START_SCALE)));
 }
 private Phase phase=Phase.IDLE;
 private long started,lastEntrySample,lastEntryStamp,duration,brakeDuration,coverDuration,openingDuration,coverReturnDuration,coverOverlap;
 private DiscSpeed speed=DiscSpeed.STANDARD;
 private DiscMotionStyle style=DiscMotionStyle.CLASSIC;
 private boolean fromBar;
 void setSpeed(DiscSpeed speed){this.speed=speed;}
 private float exposure,scale=1,closeFrom,centered,closeCentered;
 private float brakeFrom,brakeCentered;
 private double brakeVelocity;
 private boolean pageEntry;
 private long finishNotBefore;
 private long lastReturnSample,lastReturnPaint,lastReturnFrame;
 private long entryStep;
 long entryStep(){return entryStep;}
 private long placeholderWaitStarted;
 private boolean caseReturnStarted;
 private boolean holdingReturn;
 private float returnScale,returnCentered;
 private Runnable completion;
 Phase phase(){return phase;}
 Pose pose(){return new Pose(exposure,scale,centered);}
 DiscMotionStyle style(){return style;}
 void setStyle(DiscMotionStyle style){this.style=style;}
 boolean closing(){return phase==Phase.CLOSING;}
 boolean finished(){return phase==Phase.FINISHED;}
 boolean entryAnimating(){return phase==Phase.COVER||phase==Phase.OPENING;}
 boolean pageEntryAnimating(){return pageEntry&&entryAnimating();}
 long openingBridgeDelay(){return cadence.bridgeDelay();}
 long returnBridgeDelay(){return lastReturnFrame==0?MAX_CASE_DRAW_STEP_NS:cadence.bridgeDelay();}
 void enter(){reset();phase=Phase.WAITING;fromBar=false;scale=COVER_START_SCALE;centered=1;pageEntry=true;}
 void enterFromPlaybackBar(){enter();fromBar=true;}
 // A confirmed open presentation needs no entry clock. Use precisely the
 // same endpoint as a finished page entry, including the normal return path.
 void restoreOpen(){
  reset();fromBar=true;pageEntry=true;phase=Phase.OPEN;
  exposure=1;centered=0;scale=1;entryStep=lastEntryStamp=0;cadence.reset();
 }
 void ready(long now){ready(now,false);}
 void ready(long now,boolean patterned){if(phase==Phase.WAITING)beginEntry(now,patterned);}
 void trackChanged(){
  if(closing()||finished()||style==DiscMotionStyle.JEWEL_CASE)return;
  phase=Phase.TRACK_WAIT;exposure=0;scale=1;centered=0;pageEntry=false;completion=null;
 }
 void trackReady(long now){if(phase==Phase.TRACK_WAIT)beginEntry(now,false);}
 private void beginEntry(long now,boolean patterned){
  started=lastEntrySample=now;
  lastEntryStamp=entryStep=0;cadence.reset();
  // Classic and Rolling share the lyrics-page sweep across all pressings.
  // The playback bar already moves the cover as part of the host's expansion.
  long lead=fromBar?(patterned?64_000_000L:100_000_000L):PRIMARY_COVER_NS;
  coverDuration=pageEntry&&style!=DiscMotionStyle.JEWEL_CASE?speed.duration(lead):0;
  openingDuration=speed.duration(style==DiscMotionStyle.JEWEL_CASE?820_000_000L:DISC_TRAVEL_NS);
  phase=coverDuration>0?Phase.COVER:Phase.OPENING;
 }
 void reset(){phase=Phase.IDLE;exposure=0;scale=1;centered=0;completion=null;brakeDuration=0;brakeVelocity=0;coverReturnDuration=0;holdingReturn=false;}
 void close(long now,Runnable done){
  close(now,done,true);
 }
 void close(long now,Runnable done,boolean visibleDisc){
  close(now,done,visibleDisc,false);
 }
 void close(long now,Runnable done,boolean visibleDisc,boolean returnToOrigin){
  close(now,done,visibleDisc,returnToOrigin,0);
 }
 void close(long now,Runnable done,boolean visibleDisc,boolean returnToOrigin,long minimumDuration){
  if(phase==Phase.CLOSING||phase==Phase.FINISHED)return;
  tick(now);
  completion=done;finishNotBefore=now+minimumDuration;holdingReturn=false;
  placeholderWaitStarted=0;caseReturnStarted=false;
  lastReturnSample=lastReturnPaint=now;lastReturnFrame=0;cadence.reset();
  if((!visibleDisc&&!returnToOrigin)||phase==Phase.IDLE||phase==Phase.WAITING
      ||(phase==Phase.TRACK_WAIT&&!returnToOrigin)){
   exposure=0;
   if(minimumDuration==0){
    phase=Phase.FINISHED;scale=1;completion=null;done.run();
   }else finishWhenReady(now);
   return;
  }
  if(!visibleDisc||exposure==0){
   if(scale<=COVER_START_SCALE||(!returnToOrigin&&!pageEntry)){finishWhenReady(now);return;}
   exposure=0;returnScale=scale;returnCentered=centered;
   started=now;
   brakeDuration=duration=coverOverlap=0;
   coverReturnDuration=speed.duration(180_000_000L);
   phase=Phase.CLOSING;
   return;
  }
  // Preserve outgoing velocity on an interrupted eject. A short braking
  // segment stops inside the original endpoint before the return begins.
  brakeFrom=exposure;brakeCentered=centered;brakeDuration=0;brakeVelocity=0;
  if(phase==Phase.OPENING&&exposure>0&&exposure<1){
   double u=unit(now-started,openingDuration);
   brakeVelocity=30*u*u*(1-u)*(1-u)/(openingDuration/1_000_000_000.0); // Exposure units per second.
   if(brakeVelocity>0){
    double seconds=Math.min(Math.min(.08,Math.max(0,now-started)/1_000_000_000.0),3*(1-exposure)/brakeVelocity);
    brakeDuration=(long)(seconds*1_000_000_000L);
   }
  }
  closeFrom=Math.min(1,brakeFrom+(float)(brakeVelocity*brakeDuration/3_000_000_000.0));
  closeCentered=pageEntry?Math.max(0,brakeCentered-(closeFrom-brakeFrom)):brakeCentered;
  started=now;duration=(long)(speed.duration(650_000_000L)*Math.sqrt(closeFrom));
  // With no exposed pixels there is no return motion to wait for.
  if(closeFrom==0){finishWhenReady(now);return;}
  // Start moving the cover while the last sliver of the disc is retracting.
  coverReturnDuration=returnToOrigin?Math.min(speed.duration(160_000_000L),duration/3):0;
  duration-=coverReturnDuration;
  boolean jewelCase=style==DiscMotionStyle.JEWEL_CASE;
  if(jewelCase&&returnToOrigin){
   coverOverlap=Math.min(speed.duration(CASE_RETURN_OVERLAP_NS),duration/3);
   coverReturnDuration+=speed.duration(20_000_000L);
  }else coverOverlap=returnToOrigin?Math.min(speed.duration(70_000_000L),duration/6):0;
  returnScale=jewelCase?scale:1;returnCentered=1;
  phase=Phase.CLOSING;
 }
 boolean tickEntryFrame(long now,boolean previousPoseDrawn){
  return tickEntryFrame(now,previousPoseDrawn,0);
 }
 boolean tickEntryFrame(long now,boolean previousPoseDrawn,long frameNanos){
  if(entryAnimating()){
   long elapsed=Math.max(0,now-lastEntrySample);
   long visibleStep=previousPoseDrawn?Math.min(elapsed,MAX_DRAW_STEP_NS):0;
   // Compose stamps a frame before invoking listeners. Use only consecutive
   // painted case frames, never a delta spanning a timer step or a missed pose.
   if(style==DiscMotionStyle.JEWEL_CASE&&pageEntry){
    if(previousPoseDrawn&&elapsed>0&&elapsed<=MAX_DRAW_STEP_NS&&lastEntryStamp!=0&&frameNanos>lastEntryStamp){
     long interval=frameNanos-lastEntryStamp;
     if(interval>0&&interval<=MAX_DRAW_STEP_NS)visibleStep=interval;
    }
    long stamp=previousPoseDrawn?frameNanos:0;
    if(lastEntryStamp!=0&&stamp>lastEntryStamp){
     long interval=stamp-lastEntryStamp;
     visibleStep=Math.min(visibleStep,cadence.hostBudget(interval,MAX_DRAW_STEP_NS));
    }else{
     // On the first timer step after a missing host callback, publish
     // at most one reference interval. Never subtract stamps from different clocks.
     if(previousPoseDrawn&&lastEntryStamp!=0&&frameNanos==0)
      visibleStep=Math.min(visibleStep,cadence.single(MAX_DRAW_STEP_NS));
     cadence.reset();
    }
    lastEntryStamp=stamp;
   }
   entryStep=visibleStep;
   // Do not turn a blocked or coalesced frame into extra distance on screen.
   started+=elapsed-visibleStep;
  }
  return tick(now);
 }
 // A full-sized lid does not use the destination until the shrink starts.
 // Interrupted openings may already be using it and must sample immediately.
 long untilCaseShrink(long now){
  if(!closing()||style!=DiscMotionStyle.JEWEL_CASE||holdingReturn||caseReturnStarted
      ||returnScale!=1f||coverReturnDuration==0)return 0;
  return Math.max(0,started+brakeDuration+duration-coverOverlap-now);
 }
 boolean tickRollingReturnFrame(long now,boolean canvasVisible,boolean previousPoseDrawn,boolean waitForPlaceholder){
  return tickRollingReturnFrame(now,canvasVisible,previousPoseDrawn,waitForPlaceholder,0);
 }
 boolean tickRollingReturnFrame(long now,boolean canvasVisible,boolean previousPoseDrawn,boolean waitForPlaceholder,long frameNanos){
  if(closing()&&!holdingReturn){
   long elapsed=Math.max(0,now-lastReturnSample);
   if(previousPoseDrawn)lastReturnPaint=now;
   if(canvasVisible){
    // Rotation and translation use the same visible-time sample. Keep a bounded
    // timer fallback if an attached Canvas stops acknowledging its redraws.
    boolean canAdvance=previousPoseDrawn||now-lastReturnPaint>=RETURN_DRAW_TIMEOUT_NS;
    boolean jewel=style==DiscMotionStyle.JEWEL_CASE;
    long maxStep=jewel?MAX_CASE_DRAW_STEP_NS:MAX_DRAW_STEP_NS;
    long step=elapsed;
    // Use consecutive frame stamps to ignore listener scheduling jitter.
    // Timer samples break the pair. Never replay time already bridged.
    if(jewel&&previousPoseDrawn&&elapsed>0&&elapsed<=maxStep&&lastReturnFrame!=0&&frameNanos>lastReturnFrame){
     long interval=frameNanos-lastReturnFrame;
     if(interval>0&&interval<=maxStep)step=interval;
    }
    if(jewel){
     if(previousPoseDrawn&&lastReturnFrame!=0&&frameNanos>lastReturnFrame)
      maxStep=cadence.hostBudget(frameNanos-lastReturnFrame,maxStep);
     else{
      if(previousPoseDrawn&&lastReturnFrame!=0&&frameNanos==0)
       maxStep=cadence.bridgeBudget(elapsed,maxStep);
      cadence.reset();
     }
    }
    long visibleStep=canAdvance?Math.min(step,maxStep):0;
    started+=elapsed-visibleStep;
   }
   lastReturnFrame=canvasVisible?frameNanos:0;
   lastReturnSample=now;
   long foldedAt=started+brakeDuration+duration;
   if(style==DiscMotionStyle.JEWEL_CASE&&coverReturnDuration>0&&!caseReturnStarted&&now>=foldedAt-coverOverlap){
    if(!waitForPlaceholder)caseReturnStarted=true;
    else{
     // Keep the hinge moving. Use only the remaining overlap once a usable
     // slot appears, so the cover never jumps ahead to catch up.
     coverOverlap=Math.max(0,foldedAt-now);
     if(now>=foldedAt){
      if(placeholderWaitStarted==0)placeholderWaitStarted=now;
      if(now-placeholderWaitStarted<PLACEHOLDER_LAYOUT_WAIT_NS)started+=now-foldedAt;
      else caseReturnStarted=true;
     }
    }
   }
  }
  return tick(now);
 }
 boolean tick(long now){
  if(entryAnimating())lastEntrySample=now;
  float old=exposure,oldScale=scale,oldCentered=centered;Phase before=phase;
  if(phase==Phase.COVER){
   long elapsed=now-started;
   float t=unit(elapsed,coverDuration);
   scale=COVER_START_SCALE+.06f*smoother(t);
   if(elapsed>=coverDuration){phase=Phase.OPENING;started+=coverDuration;}
  }
  if(phase==Phase.OPENING){
   // Quintic easing keeps velocity and acceleration quiet at both endpoints.
   float t=unit(now-started,openingDuration);exposure=smoother(t);
   scale=style==DiscMotionStyle.JEWEL_CASE?COVER_START_SCALE+(1-COVER_START_SCALE)*smoother(Math.min(1,t*2.4f)):1;
   centered=pageEntry?1-exposure:0;
   if(t>=1){phase=Phase.OPEN;exposure=1;}
  }else if(phase==Phase.CLOSING&&holdingReturn){
   finishWhenReady(now);
  }else if(phase==Phase.CLOSING){
   long elapsed=now-started;
   long discEnd=brakeDuration+duration;
   if(elapsed<brakeDuration){
    double u=unit(elapsed,brakeDuration);
    exposure=Math.min(closeFrom,brakeFrom+(float)(brakeVelocity*brakeDuration/1_000_000_000.0*(u-u*u+u*u*u/3)));
    centered=pageEntry?Math.max(0,brakeCentered-(exposure-brakeFrom)):brakeCentered;
   }else{
    float t=unit(elapsed-brakeDuration,duration),eased=smoother(t);
    exposure=closeFrom*(1-eased);
    centered=duration==0?returnCentered:closeCentered+(1-closeCentered)*eased;
    if(coverReturnDuration==0){
     if(t>=1)finishWhenReady(now);
    }else{
     // A longer overlap spreads the cover travel across the closing lid. The
     // cover is already moving near its peak speed as the hinge comes to rest.
     long shrinkDuration=coverReturnDuration+(style==DiscMotionStyle.JEWEL_CASE?coverOverlap*3/5:coverOverlap);
     float cover=unit(elapsed-discEnd+coverOverlap,shrinkDuration);
     float shrink=smoother(cover);
     scale=returnScale+(COVER_START_SCALE-returnScale)*shrink;
     if(duration==0)centered=returnCentered+(1-returnCentered)*shrink;
     if(cover>=1){scale=COVER_START_SCALE;finishWhenReady(now);}
    }
   }
  }
  return old!=exposure||oldScale!=scale||oldCentered!=centered||before!=phase;
 }
 private void finishWhenReady(long now){
  if(now>=finishNotBefore)finish();
  else{holdingReturn=true;phase=Phase.CLOSING;}
 }
 private void finish(){
  exposure=0;centered=1;phase=Phase.FINISHED;
  Runnable done=completion;completion=null; // Clear before re-entrant host callbacks.
  if(done!=null)done.run();
 }
 // The timer may stop waiting for the eased tail only when every remaining
 // displacement is below a physical pixel. Normal tick() timing stays exact;
 // callers without measured geometry retain the full animation duration.
 boolean finishSubpixelReturn(long now,float travelPixels){
  if(phase!=Phase.CLOSING||holdingReturn||now<finishNotBefore||coverReturnDuration>0||now-started<=brakeDuration||!Float.isFinite(travelPixels)||travelPixels<=0)return false;
  float remaining=Math.max(exposure,1-centered)*travelPixels;
  if(remaining>.75f)return false;
  finish();return true;
 }
 private static float unit(long elapsed,long duration){return duration<=0?1:Math.max(0,Math.min(1,(float)((double)elapsed/duration)));}
 private static float smoother(float t){double u=t;return (float)Math.max(0,Math.min(1,u*u*u*(u*(u*6-15)+10)));}
}
