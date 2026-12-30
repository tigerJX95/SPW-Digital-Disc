package io.github.tigerjx95.spwcdprobe;
import java.util.Objects;
/** Monotonic rotation with a time-based start. Hidden/paused time is not replayed. */
final class DiscRotation {
 static final long PERIOD=20_000_000_000L;
 static final long STARTUP=240_000_000L;
 private Object track;
 private long last,runStarted,period=PERIOD;
 private boolean initialized,advancing,hinged;
 private double angle;
 // Interpolate onto the current display frame without consuming time
 // from the playback clock or changing pause/track state.
 float angleAt(long now){return (float)project(now);}
 // Project only a short residual. A stalled media observer must not cause
 // drawings of a paused or replaced record to run on without a sample.
 float drawAngle(long now){
  return angleAt(now-last>DiscTransition.MAX_CASE_DRAW_STEP_NS?last+DiscTransition.MAX_CASE_DRAW_STEP_NS:now);
 }
 float sample(Object current,boolean enabled,boolean playing,boolean visible,long now){
  return sample(current,enabled,playing,visible,now,PERIOD);
 }
 float sample(Object current,boolean enabled,boolean playing,boolean visible,long now,long nextPeriod){
  if(!initialized||!Objects.equals(track,current)){track=current;angle=0;advancing=false;initialized=true;last=now;}
  if(!enabled){angle=0;advancing=false;last=now;return 0;}
  now=Math.max(last,now);
  advance(now);
  period=nextPeriod;
  boolean next=playing&&visible&&current!=null;
  if(next&&!advancing)runStarted=now;
  last=now;advancing=next;
  return (float)angle;
 }
 // Freeze the last drawn angle before a lid moves. Playback, identity
 // and speed still update while the cover is in the way. A reversal
 // must never replace a parked angle with a newer unpainted timer pose.
 boolean parked(){return hinged;}
 boolean spinning(){return advancing&&!hinged;}
 void parkOnHinge(float displayed,long now){
  if(hinged)return;
  if(advancing)angle=displayed;
  hinged=true;
  last=Math.max(last,now);
 }
 // Only a completed open draw (or teardown) releases the clock.
 // The next 240 ms start here, with no time owing from the lid swing.
 void leaveHinge(long now){
  if(!hinged)return;
  hinged=false;
  last=Math.max(last,now);
  runStarted=last;
 }
 void hold(float displayedAngle,long now){
  angle=displayedAngle;
  last=now;
  advancing=false;
 }
 float freeze(long now){
  now=Math.max(last,now);advance(now);last=now;advancing=false;return (float)angle;
 }
 private void advance(long now){angle=project(now);}
 private double project(long now){
  if(hinged||!advancing||now<=last)return angle;
  return turned(last-runStarted,now-last);
 }
 private double turned(long age,long step){
  // Integrate smoothstep angular speed, so dropped frames cannot change
  // the angle. Apply the prior period through the current sample.
  double elapsed=step-(startupDeficit(age+step)-startupDeficit(age));
  return (angle+(elapsed%period)*360.0/period)%360;
 }
 private static double startupDeficit(long elapsed){
  if(elapsed>=STARTUP)return STARTUP*.5;
  double u=Math.max(0,(double)elapsed/STARTUP);
  return STARTUP*(u-u*u*u+.5*u*u*u*u);
 }
 void reset(){initialized=advancing=hinged=false;angle=0;}
}
