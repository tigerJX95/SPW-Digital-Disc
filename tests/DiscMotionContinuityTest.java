package io.github.tigerjx95.spwcdprobe;
import java.util.concurrent.atomic.AtomicInteger;
/** Checks physical continuity and lifecycle properties, independent of curve coefficients. */
public class DiscMotionContinuityTest {
 static final long T=1_000_000_000L;
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static DiscTransition entry(boolean page){var m=new DiscTransition();if(page){m.enter();m.ready(T);m.tick(T+DiscTransition.PRIMARY_COVER_NS);}else{m.trackChanged();m.trackReady(T);}return m;}
 static long start(boolean page){return T+(page?DiscTransition.PRIMARY_COVER_NS:0);}
 static float exposure(long elapsed){var m=entry(false);m.tick(T+elapsed);return m.pose().exposed();}
 static void checkVisibleFrames(boolean page){
  var motion=new DiscTransition();
  if(page){motion.enter();motion.ready(T);}
  else{motion.trackChanged();motion.trackReady(T);}
  long now=T;
  int missed=0;
  for(int frame=0;frame<100&&motion.entryAnimating();frame++){
   var before=motion.pose();
   if(frame==2||frame==26){
    now+=400_000_000L;
    motion.tickEntryFrame(now,false);
    check(motion.pose().equals(before),"an undrawn frame cannot advance the cover or disc");
    missed++;
    now+=250_000_000L;
   }else now+=16_000_000L;
   motion.tickEntryFrame(now,true);
   var after=motion.pose();
   check(after.exposed()>=before.exposed()&&after.exposed()-before.exposed()<.075f,
      "a delayed paint resumes from the last position without jumping");
   if(after.scale()<1)check(after.exposed()==0,"cover enlargement still precedes disc movement");
  }
  check(missed==2&&motion.phase()==DiscTransition.Phase.OPEN,"both paths finish after repaint resumes");
 }
 private static DiscTransition opening(DiscSpeed speed){
  var m=new DiscTransition();
  m.setSpeed(speed);m.setStyle(DiscMotionStyle.JEWEL_CASE);m.enter();m.ready(T);
  return m;
 }
 private static void caseFrameStamps(){
  int samples=0;
  for(var speed:DiscSpeed.values())for(int hz:new int[]{60,75,90,120,144,165,240}){
   var m=opening(speed);
   var ideal=opening(speed);
   long period=Math.round(1e9/hz);
   long stamp=7*T;
   for(int i=1;i<=300&&m.entryAnimating();i++){
    long expected=T+i*period;
    // The listener alternates between punctual and half a frame late.
    long arrival=expected+(i%2==0?period/2:0);
    m.tickEntryFrame(arrival,true,stamp+i*period);
    ideal.tick(expected);
    check(m.pose().equals(ideal.pose()),"callback jitter changed case pose at "+hz+" Hz frame "+i);
    samples++;
   }
   check(m.phase()==DiscTransition.Phase.OPEN,"jittered case must finish at the original frame");
  }
  var m=opening(DiscSpeed.STANDARD);
  var ref=opening(DiscSpeed.STANDARD);
  long now=T,expected=T;
  // Real timer steps, coalescing and invalid stamps must break a consecutive
  // pair. The next real frame must not replay already displayed travel.
  for(long[] row:new long[][]{
      {16,1000,1,16},{24,1016,1,16},{8,0,1,8},{5,1032,1,5},{17,1048,0,0},
      {5,1064,1,5},{11,1064,1,11},{12,1000,1,12},{35,1016,1,25},
      {17,1400,1,17},{241,1641,1,25},{16,1657,1,16}}){
   now+=row[0]*1_000_000L;expected+=row[3]*1_000_000L;
   m.tickEntryFrame(now,row[2]!=0,row[1]*1_000_000L);
   ref.tick(expected);
   check(m.pose().equals(ref.pose()),"missed paint, fallback, cap or clock discontinuity at "+now);
  }
  m.enter();m.ready(T);m.tickEntryFrame(T+6_000_000L,true,1_673_000_000L);
  ref=opening(DiscSpeed.STANDARD);ref.tick(T+6_000_000L);
  check(m.pose().equals(ref.pose()),"reopening must not inherit an earlier timestamp");
  for(var style:new DiscMotionStyle[]{DiscMotionStyle.CLASSIC,DiscMotionStyle.ROLLING}){
   m=new DiscTransition();m.setStyle(style);m.enter();m.ready(T);
   ref=new DiscTransition();ref.setStyle(style);ref.enter();ref.ready(T);
   for(int i=1;i<=68;i++){
    now=T+i*16_000_000L+(i%2)*4_000_000L;
    m.tickEntryFrame(now,true,6*T+i*16_000_000L);ref.tick(now);
    check(m.pose().equals(ref.pose()),"non-case entry changed");
   }
  }
  System.out.println("PASS case clock: "+samples+" jittered poses, 3 speeds, 7 rates, timer, coalescing, clock reset and other styles");
 }
 public static void main(String[] args){
  caseFrameStamps();
  checkVisibleFrames(true);checkVisibleFrames(false);
  // Quiet start/end: distance in the first/last 10 ms is much lower than the
  // middle 10 ms. Each endpoint remains exactly bounded and unchanged in time.
  float begin=exposure(10_000_000),middle=exposure(355_000_000)-exposure(345_000_000),end=1-exposure(690_000_000);
  check(begin<middle/100&&end<middle/100,"quiet entry endpoints, not a duration slowdown");
  float prev=0;for(int us=0;us<=700_000;us+=100){float e=exposure(us*1000L);check(e>=prev&&e>=0&&e<=1,"dense bounded monotonic entry");prev=e;}
  check(exposure(700_000_000L)==1,"700 ms full eject retained");
  int sequences=0;
  for(boolean page:new boolean[]{false,true})for(int ms:new int[]{1,5,10,30,70,120,200,350,500,600,660,690,699}){
   long s=start(page),at=s+ms*1_000_000L;var m=entry(page);m.tick(at-100_000L);float before=m.pose().exposed();m.tick(at);var pose=m.pose();
   float incoming=(pose.exposed()-before)/.0001f;var calls=new AtomicInteger();m.close(at,calls::incrementAndGet);
   check(m.pose().equals(pose),"request retains exact pose");
   m.close(at,()->{throw new AssertionError("repeated close replaced completion");});
   m.tick(at+100_000L);float outgoing=(m.pose().exposed()-pose.exposed())/.0001f;
   check(Math.abs(outgoing-incoming)<.015f,"interrupted return preserves initial velocity: "+ms+"ms, "+incoming+" -> "+outgoing);
   float maximum=pose.exposed(),last=pose.exposed();boolean returning=false;
   for(int sample=1;sample<=750;sample++){
    m.tick(at+sample*1_000_000L);var p=m.pose();
    check(Float.isFinite(p.exposed())&&p.exposed()>=0&&p.exposed()<=1&&p.centered()>=0&&p.centered()<=1,"bounded pose without overshoot");
    maximum=Math.max(maximum,p.exposed());if(p.exposed()<last-1e-7f)returning=true;
    if(returning)check(p.exposed()<=last+1e-6f,"single turn, no repeated bounce");
    if(!returning&&page)check(Math.abs(p.centered()+p.exposed()-1)<1e-6f,"cover follows page-entry brake without a jump");
    if(sample>=80)check(p.exposed()<=last+1e-6f,"braking ends within 80 ms");
    if(calls.get()>0)check(p.exposed()==0&&m.finished(),"return callback runs only after hidden");last=p.exposed();
   }
   check(maximum>=pose.exposed()&&calls.get()==1&&m.finished(),"bounded one-shot completion within 730 ms");
   m.tick(at+10_000_000_000L);check(calls.get()==1,"late timer cannot repeat callback");sequences++;
  }
  // The final open state still returns in 650 ms, with a quiet endpoint.
  var m=entry(false);m.tick(T+700_000_000L);var calls=new AtomicInteger();m.close(T+800_000_000L,calls::incrementAndGet);
  m.tick(T+810_000_000L);check(1-m.pose().exposed()<middle/100,"quiet retract start");
  m.tick(T+1_440_000_000L);check(m.pose().exposed()<middle/100&&calls.get()==0,"quiet retract end before completion");
  m.tick(T+1_450_000_000L);check(calls.get()==1&&m.finished(),"650 ms normal retract retained");
  // Lifecycle cancellation must cancel the brake as well as the return.
  m=entry(false);m.tick(T+350_000_000L);m.close(T+350_000_000L,calls::incrementAndGet);int count=calls.get();m.reset();m.tick(T+5_000_000_000L);check(calls.get()==count,"reset cancels pending callback");
  m.trackChanged();m.trackReady(T);m.tick(T+700_000_000L);check(m.phase()==DiscTransition.Phase.OPEN&&m.pose().exposed()==1,"new track has no stale brake");
  System.out.println("PASS smooth motion: 7001 entry samples, "+sequences+" interrupted page/track sequences, pose/velocity continuity, bounded <=80ms braking, single reversal, exact 700/650ms endpoints and callback cancellation");
 }
}
