package io.github.tigerjx95.spwcdprobe;
import java.util.concurrent.atomic.AtomicInteger;
public class DiscTransitionTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static void coverTiming(){
  long now=5_000_000_000L;
  for(var speed:DiscSpeed.values())for(var style:DiscMotionStyle.values())
  for(boolean bar:new boolean[]{true,false})for(boolean patterned:new boolean[]{true,false}){
   var m=new DiscTransition();m.setSpeed(speed);m.setStyle(style);
   if(bar)m.enterFromPlaybackBar();else m.enter();
   var start=m.pose();m.ready(now,patterned);
   check(start.equals(m.pose()),"first pose changed");
   boolean box=style==DiscMotionStyle.JEWEL_CASE;
   long lead=box?0:speed.duration(bar?(patterned?64_000_000L:100_000_000L):260_000_000L);
   long travel=speed.duration(box?820_000_000L:700_000_000L);
   check(m.phase()==(box?DiscTransition.Phase.OPENING:DiscTransition.Phase.COVER),"initial phase");
   float[] scale=new float[21];
   if(!box){
    for(int i=0;i<scale.length;i++){
     m.tick(now+lead*i/20);
     scale[i]=m.pose().scale();
     check(m.pose().exposed()==0&&m.pose().centered()==1,"cover travels alone");
     check(i==0||scale[i]>scale[i-1],"continuous growth without early completion");
    }
    check(Math.abs(scale[10]-.97f)<.00001f,"halfway through cover travel at the midpoint");
   }
   m.tick(now+lead);
   check(m.phase()==DiscTransition.Phase.OPENING&&m.pose().exposed()==0,"cover-first boundary");
   m.tick(now+lead+travel/2);
   check(Math.abs(m.pose().exposed()-.5f)<.0001f,"travel duration unchanged");
   m.tick(now+lead+travel);
   check(m.phase()==DiscTransition.Phase.OPEN&&m.pose().exposed()==1,"complete");
   if(!bar&&!box){
    long close=now+lead+travel;
    var calls=new AtomicInteger();
    m.close(close,calls::incrementAndGet,true,true);
    // The final 70 ms of disc travel overlap the 160 ms cover return.
    for(int i=0;i<scale.length;i++){
     m.tick(close+speed.duration(420_000_000L)+speed.duration(230_000_000L)*i/20);
     check(Math.abs(m.pose().scale()-scale[20-i])<.00001f,"return retraces cover growth");
     check(calls.get()==(i==20?1:0),"navigate only after the final return pose");
    }
    m.enter();m.ready(now,patterned);m.tick(now+lead/2);
    var middle=m.pose();
    m.close(now+lead/2,calls::incrementAndGet,true,true);
    check(m.closing()&&middle.equals(m.pose()),"back during growth preserves cover position");
    m.tick(now+lead/2+speed.duration(180_000_000L));
    check(m.finished()&&calls.get()==2&&m.pose().exposed()==0,"early back completes once");
   }
   if(bar)m.enterFromPlaybackBar();else m.enter();
   m.ready(now,patterned);m.tickEntryFrame(now+200_000_000L,false);
   check(m.pose().equals(start),"unpainted frame must not consume lead");
  }
 }
 public static void main(String[] args){
  coverTiming();
  for(var speed:DiscSpeed.values())for(var style:DiscMotionStyle.values()){
   var first=new DiscTransition();var restored=new DiscTransition();
   for(var x:new DiscTransition[]{first,restored}){x.setStyle(style);x.setSpeed(speed);}
   first.enter();first.ready(0);first.tick(speed.duration(2_000_000_000L));
   restored.restoreOpen();
   var end=first.pose();
   check(restored.phase()==DiscTransition.Phase.OPEN&&restored.pose().equals(end),"resume directly at fully painted endpoint");
   long closeAt=10_000_000_000L;
   restored.ready(closeAt,true);restored.tickEntryFrame(closeAt,true);
   check(!restored.entryAnimating()&&restored.pose().equals(end),"no late restart");
   var nav=new AtomicInteger();
   for(var x:new DiscTransition[]{first,restored})x.close(closeAt,nav::incrementAndGet,true,true);
   for(int i=0;i<=100;i++){
    long stamp=closeAt+speed.duration(i*10_000_000L);
    first.tick(stamp);restored.tick(stamp);
    check(first.phase()==restored.phase()&&first.pose().equals(restored.pose()),"return after resume "+style+" "+speed+" step "+i);
   }
   check(nav.get()==2,"one return completion each");
  }
  DiscTransition m=new DiscTransition();long t=1_000_000_000L;AtomicInteger calls=new AtomicInteger();
  m.enter();m.tick(t+5_000_000_000L);check(m.phase()==DiscTransition.Phase.WAITING&&m.pose().exposed()==0,"loading cannot spend the entry clock");
  m.ready(t);m.tick(t+130_000_000);check(m.pose().exposed()==0&&m.pose().scale()>.94f&&m.pose().scale()<1,"cover enlarges first with zero disc");
  m.tick(t+260_000_000);check(m.pose().exposed()==0&&m.pose().scale()==1,"cover reaches full size before disc");
  float previous=0;
  for(int ms=0;ms<=700;ms+=10){m.tick(t+260_000_000L+ms*1_000_000L);float p=m.pose().exposed();check(p>=previous&&p<=1,"monotonic bounded eject");previous=p;}
  check(m.phase()==DiscTransition.Phase.OPEN&&previous==1,"exact settled endpoint");
  m.ready(t+1_000_000_000);check(m.pose().exposed()==1,"late image/track ready does not replay entry");
  long close=t+1_000_000_000L;m.close(close,calls::incrementAndGet);m.close(close,()->{throw new AssertionError("duplicate back");});
  previous=1;
  for(int ms=0;ms<650;ms+=10){m.tick(close+ms*1_000_000L);check(m.pose().exposed()<=previous,"monotonic retract");check(calls.get()==0,"host must wait until fully hidden");previous=m.pose().exposed();}
  m.tick(close+650_000_000);check(calls.get()==1&&m.pose().exposed()==0&&m.finished(),"hidden before single navigation callback");
  m.tick(close+10_000_000_000L);m.close(close,calls::incrementAndGet);check(calls.get()==1,"finished ignores repeated input");
  for(int ms:new int[]{0,60,120,240,260,300,560,959}){
   m.enter();m.ready(t);m.tick(t+ms*1_000_000L);float pos=m.pose().exposed();int n=calls.get();m.close(t+ms*1_000_000L,calls::incrementAndGet);
   check(m.pose().exposed()==pos,"reverse never jumps");m.tick(t+3_000_000_000L);check(calls.get()==n+1,"reverse completes once");
  }
  m.enter();m.ready(t);
  long midCover=t+130_000_000L;
  m.tick(midCover);float expanded=m.pose().scale();int beforeReturn=calls.get();
  m.close(midCover,calls::incrementAndGet);
  check(m.closing()&&m.pose().scale()==expanded,"cover return starts at current scale");
  m.tick(midCover+90_000_000L);
  check(m.pose().scale()<expanded&&m.pose().scale()>.94f&&m.pose().exposed()==0,"cover shrinks without exposing the disc");
  check(!m.finishSubpixelReturn(midCover+90_000_000L,500)&&calls.get()==beforeReturn,"disc tail optimization cannot skip cover return");
  m.tick(midCover+180_000_000L);
  check(m.finished()&&m.pose().scale()==.94f&&calls.get()==beforeReturn+1,"cover finishes before one return callback");
  m.enter();m.close(t,calls::incrementAndGet);check(m.finished(),"back while loading returns without waiting");
  m.enter();m.ready(t);m.tick(t+960_000_000);m.close(t+1_000_000_000L,calls::incrementAndGet);int n=calls.get();m.reset();m.tick(t+4_000_000_000L);check(calls.get()==n,"unload cancels delayed host callback");
  m.enter();m.ready(t);m.tick(t+100_000_000_000L);check(m.pose().exposed()==1,"delayed frame catches up using elapsed time");
  for(var speed:DiscSpeed.values()){
   m.setSpeed(speed);m.enter();m.ready(t);
   long end=t+speed.duration(260_000_000L)+speed.duration(700_000_000L);
   m.tick(end-1_000_000L);check(m.phase()==DiscTransition.Phase.OPENING,"opening still active before preset endpoint");
   m.tick(end);check(m.phase()==DiscTransition.Phase.OPEN,"preset opening endpoint");
   int count=calls.get();m.close(end,calls::incrementAndGet);
   long closed=end+speed.duration(650_000_000L);
   m.tick(closed-1_000_000L);check(calls.get()==count,"no early preset completion");
   m.tick(closed);check(calls.get()==count+1,"preset close completes once");
   m.enter();m.ready(t);
   long firstOpeningFrame=t+speed.duration(260_000_000L);
   m.tick(firstOpeningFrame);
   var boundary=m.pose();
   int beforeBoundaryReturn=calls.get();
   check(m.phase()==DiscTransition.Phase.OPENING&&boundary.exposed()==0&&boundary.scale()==1,"opening begins after full cover enlargement");
   m.close(firstOpeningFrame,calls::incrementAndGet);
   check(m.closing()&&m.pose().equals(boundary)&&calls.get()==beforeBoundaryReturn,"return at the cover-to-disc boundary preserves the pose");
   long coverReturn=speed.duration(180_000_000L);
   m.tick(firstOpeningFrame+coverReturn/2);
   check(m.pose().exposed()==0&&m.pose().scale()<1&&m.pose().scale()>.94f,"boundary return shrinks only the cover");
   m.tick(firstOpeningFrame+coverReturn);
   check(m.finished()&&calls.get()==beforeBoundaryReturn+1,"boundary return completes exactly once");

   m.enter();m.ready(t);
   long mid=t+speed.duration(260_000_000L)+speed.duration(350_000_000L);
   m.tick(mid);var before=m.pose();m.close(mid,calls::incrementAndGet);
   check(m.pose().equals(before),"interruption retains pose at each speed");
   m.tick(mid+1_000_000L);check(m.pose().exposed()>before.exposed(),"interrupted motion brakes smoothly");
   m.tick(mid+2_000_000_000L);check(calls.get()==beforeBoundaryReturn+2,"interrupted return completes once");
  }
  for(boolean visibleDisc:new boolean[]{false,true}){
   m.enter();m.ready(t);m.tick(t+2_000_000_000L);
   if(visibleDisc)m.trackChanged();
   long back=t+2_100_000_000L,duration=CoverSignatureFade.RETURN_DURATION_NS;
   int before=calls.get();
   m.close(back,calls::incrementAndGet,visibleDisc,false,duration);
   var held=m.pose();
   m.tick(back+duration/2);
   check(m.closing()&&m.pose().equals(held)&&calls.get()==before,
       "cover-only and track-wait returns retain the visible cover for the signature fade");
   check(!m.finishSubpixelReturn(back+duration/2,500),"subpixel retraction cannot cut off the signature fade");
   m.tick(back+duration);
   check(m.finished()&&calls.get()==before+1,"return releases when the fade duration completes");
  }
  m.setSpeed(DiscSpeed.STANDARD);m.setStyle(DiscMotionStyle.JEWEL_CASE);
  for(long elapsed:new long[]{32_000_000L,410_000_000L,820_000_000L}){
   m.enter();m.ready(t);m.tick(t+elapsed);
   var current=m.pose();
   check(current.exposed()>0&&current.scale()>.94f,"opening begins while the case enlarges");
   m.trackChanged();
   check(m.pose().equals(current),"an open case does not re-eject on track changes");
   int count=calls.get();
   long back=t+elapsed;
   m.close(back,calls::incrementAndGet,true,true);
   check(m.pose().equals(current),"reversing an enlarging lid keeps the last pose");
   m.tick(back+900_000_000L);
   check(m.finished()&&m.pose().exposed()==0&&m.pose().scale()==.94f&&calls.get()==count+1,
       "the flat cover reaches the original scale before handing off once");
  }
  checkCaseReturnFrames();
  checkCaseClockPacing();
  checkLateCaseFrame();
  checkOpeningBridge();
  checkDelayedOpening();
  checkPlaceholderLayoutWait();
  System.out.println("PASS cover-first sequencing, progressive easing, timed case shrink, monotonic retract, deferred/exactly-once return and interrupted entry");
 }
 // Replay the RC10 gap with independent frame stamps. The initial 100 Hz
 // cadence and the exact timer phasing are synthetic, not display telemetry.
 private static void checkDelayedOpening(){
  long base=1_000_000_000L,epoch=80_000_000_000L;
  for(boolean timer:new boolean[]{true,false}){
   var m=new DiscTransition();
   m.setStyle(DiscMotionStyle.JEWEL_CASE);m.enter();m.ready(base);
   for(int i=0;i<=26;i++)m.tickEntryFrame(base+4_660_000L+i*10_000_000L,true,epoch+i*10_000_000L);
   long last=base+264_660_000L,stamp=epoch+260_000_000L;
   check(Math.round(1000*m.pose().exposed())==194,"RC10 starting position");
   if(timer){
    m.tickEntryFrame(last+29_655_000L,true,0);
    check(m.entryStep()==10_000_000L,"timer should advance one measured frame");
    var queued=m.pose();
    m.tickEntryFrame(last+46_529_000L,false,0);
    m.tickEntryFrame(last+61_241_000L,false,stamp+61_218_000L);
    check(m.entryStep()==0&&m.pose().equals(queued),"never replay a pending position");
   }else{
    m.tickEntryFrame(last+61_241_000L,true,stamp+61_218_000L);
    check(m.entryStep()==10_000_000L,"host-only stall should use the same allowance");
   }
   var reference=new DiscTransition();
   reference.setStyle(DiscMotionStyle.JEWEL_CASE);reference.enter();reference.ready(base);
   reference.tick(last+10_000_000L);
   check(m.pose().equals(reference.pose())&&Math.round(1000*m.pose().exposed())==212,"one regular recovery step");
   m.tickEntryFrame(last+71_241_000L,true,stamp+71_218_000L);
   reference.tick(last+20_000_000L);
   check(m.pose().equals(reference.pose()),"resume without repaying the gap");
   m.enter();m.ready(base);
   m.tickEntryFrame(base+5_000_000L,true,epoch);
   m.tickEntryFrame(base+45_000_000L,true,0);
   check(m.entryStep()==16_666_667L,"no stale estimate on a new opening");
  }
  for(int hz:new int[]{60,90,100,120,144,165})for(var speed:DiscSpeed.values()){
   long period=Math.round(1_000_000_000d/hz);
   var m=new DiscTransition();
   m.setStyle(DiscMotionStyle.JEWEL_CASE);m.setSpeed(speed);m.enter();m.ready(base);
   for(int i=1;i<=12;i++)m.tickEntryFrame(base+period*i,true,epoch+period*i);
   m.tickEntryFrame(base+12*period+44_000_000L,true,0);
   check(m.entryStep()==period,"one measured interval at "+hz+" Hz");
  }
  var slow=new DiscTransition();
  slow.setStyle(DiscMotionStyle.JEWEL_CASE);slow.enter();slow.ready(base);
  for(int i=1;i<=9;i++){
   slow.tickEntryFrame(base+33_333_333L*i,true,epoch+33_333_333L*i);
   check(slow.entryStep()==25_000_000L,"retain the original 30 Hz case entry cap");
  }
 }
 private static void checkOpeningBridge(){
  // Synthetic 100 Hz lead-in to the 86.897 ms paint gap. The log gives
  // relative timings, not the display refresh rate or all the timer ticks.
  long base=3_000_000_000L;
  var motion=new DiscTransition();
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);motion.enter();motion.ready(base);
  check(motion.openingBridgeDelay()==34_000_000L,"startup must not guess the refresh rate");
  for(int i=1;i<=27;i++){
   motion.tickEntryFrame(base+i*10_000_000L,true,10_000_000_000L+i*10_000_000L);
   if(i<4)check(motion.openingBridgeDelay()==34_000_000L,"require three intervals");
  }
  long last=base+270_000_000L;
  check(motion.openingBridgeDelay()==15_000_000L,"bound the delay on a regular fast clock");
  var old=motion.pose();
  check(Math.round(old.exposed()*1000)==204,"opening sample");
  motion.tickEntryFrame(last+24_580_000L,true,0);
  var queued=motion.pose();
  var expected=new DiscTransition();
  expected.setStyle(DiscMotionStyle.JEWEL_CASE);expected.enter();expected.ready(base);
  expected.tick(last+10_000_000L);
  check(queued.equals(expected.pose())&&queued.exposed()>old.exposed(),"one bounded bridge step");
  check(motion.openingBridgeDelay()==34_000_000L,"timer resets the estimate");
  for(long gap=40_580_000L;gap<=72_580_000L;gap+=16_000_000L)
   motion.tickEntryFrame(last+gap,false,0);
  long resume=last+86_897_000L;
  motion.tickEntryFrame(resume,false,10_356_245_000L);
  check(motion.pose().equals(queued),"never advance past an unpainted pose");
  motion.tickEntryFrame(resume+10_000_000L,true,10_366_245_000L);
  expected.tick(last+20_000_000L);
  check(motion.pose().equals(expected.pose()),"no repayment of elapsed time after the gap");
  for(int hz:new int[]{50,60,90,120,144,165})for(var speed:DiscSpeed.values()){
   long step=Math.round(1_000_000_000d/hz);
   motion.setSpeed(speed);motion.enter();motion.ready(base);
   expected.setSpeed(speed);expected.enter();expected.ready(base);
   for(int i=1;i<300&&motion.entryAnimating();i++){
    long now=base+i*step;
    motion.tickEntryFrame(now,true,now);expected.tick(now);
    check(motion.pose().equals(expected.pose()),"regular opening keeps the exact pose");
    check(motion.openingBridgeDelay()>step&&motion.openingBridgeDelay()<=34_000_000L,"one interval is never late");
   }
   check(motion.phase()==DiscTransition.Phase.OPEN,"opening completes");
  }
 }
 private static void checkCaseReturnFrames(){
  long start=2_000_000_000L;
  for(var speed:DiscSpeed.values()){
   for(int hz:new int[]{30,60,120}){
    var motion=new DiscTransition();
    var done=new AtomicInteger();
    motion.setSpeed(speed);motion.setStyle(DiscMotionStyle.JEWEL_CASE);
    motion.enter();motion.ready(1);motion.tick(start);motion.close(start,done::incrementAndGet,true,true);
    float previous=1;
    boolean movedWhileFolding=false;
    boolean crossedHinge=false;
    long step=Math.round(1_000_000_000d/hz);
    for(long clock=start;clock<=start+2_000_000_000L&&!motion.finished();clock+=step){
     motion.tickRollingReturnFrame(clock,true,true,false);
     var pose=motion.pose();
     float traveled=DiscTransition.coverReturnFraction(pose.scale())*214;
     check(pose.scale()<=previous&&pose.scale()>=DiscTransition.COVER_START_SCALE,"monotonic case shrink at every frame rate");
     if(pose.exposed()>0&&traveled>=1)movedWhileFolding=true;
     if(pose.exposed()==0&&!crossedHinge){
      float previousTravel=DiscTransition.coverReturnFraction(previous)*214;
      check(traveled>214*.48f&&traveled<214*.97f&&traveled-previousTravel>3,
          "the case folds flat in the middle of a moving cover return, without a parked full-size frame");
      crossedHinge=true;
     }
     previous=pose.scale();
    }
    check(movedWhileFolding&&crossedHinge&&motion.finished()&&done.get()==1,
        "the closing motion has visible overlap and completes once");
   }
  }
  var motion=new DiscTransition();
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);motion.enter();motion.ready(1);motion.tick(start);
  motion.close(start,()->{},true,true);
  for(int ms=16;ms<=464;ms+=16)motion.tickRollingReturnFrame(start+ms*1_000_000L,true,true,false);
  var previous=motion.pose();
  motion.tickRollingReturnFrame(start+512_000_000L,true,false,false);
  check(motion.pose().equals(previous),"a coalesced frame must not consume the return travel");
  motion.tickRollingReturnFrame(start+528_000_000L,true,true,false);
  check(motion.pose().scale()<previous.scale()&&motion.pose().exposed()<previous.exposed(),
      "the lid and sleeve both advance on the next available frame");
 }
 private static DiscTransition returningCase(long start,DiscSpeed speed){
  var motion=new DiscTransition();
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);motion.setSpeed(speed);
  motion.enter();motion.ready(1);motion.tick(start);motion.close(start,()->{},true,true);
  return motion;
 }
 private static void checkLateCaseFrame(){
  long start=2_000_000_000L;
  for(boolean returning:new boolean[]{false,true}){
   var motion=returningCase(start,DiscSpeed.STANDARD);
   var reference=returningCase(start,DiscSpeed.STANDARD);
   if(!returning)for(var model:new DiscTransition[]{motion,reference}){model.enter();model.ready(start);}
   for(int ms=10;ms<=380;ms+=10){
    long now=start+ms*1_000_000L;
    if(returning)motion.tickRollingReturnFrame(now,true,true,false,now);
    else motion.tickEntryFrame(now,true,now);
   }
   long late=start+420_836_000L;
   if(returning)motion.tickRollingReturnFrame(late,true,true,false,late);
   else motion.tickEntryFrame(late,true,late);
   reference.tick(start+390_000_000L);
   check(motion.pose().equals(reference.pose()),"one smaller step after an isolated 40.836 ms stall");
   if(returning)motion.tickRollingReturnFrame(late+10_000_000L,true,true,false,late+10_000_000L);
   else motion.tickEntryFrame(late+10_000_000L,true,late+10_000_000L);
   reference.tick(start+400_000_000L);
   check(motion.pose().equals(reference.pose()),"do not repay discarded time on the next frame");
  }
 }
 private static void checkCaseClockPacing(){
  long start=2_000_000_000L;
  for(var speed:DiscSpeed.values())for(int hz:new int[]{60,90,120,144,165}){
   var motion=returningCase(start,speed);
   var reference=returningCase(start,speed);
   long interval=Math.round(1_000_000_000d/hz);
   for(int i=1;i<200&&!reference.finished();i++){
    long elapsed=interval*i;
    long jitter=i==1?0:(i%2==0?1:-1)*interval/4;
    reference.tick(start+elapsed);
    motion.tickRollingReturnFrame(start+elapsed+jitter,true,true,false,7_000_000_000L+elapsed);
    check(motion.pose().equals(reference.pose()),"return follows the frame stamp, not listener jitter");
   }
   check(motion.finished()&&reference.finished(),"jitter cannot lengthen or shorten a regular return");
  }
  var motion=returningCase(start,DiscSpeed.STANDARD);
  var reference=returningCase(start,DiscSpeed.STANDARD);
  for(int ms=16;ms<=352;ms+=16)motion.tickRollingReturnFrame(start+ms*1_000_000L,true,true,false,ms*1_000_000L);
  check(motion.returnBridgeDelay()==24_000_000L,"return adapts to stable 16 ms callbacks");
  motion.tickRollingReturnFrame(start+400_000_000L,true,true,false);
  reference.tick(start+368_000_000L);
  check(motion.pose().equals(reference.pose()),"established return cadence limits the first timer sample to one measured 16 ms interval");
  motion.tickRollingReturnFrame(start+416_000_000L,true,true,false);
  motion.tickRollingReturnFrame(start+418_000_000L,true,true,false,418_000_000L);
  reference.tick(start+386_000_000L);
  check(motion.pose().equals(reference.pose()),"resume accounts for only the 2 ms since the timer");
  motion.tickRollingReturnFrame(start+434_000_000L,true,true,false,418_000_000L);
  reference.tick(start+402_000_000L);
  check(motion.pose().equals(reference.pose()),"repeated host stamps fall back to monotonic elapsed time");
  for(int ms=450;ms<1600;ms+=16)motion.tickRollingReturnFrame(start+ms*1_000_000L,true,false,false);
  check(motion.finished(),"a permanently undrawn canvas cannot hold the page open");
 }
 private static void checkPlaceholderLayoutWait(){
  long start=2_000_000_000L;
  for(int measuredAt:new int[]{400,520,850}){
   var motion=new DiscTransition();
   var done=new AtomicInteger();
   motion.setStyle(DiscMotionStyle.JEWEL_CASE);
   motion.enter();motion.ready(1);motion.tick(start);
   motion.close(start,done::incrementAndGet,true,true);
   float previous=1;
   int firstMotion=-1,flat=-1;
   for(int ms=0;ms<=900&&!motion.finished();ms+=4){
    motion.tickRollingReturnFrame(start+ms*1_000_000L,true,true,ms<measuredAt);
    var pose=motion.pose();
    if(pose.exposed()==0&&flat<0)flat=ms;
    if(pose.scale()<1&&firstMotion<0)firstMotion=ms;
    check(pose.scale()<=previous,"a late placeholder slot does not restart the cover shrink");
    previous=pose.scale();
   }
   int allowedWaitMs=(int)(DiscTransition.PLACEHOLDER_LAYOUT_WAIT_NS/1_000_000L);
   check(flat>=0&&firstMotion>=0&&firstMotion<=flat+allowedWaitMs+8,
       "placeholder layout can delay visible shrink by at most 100 ms plus animation sampling");
   if(measuredAt==400)check(firstMotion<flat,"an early placeholder allows shrink before the lid has closed");
   if(measuredAt==520)check(firstMotion<flat+allowedWaitMs,"a late placeholder releases the wait as soon as it is ready");
   if(measuredAt==850)check(firstMotion<measuredAt,"a missing placeholder cannot freeze the return");
   check(done.get()==1&&motion.finished(),"the placeholder return completes once");
  }
 }
}
