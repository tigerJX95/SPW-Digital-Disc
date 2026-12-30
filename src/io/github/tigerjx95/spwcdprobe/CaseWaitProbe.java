package io.github.tigerjx95.spwcdprobe;

import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Bounded passive observer. The delayed work keeps no renderer, song, plugin or frame callback.
 * It cannot invalidate a canvas or increment an animation. Sample only a gap which has already
 * lasted 40 ms. At most two observations per such gap, for case motion or one Direct3D warmup submission.
 */
final class CaseWaitProbe implements Runnable {
 private static final long FIRST=40_000_000L, SECOND=115_000_000L, LIMIT=6_000_000_000L;
 private final WeakReference<Thread> ui,recorder;
 private final long start;
 private final boolean schedule,oneShot;
 private volatile long last;
 private volatile Sample early,late;
 private long longest;
 private float previousPose=Float.NaN;
 private Sample firstPeak,lastPeak;
 private record Sample(long origin,long at,long end,String edt,String renderer,String worker){}
 CaseWaitProbe(long now,boolean schedule){this(now,schedule,false,null);}
 static CaseWaitProbe warm(long now,boolean schedule){
  return new CaseWaitProbe(now,schedule,true,null);
 }
 static CaseWaitProbe recording(long now,WeakReference<Thread> owner,boolean schedule){
  return new CaseWaitProbe(now,schedule,true,owner);
 }
 private CaseWaitProbe(long now,boolean schedule,boolean oneShot,WeakReference<Thread> owner){
  this.oneShot=oneShot;
  ui=owner==null?new WeakReference<>(Thread.currentThread()):owner;
  recorder=owner==null?null:new WeakReference<>(Thread.currentThread());
  last=start=now;this.schedule=schedule;
  if(schedule)later(FIRST);
 }
 private void later(long delay){
  if(last==0)return;
  try{CompletableFuture.delayedExecutor(Math.max(4_000_000L,delay),TimeUnit.NANOSECONDS).execute(this);}
  catch(RuntimeException|LinkageError ignored){ /* Telemetry is never required for a draw. */ }
 }
 private static boolean matches(Sample sample,long from){return sample!=null&&sample.origin==from;}
 public void run(){
  long from=last,now=System.nanoTime();
  if(!schedule||from==0||now-start>LIMIT||now<from)return;
  var thread=ui.get();
  if(thread==null||!thread.isAlive())return;
  long gap=now-from;
  boolean second=matches(early,from);
  if(gap>=(second?SECOND:FIRST)&&!matches(late,from)){
   try{
    String state=thread.getState().name();
    Thread recording=recorder==null?null:recorder.get();
    String worker=recording==null?null:recording.getState().name();
    var scan=new CaseRenderSample(thread.getThreadGroup(),now);
    scan.run();
    long end=System.nanoTime();
    var sample=scan.stop(end);
    if(sample!=null)observe(from,now,end,state,sample.phase(),worker);
   }catch(RuntimeException|LinkageError ignored){return;}
  }
  long origin=last;
  if(origin==0||oneShot&&matches(late,origin))return;
  long next=!matches(early,origin)?FIRST:matches(late,origin)?gap+SECOND:SECOND;
  // Recheck the origin even after the first snapshot. A new slow draw
  // may begin before a 115 ms follow-up is due. This does not increase
  // the two-stack-samples-per-gap budget.
  long delay=next-(System.nanoTime()-origin);
  later(oneShot?delay:Math.min(FIRST,delay));
 }
 void observe(long from,long begin,long end,String edt,String renderer){
  observe(from,begin,end,edt,renderer,null);
 }
 void observe(long from,long begin,long end,String edt,String renderer,String worker){
  if(from!=last||from==0||begin<from+FIRST||end<begin)return;
  var value=new Sample(from,begin,end,edt,renderer,worker);
  if(!matches(early,from))early=value;
  else if(begin>=from+SECOND&&!matches(late,from))late=value;
 }
 // UI thread. Associate a sample with its exact interval, never a nearby slow frame.
 void painted(long now){painted(now,null,Float.NaN);}
 void pose(float value){previousPose=value;}
 void painted(long now,Timeline timeline,float pose){
  long from=last;
  if(from==0||now<=from)return;
  last=now;
  long duration=now-from;
  if(duration>longest||timeline!=null&&duration>=Timeline.MIN_GAP){
   // Read each volatile once. The worker may already be observing the
   // following interval. Never attach that sample to a prior frame.
   Sample a=early,b=late;
   if(!matches(a,from)||a.end>now)a=null;
   if(!matches(b,from)||b.end>now)b=null;
   if(duration>longest){longest=duration;firstPeak=a;lastPeak=b;}
   if(timeline!=null&&duration>=Timeline.MIN_GAP)timeline.add(from,now,previousPose,pose,a,b);
  }
  previousPose=pose;
 }
 // Owned by one action, handed to the existing log writer at completion.
 // No thread, Canvas or scene is retained. Keep the eight longest gaps
 // and explicitly count any discarded intervals.
 static final class Timeline {
  static final long MIN_GAP=34_000_000L;
  private record Gap(long start,long end,float from,float to,Sample first,Sample second){
   long duration(){return end-start;}
  }
  private final long command;
  private final Gap[] gaps=new Gap[8];
  private int count,omitted;
  Timeline(long command){this.command=command;}
  private void add(long start,long end,float from,float to,Sample a,Sample b){
   if(start<command||!Float.isFinite(from)||!Float.isFinite(to))return;
   if(count==gaps.length){
    omitted++;
    int shortest=0;
    for(int i=1;i<count;i++)if(gaps[i].duration()<gaps[shortest].duration())shortest=i;
    if(end-start<=gaps[shortest].duration())return;
    System.arraycopy(gaps,shortest+1,gaps,shortest,count-shortest-1);
    count--;
   }
   gaps[count++]=new Gap(start,end,from,to,a,b);
  }
  private static String window(Gap g,boolean enter){
   if(g.to<g.from)return "OTHER";
   if(enter)return g.from<CaseEarlySwing.ENTER_END&&g.to>=CaseEarlySwing.ENTER_BEGIN?"ENTER_LID":"OTHER";
   if(g.from<CaseEarlySwing.EARLY_END&&g.to>=CaseEarlySwing.MID_BEGIN)return "CROSS";
   if(g.from<CaseEarlySwing.EARLY_END)return "EARLY";
   if(g.from<CaseEarlySwing.MID_END&&g.to>=CaseEarlySwing.HALF_BEGIN)return "CROSS";
   if(g.from<CaseEarlySwing.MID_END&&g.to>=CaseEarlySwing.MID_BEGIN)return "MID";
   return g.from<CaseEarlySwing.HALF_END&&g.to>=CaseEarlySwing.HALF_BEGIN?"HALF":"OTHER";
  }
  void emit(String action,boolean interrupted,String context,Consumer<String> write){
   boolean enter="ENTER".equals(action);
   for(int i=0;i<count;i++){
    var g=gaps[i];
    write.accept("CASE_WAIT_GAP action="+action+" window="+window(g,enter)
       +" status="+(interrupted?"INTERRUPTED":"OK")+" gapIndex="+(i+1)+" omitted="+omitted
       +" fromBp="+Math.round(g.from*10000)+" toBp="+Math.round(g.to*10000)
       +" maxGapUs="+g.duration()/1000+" peakStartUs="+(g.start-command)/1000+" peakEndUs="+(g.end-command)/1000
       +fields(g.first,"early")+fields(g.second,"late")+context);
   }
  }
 }
 // The cleanup runs on the already queued UI turn. Its timestamp and
 // the next draw are different observations. An idle gap alone does not
 // establish a render wait. Never carry a sample over to another ticket.
 private String observations(long end){
  cancel();
  Sample a=early,b=late;
  if(!matches(a,start)||a.end>end)a=null;
  if(!matches(b,start)||b.end>end)b=null;
  return fields(a,"early")+fields(b,"late");
 }
 String finishRecording(long end){return observations(end);}
 String finishWarm(long end,long returned,long released,String state){
  if(!oneShot||last==0)return null;
  String samples=observations(end);
  if(end<start||returned<start||returned>end)return null;
  long duration=(end-start)/1000;
  return " state="+state+" submitUs="+(returned-start)/1000+" observedUs="+duration
      +("FOLLOW".equals(state)?" nextDrawUs="+duration:"")
      +" releaseAtUs="+(released>=returned&&released<=end?Long.toString((released-start)/1000):"NA")
      +samples;
 }
 void cancel(){last=0;}
 private static String fields(Sample s,String key){
  if(s==null)return " "+key+"Render=NONE";
  return " "+key+"Render="+s.renderer+" "+key+"Edt="+s.edt+" "+key+"AtUs="+(s.at-s.origin)/1000
      +(s.worker==null?"":" "+key+"Worker="+s.worker);
 }
 String finish(long id,String action){
  cancel();
  return longest<34_000_000L?null:"CASE_WAIT lidId="+id+" action="+action+" gapUs="+longest/1000
      +fields(firstPeak,"early")+fields(lastPeak,"late");
 }
}
