package io.github.tigerjx95.spwcdprobe;

import java.awt.Frame;
import java.awt.GraphicsDevice;

/** Per-window mode hint and per-action Compose timing. No render or timer ownership. */
final class FramePacing {
 private FramePacing(){}
 static final long SECOND=1_000_000_000L;
 static long period(int hz){return hz>=24&&hz<=500?Math.round((double)SECOND/hz):0;}
 static long spinSlack(int hz){
  long p=period(hz);
  return p==0?2_000_000L:Math.clamp(p/4,1_000_000L,4_000_000L);
 }
 // The player's own window can move between displays. Never consult the default
 // monitor or infer the physical scan rate from an uncapped Compose callback.
 static final class Display {
  private GraphicsDevice device;
  private long next;
  private int hz;
  int hz(){return hz;}
  boolean poll(Frame window,long now){
   try{
    var gc=window==null?null:window.getGraphicsConfiguration();
    return sample(gc==null?null:gc.getDevice(),now);
   }catch(RuntimeException|LinkageError unavailable){
    return update(0);
   }
  }
  boolean sample(GraphicsDevice screen,long now){
   try{
    if(screen==device&&now<next)return false;
    device=screen;
    next=now+2*SECOND;
    var mode=screen==null?null:screen.getDisplayMode();
    return update(mode==null?0:mode.getRefreshRate());
   }catch(RuntimeException|LinkageError unavailable){
    return update(0);
   }
  }
  private boolean update(int value){
   int valid=period(value)==0?0:value;
   if(hz==valid)return false;
   hz=valid;return true;
  }
 }

 // Only learn from successive host stamps for distinct painted poses. Timer
 // ticks, a missed paint and a display change break the sample sequence.
 static final class Cadence {
  private final long[] recent=new long[5],sorted=new long[5];
  private int count,index;
  private long display,median;
  void displayHz(int hz){
   long p=period(hz);
   if(p!=display){display=p;reset();}
  }
  void reset(){count=index=0;median=0;}
  long reference(){return Math.max(display,median);}
  long single(long ceiling){
   long p=reference();
   return Math.min(ceiling,p!=0?p:period(60));
  }
  long bridgeDelay(){
   long p=reference();
   // Don't compete for ownership until the host has actually supplied
   // three samples. Retain the old watchdog on startup and slow hosts.
   return median==0?DiscTransition.MAX_CASE_DRAW_STEP_NS:
       Math.min(DiscTransition.MAX_CASE_DRAW_STEP_NS,p+p/2);
  }
  long bridgeBudget(long interval,long ceiling){
   return interval>=bridgeDelay()&&reference()!=0?single(ceiling):ceiling;
  }
  long hostBudget(long interval,long ceiling){
   long p=reference();
   if(median!=0&&interval>2*p){
    // Charge one visible step only. Drop the estimate so a genuine
    // transition to a slower host clock can settle without throttling.
    reset();
    return Math.min(p,ceiling);
   }
   if(interval<2_000_000L||interval>DiscTransition.MAX_CASE_DRAW_STEP_NS){
    reset();
    return display!=0&&interval>2*DiscTransition.MAX_CASE_DRAW_STEP_NS?single(ceiling):ceiling;
   }
   recent[index]=interval;
   index=(index+1)%recent.length;
   if(count<recent.length)count++;
   if(count>=3){
    System.arraycopy(recent,0,sorted,0,count);
    java.util.Arrays.sort(sorted,0,count);
    median=sorted[count/2];
   }
   return ceiling;
  }
 }

 // Carry the linear position in nanoseconds until projection. A reversal uses
 // the same cursor. Direct input or a reset can supply a new absolute position.
 static final class Axis {
  private final long duration;
  private long position;
  private float published;
  Axis(long duration){this.duration=duration;}
  float advance(float from,boolean forward,long elapsed){
   if(from!=published)position=Math.round((double)from*duration);
   long dt=Math.clamp(elapsed,0L,DiscTransition.MAX_CASE_DRAW_STEP_NS);
   position=Math.clamp(position+(forward?dt:-dt),0L,duration);
   published=(float)((double)position/duration);
   return published;
  }
 }
}
