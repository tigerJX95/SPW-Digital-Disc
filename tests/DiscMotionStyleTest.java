package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.DiscTransition.Phase.*;

public final class DiscMotionStyleTest {
 private static final long MS=1_000_000L;
 private static final long START=1_000*MS;

 private static void check(boolean condition,String message){
  if(!condition)throw new AssertionError(message);
 }

 private static void travelEffects(){
  for(int amount:new int[]{0,25,50,100}){
   float peakAngle=360f*DiscExposure.fraction(amount);
   check(DiscMotionStyle.ROLLING.roll(0,amount)==-peakAngle&&DiscMotionStyle.ROLLING.roll(1,amount)==0,"roll arrives at the original artwork orientation");
   check(DiscMotionStyle.ROLLING.roll(.5f,amount)==-peakAngle*.5f,"half travel has half the roll remaining");
   check(DiscMotionStyle.CLASSIC.roll(.5f,amount)==0,"classic slide does not rotate during travel");
  }
 }

 public static void main(String[] args){
  travelEffects();
  for(var style:DiscMotionStyle.values())for(var speed:DiscSpeed.values()){
   var motion=new DiscTransition();
   motion.setStyle(style);motion.setSpeed(speed);
   motion.enterFromPlaybackBar();motion.ready(START);
   var fade=new CoverSignatureFade();
   long now=START;
   while(motion.phase()!=OPEN&&now<START+2_000*MS){
    motion.tick(now);
    var signature=fade.sample(motion.phase(),false,true,CoverSignatureFade.Reveal.SWEEP,true,now);
    check(!signature.visible(),"first signature waits for a settled "+style+" frame at "+speed);
    now+=10*MS;
   }
   check(motion.phase()==OPEN,"all entries settle flat at "+speed);
   check(fade.sample(OPEN,false,true,CoverSignatureFade.Reveal.SWEEP,true,now).visible(),"first reveal starts on the new animation clock");
   motion.trackChanged();motion.trackReady(now);
   motion.tick(now+2_000*MS);
   fade.reset();
   check(fade.sample(motion.phase(),false,true,CoverSignatureFade.Reveal.SWEEP,false,now+2_000*MS).progress()==1&&!fade.active(),
       "the same-album signature skips the reveal after a "+style+" track change");
   int[] completed={0};
   motion.close(now+2_000*MS,()->completed[0]++,true,true);
   motion.tick(now+4_000*MS);
   check(completed[0]==1&&motion.finished()&&motion.pose().exposed()==0,
       "each style completes native return once with no visual residue");
  }
  System.out.println("PASS both transition styles, rolling orientation, speeds and signature gating");
 }
}
