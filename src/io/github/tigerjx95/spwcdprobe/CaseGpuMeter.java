package io.github.tigerjx95.spwcdprobe;

import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Sparse read-only samples of the host process's 3D engine activity. No
 * device calls, fences, host command list access, periodic polling or waits.
 * Raw counter deltas span two asynchronous reads, not individual GPU frames.
 */
final class CaseGpuMeter implements AutoCloseable {
 interface Counter extends AutoCloseable {
  void open();
  Values read();
  @Override void close();
 }
 record Values(long[] active,long[] ticks){}
 static final class Failure extends RuntimeException {
  Failure(String label){super(label);}
 }
 record Point(long mark,long readAt,long cost,Values values,String status){}
 private static final long MAX_LAG=15_000_000L, MAX_COST=10_000_000L;
 private final Consumer<String> report;
 private final ExecutorService worker;
 private final Supplier<Counter> factory;
 private volatile boolean stopped;
 private int opens,enters;
 // Single worker ownership from open through close.
 private Counter counter;
 private String unavailable="INITIALIZING";

 static CaseGpuMeter create(Consumer<String> report,String run,String page){
  if(!System.getProperty("os.name","").startsWith("Windows"))return null;
  if(Boolean.getBoolean("spw.digitaldisc.disableGpuCounters"))return null;
  return new CaseGpuMeter(report,()->new WinGpuCounters(),run,page);
 }
 CaseGpuMeter(Consumer<String> report,Supplier<Counter> factory,String run,String page){
  this.report=report;this.factory=factory;
  // One prime, one ENTER and four OPEN samples per plugin run.
  // No task is queued on continuous dragging, rotation or playback.
  // Keep this single daemon for the bounded capture session. Otherwise
  // the first click after an idle period could create another thread.
  worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(40),r->{
   var t=new Thread(r,"SPW Digital Disc GPU diagnostics");t.setDaemon(true);return t;
  });
  long queued=System.nanoTime();
  worker.execute(()->prime(run,page,queued));
 }
 private void release(){
  var old=counter;counter=null;
  if(old!=null)try{old.close();}catch(RuntimeException|LinkageError ignored){}
 }
 private void prime(String run,String page,long queued){
  if(stopped)return;
  long start=System.nanoTime();
  try{
   counter=factory.get();
   counter.open();
   counter.read(); // discard first collection and resolve native methods off the render thread
   unavailable=null;
  }catch(RuntimeException|LinkageError failure){
   unavailable=reason(failure);release();
  }
  long end=System.nanoTime();
  if(!stopped)report.accept("CASE_GPU_INIT pluginRun="+run+" page="+page+" source=PDH status="
      +(unavailable==null?"OK":unavailable)+" queueUs="+(start-queued)/1000+" initUs="+(end-start)/1000);
 }
 private static String reason(Throwable failure){
  return failure instanceof Failure f?f.getMessage():failure instanceof LinkageError?"API_UNAVAILABLE":"PDH_UNAVAILABLE";
 }
 private Point sample(long mark){
  long from=System.nanoTime();
  if(counter==null)return new Point(mark,from,0,null,unavailable);
  if(from-mark>MAX_LAG)return new Point(mark,from,0,null,"LATE");
  try{
   Values values=counter.read();
   long cost=System.nanoTime()-from;
   if(cost>MAX_COST){
    // Avoid repeatedly perturbing the measurement on a slow provider.
    unavailable="SLOW_COUNTER";release();
    return new Point(mark,from,cost,null,unavailable);
   }
   return new Point(mark,from,cost,values,"OK");
  }catch(RuntimeException|LinkageError failure){
   unavailable=reason(failure);release();
   return new Point(mark,from,System.nanoTime()-from,null,unavailable);
  }
 }
 // Use the busiest single 3D engine. Summing engines double-counts overlap.
 // Fail closed on a counter reset, stale provider timestamp or wrong timebase.
 static String result(Point a,Point b){
  if(a==null||b==null)return "status=NO_WINDOW gpuBusyUs=NA";
  long elapsed=b.readAt-a.readAt;
  long lag=Math.max(a.readAt-a.mark,b.readAt-b.mark);
  String timing=" targetUs="+Math.max(0,b.mark-a.mark)/1000+" windowUs="+Math.max(0,elapsed)/1000
      +" maxLagUs="+Math.max(0,lag)/1000+" maxReadUs="+Math.max(a.cost,b.cost)/1000;
  String why=!"OK".equals(a.status)?a.status:!"OK".equals(b.status)?b.status:null;
  if(why==null&&(a.readAt<a.mark||b.readAt<b.mark||lag>MAX_LAG||Math.max(a.cost,b.cost)>MAX_COST
      ||elapsed<1_000_000L||b.mark<=a.mark||a.cost>=elapsed))why="TIMING";
  if(why==null&&(a.values==null||b.values==null||a.values.active.length==0||
       a.values.active.length!=b.values.active.length||a.values.active.length!=a.values.ticks.length||
       b.values.active.length!=b.values.ticks.length))why="ENGINE_CHANGE";
  long best=-1,period=0;
  if(why==null)for(int i=0;i<a.values.active.length;i++){
   long delta=b.values.active[i]-a.values.active[i],ticks=b.values.ticks[i]-a.values.ticks[i];
   if(a.values.active[i]<0||a.values.ticks[i]<=0||delta<0||ticks<=0||delta>ticks){why="STALE_OR_RESET";break;}
   if(Math.abs(ticks-elapsed/100)>Math.max(20_000L,(a.cost+b.cost)/100+elapsed/1000)){
    why="CLOCK_MISMATCH";break;
   }
   if(delta>best){best=delta;period=ticks;}
  }
  if(why!=null)return "status="+why+" gpuBusyUs=NA"+timing;
  return "status=OK gpuBusyUs="+best/10+" counterUs="+period/10+" engines="+a.values.active.length+timing;
 }
 synchronized Capture start(String action,long id,String run,String trial,long now){
  if(stopped||worker.isShutdown())return null;
  if("ENTER".equals(action)){if(enters>=1)return null;enters++;}
  else if("OPEN".equals(action)){if(opens>=4)return null;opens++;}
  else return null;
  Capture c=new Capture(action,id,run,trial,"OPEN".equals(action)&&opens==4,now);
  c.enqueue(0,now);return c;
 }
 final class Capture {
  private final String action,run,trial;
  private final long id;
  private final boolean last;
  private final long command;
  // 0/6 bracket the action, 1 ends the early hinge window, 2/3
  // bracket MID or ENTER_LID, and 4/5 bracket HALF for OPEN only.
  // Start the counter a little before the target. The first pose in the
  // range can already end a long gap. Report the actual read boundaries.
  private static final float LEAD=.04f;
  private final Point[] points=new Point[7];
  private final Range middle=new Range(2),half=new Range(4);
  private boolean earlySeen,earlyPassed,done;
  private int earlyTo=-1;
  Capture(String action,long id,String run,String trial,boolean last,long command){
   this.action=action;this.id=id;this.run=run;this.trial=trial;this.last=last;this.command=command;
  }
  private void enqueue(int slot,long time){
   try{worker.execute(()->{if(!stopped)points[slot]=sample(time);});}
   catch(RejectedExecutionException ignored){}
  }
  // Only a fully closed OPEN can start a capture. Reuse the command
  // sample for 0% so a stall *before* the first hinge draw is included.
  // Do not interpolate missed poses or turn a reversal into a full window.
  void hinge(float lift,long now){
   if(done||half.passed||!"OPEN".equals(action)||!Float.isFinite(lift)||lift<0||lift>1)return;
   if(!earlyPassed){
    if(lift<CaseEarlySwing.EARLY_END){earlySeen=true;return;}
    earlyPassed=true;
    if(earlySeen){earlyTo=Math.round(lift*10000);enqueue(1,now);}
   }
   middle.observe(lift,CaseEarlySwing.MID_BEGIN,CaseEarlySwing.MID_END,now);
   half.observe(lift,CaseEarlySwing.HALF_BEGIN,CaseEarlySwing.HALF_END,now);
  }
  void travel(float position,long now){
   if(done||middle.passed||!"ENTER".equals(action)||!Float.isFinite(position)||position<0||position>1)return;
   middle.observe(position,CaseEarlySwing.ENTER_BEGIN,CaseEarlySwing.ENTER_END,now);
  }
  private final class Range {
   final int slot;
   int from=-1,to=-1;
   boolean seen,passed;
   Range(int slot){this.slot=slot;}
   void observe(float position,float low,float high,long now){
    if(passed||position<low-LEAD)return;
    if(position<high){
     if(from<0){from=Math.round(position*10000);enqueue(slot,now);}
     if(position>=low)seen=true;
    }else{
     passed=true;
     // A guard read alone does not validate a skipped target.
     if(seen){to=Math.round(position*10000);enqueue(slot+1,now);}
    }
   }
   String data(){return bounds(from,to)+interval(slot,slot+1);}
  }
  private String interval(int from,int to){
   Point a=points[from],b=points[to];
   String data=result(a,b);
   if(a==null||b==null||a.values==null||b.values==null)return data;
   return data+" readStartUs="+(a.readAt-command)/1000+" readEndUs="+(b.readAt-command)/1000;
  }
  private String bounds(int from,int to){
   if(from<0||to<0)return "fromPm=NA toPm=NA ";
   return "fromPm="+((from+5)/10)+" toPm="+((to+5)/10)+" fromBp="+from+" toBp="+to+" ";
  }
  private void log(String window,String data){
   if(stopped)return;
   report.accept("CASE_GPU action="+action+" lidId="+id+" trial="+trial+" pluginRun="+run+
     " scope=PLAYER_3D_MAX source=PDH gpuFrameUs=NA window="+window+" "+data);
  }
  void finish(long now,boolean interrupted){
   if(done)return;done=true;
   // One terminal work item follows all earlier markers on this worker.
   try{worker.execute(()->{
    if(stopped)return;
    try{
     if(interrupted){log("ACTION","status=INTERRUPTED gpuBusyUs=NA");return;}
     points[6]=sample(now);
     log("ACTION",interval(0,6));
     if("OPEN".equals(action)){
      log("EARLY",bounds(0,earlyTo)+interval(0,1));
      log("MID",middle.data());
      log("HALF",half.data());
     }else log("ENTER_LID",middle.data());
    }finally{
     if(last){unavailable="COMPLETE";release();worker.shutdown();}
    }
   });}catch(RejectedExecutionException ignored){}
  }
 }
 @Override public synchronized void close(){
  if(stopped)return;
  stopped=true;
  try{worker.execute(this::release);}catch(RejectedExecutionException ignored){}
  worker.shutdown();
 }
}
