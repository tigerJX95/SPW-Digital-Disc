package io.github.tigerjx95.spwcdprobe;

import java.util.function.Consumer;

/**
 * Consecutive natural OPEN draws, including fast control pairs. A gap is
 * between Canvas starts. The second endpoint cannot retroactively cause a
 * stall before its own draw. No per-frame strings, images or additional timer.
 */
final class CaseHingeTrace {
 // These flags are set by the actual painter, never by a lift threshold.
 static final int FRONT=1,INSIDE=2,TRAY_CUT=4,GLASS_CUT=8,INNER_CACHE=16,LIGHT=32;
 private static final int EDGE=64,SPINE=128,OTHER_EDGE=256,MESH=512,SHADE=1024,
      CD_USED=2048,CD_HIT=4096,SPINE_PRINT=8192;
 static final int LIMIT=18;
 private final long command;
 private final CaseTrial trial;
 private final Pair[] pairs=new Pair[LIMIT];
 private int count,omitted;
 private Frame last=new Frame(),current=new Frame();
 private boolean ready;
 private long priorGap=-1;

 CaseHingeTrace(long command,CaseTrial trial){
  this.command=command;this.trial=trial;
  for(int i=0;i<LIMIT;i++)pairs[i]=new Pair();
 }

 // Perpendicular span of the broad face at its horizontal midline, in
 // thousandths of a screen pixel. Project both midpoints and remove their
 // displacement parallel to the projected vertical axis. A missing face
 // is different from a subpixel face. Only used for non-flattened OPEN.
 static int span(JewelCaseOrbit.Panel p,float size){
  var c=p.center();var u=p.u();var v=p.v();
  double w=c.perspective(),z=u.z()/JewelCaseOrbit.CAMERA,vz=v.z()/JewelCaseOrbit.CAMERA;
  double vx=v.x()*w+c.x()*vz,vy=v.y()*w+c.y()*vz;
  double ux=u.x()*w+c.x()*z,uy=u.y()*w+c.y()*z;
  double denom=(w*w-.25*z*z)*Math.hypot(vx,vy);
  if(!(denom>0&&size>0))return -1;
  double value=size*1000.0*Math.abs(ux*vy-uy*vx)/denom;
  return value<=Integer.MAX_VALUE?(int)Math.round(value):-1;
 }

 private static final class Frame {
  long start,cpu;
  int bp,flags,width;
  String tray;
  void copy(Frame other){
   start=other.start;cpu=other.cpu;bp=other.bp;flags=other.flags;width=other.width;tray=other.tray;
  }
  boolean has(int flag){return (flags&flag)!=0;}
  String face(){return has(FRONT)?"FRONT":has(INSIDE)?"INSIDE":has(EDGE|SPINE|OTHER_EDGE)?"EDGE":"NONE";}
  String rim(){return !has(FRONT)?"NA":has(MESH)?"MESH":"VECTOR";}
  String cd(){return !has(CD_USED)?"NONE":has(CD_HIT)?"HIT":"DIRECT";}
  String fields(String suffix){
   return " face"+suffix+"="+face()+" spanMilliPx"+suffix+"="+width+" rim"+suffix+"="+rim()
       +" trayCut"+suffix+"="+has(TRAY_CUT)+" glassCut"+suffix+"="+has(GLASS_CUT)
       +" frontLight"+suffix+"="+has(LIGHT)+" innerCache"+suffix+"="+has(INNER_CACHE)
       +" lidSpine"+suffix+"="+has(SPINE)+" lidEdge"+suffix+"="+has(EDGE)+" cap"+suffix+"="+has(OTHER_EDGE)
       +" shade"+suffix+"="+has(SHADE)+" spinePrint"+suffix+"="+has(SPINE_PRINT)
       +" tray"+suffix+"="+tray+" cd"+suffix+"="+cd();
  }
 }
 private static final class Pair {
  final Frame from=new Frame(),to=new Frame();
  long before,after=-1,callback;
  boolean changed,slow;
 }
 void paint(long start,long cpu,long callback,JewelCaseHinge.View view,float size,int path,
            boolean mesh,int swing,String tray,boolean attempted,boolean hit){
  if(start<command||view.flatten()!=0||!Float.isFinite(view.lift())||tray==null){
   ready=false;priorGap=-1;return;
  }
  Frame f=current;
  f.start=start;f.cpu=cpu;f.bp=Math.round(view.lift()*10000);f.tray=tray;
  f.flags=path|(mesh&&(path&FRONT)!=0?MESH:0)|((swing&CasePhaseTrace.SHADOW_CUT)!=0?SHADE:0)
       |((swing&CasePhaseTrace.SPINE_PRINT)!=0?SPINE_PRINT:0)|(attempted?CD_USED:0)|(attempted&&hit?CD_HIT:0);
  f.width=-1;
  for(int i=view.lidStart();i<view.lidEnd();i++){
   var panel=view.panels().get(i);
   switch(panel.face()){
    case FRONT->{if(f.has(FRONT))f.width=span(panel,size);}
    case BACK->{if(f.has(INSIDE))f.width=span(panel,size);}
    case EDGE->f.flags|=EDGE;
    case SPINE->f.flags|=SPINE;
    default->f.flags|=OTHER_EDGE;
   }
  }
  if(ready&&start>last.start&&f.bp>=last.bp){
   long elapsed=start-last.start;
   if(count>0&&pairs[count-1].to.start==last.start)pairs[count-1].after=elapsed;
   boolean slow=elapsed>=CaseWaitProbe.Timeline.MIN_GAP;
   boolean changed=f.flags!=last.flags||!tray.equals(last.tray);
   if(changed||slow){
    if(count==LIMIT)omitted++;
    else{
     Pair p=pairs[count++];
     p.from.copy(last);p.to.copy(f);p.before=priorGap;p.callback=callback;
     p.changed=changed;p.slow=slow;
    }
   }
   priorGap=elapsed;
  }else priorGap=-1;
  current=last;last=f;ready=true;
 }
 private static long micros(long t){return t<0?-1:t/1000;}
 void emit(boolean interrupted,String tail,Consumer<String> write){
  for(int i=0;i<count;i++){
   var p=pairs[i];var a=p.from;var b=p.to;
   write.accept("CASE_HINGE action=OPEN status="+(interrupted?"INTERRUPTED":"OK")+" trial="+trial
       +" pair="+(i+1)+" omitted="+omitted+" reason="+(p.changed?p.slow?"BOTH":"SWITCH":"SLOW")
       +" fromBp="+a.bp+" toBp="+b.bp+" peakStartUs="+micros(a.start-command)+" peakEndUs="+micros(b.start-command)
       +" maxGapUs="+micros(b.start-a.start)+" gapHostCallbackUs="+(p.callback>0?micros(p.callback):-1)
       +" beforeGapUs="+micros(a.cpu)+" afterGapUs="+micros(b.cpu)
       +" prevGapUs="+micros(p.before)+" nextGapUs="+micros(p.after)
       +a.fields("From")+b.fields("To")+tail);
  }
 }
}
