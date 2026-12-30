package io.github.tigerjx95.spwcdprobe;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.jetbrains.skia.Canvas;

/** One ticket per idle draw. All methods except Job.run are called on
 * the player UI thread. No window or Canvas is sent to the worker. */
final class TransitionWarmup implements AutoCloseable {
 // ENTERING can queue the recording worker but never touch a live Canvas.
 enum Page { PRIMARY, ENTERING, SECONDARY, VIEWER }
 record Key(DiscSettings.Packaging packaging,boolean vinyl,boolean custom,boolean reel){
  Key(DiscSettings.Packaging packaging,boolean vinyl,boolean custom){this(packaging,vinyl,custom,false);}
  boolean generatedJewelCd(){return packaging==DiscSettings.Packaging.JEWEL&&!vinyl&&!custom&&!reel;}
  Key forReel(){return new Key(packaging,false,custom,true);}
  Key(DiscSettings.Packaging packaging,boolean vinyl){this(packaging,vinyl,false);}
  Key withLocalDisc(){return new Key(packaging,vinyl,true,reel);}
  static Key forStyle(DiscMotionStyle motion,DiscSettings.Packaging stock,boolean vinyl,int amount){
   if(amount<=0||motion==DiscMotionStyle.CLASSIC)return null;
   return new Key(motion==DiscMotionStyle.ROLLING?null:stock,vinyl);
  }
  String name(){return packaging==null?"ROLLING":packaging.name();}
 }
 private static final long IDLE=250_000_000L,SPACING=175_000_000L,DEADLINE=300_000_000L;
 private final HashSet<Key> finished=new HashSet<>();
 private final HashMap<Key,Integer> submitted=new HashMap<>();
 synchronized String lastStep(){return lastStep;}
 private final Consumer<String> report;
 // Only the optional RC37 comparison can issue a host-canvas ticket on
 // the booklet. The recorder and the other two pages keep the same jobs.
 private final boolean replaySecondary;
 private Key key;
 private Job job;
 private long due,issued,serial;
 private int index,used;
 private Key lastKey;
 private Page lastPage;
 private String lastStep;
 private long lastSubmission;
 synchronized String recent(Key route,long now){
  if(lastKey==null||!lastKey.equals(route)||now<lastSubmission)return " lastWarmStep=NONE";
  return " lastWarmStep="+lastStep+" lastWarmPage="+lastPage+" sinceWarmUs="+(now-lastSubmission)/1000;
 }
 private Page issuedPage;
 private boolean pending;
 private long unreadyUntil,recheck;
 TransitionWarmup(Consumer<String> report){this(report,false);}
 TransitionWarmup(Consumer<String> report,boolean replaySecondary){
  this.report=report;this.replaySecondary=replaySecondary;
 }
 String secondaryMode(){return replaySecondary?"REPLAY":"RECORD_ONLY";}
 boolean canReplay(Page page){
  return page==Page.PRIMARY||page==Page.VIEWER||page==Page.SECONDARY&&replaySecondary;
 }
 synchronized String recording(Key target){
  if(target==null)return "NA";
  if(finished.contains(target))return complete(target)?"SUBMITTED":"SKIPPED";
  if(!target.equals(key)||job==null)return "IDLE";
  if(!job.result.isDone())return "PENDING";
  return job.result.getNow(null)==null?"SKIPPED":"READY";
 }
 private static final class Job implements Runnable,AutoCloseable {
  final Key key;
  final CompletableFuture<TransitionSamples> result=new CompletableFuture<>();
  final Page queuedPage;
  final long queued=System.nanoTime();
  final WeakReference<Thread> owner;
  volatile long buildUs;
  String buildDetails;
  boolean readyReported;
  Job(Key key,Page page){
   this.key=key;queuedPage=page;
   owner=key.packaging()==DiscSettings.Packaging.JEWEL?new WeakReference<>(Thread.currentThread()):null;
  }
  @Override public void run(){
   if(result.isDone())return;
   long start=System.nanoTime();
   // Share the same two-observation limit with the playback diagnostic.
   // Publish only scalars with the completed batch. No log callback on
   // the recording worker and no reference to a window or live artwork.
   CaseWaitProbe probe=owner==null?null:CaseWaitProbe.recording(start,owner,true);
   try{
    var batch=TransitionSamples.record(key,result::isDone);
    long end=System.nanoTime();
    buildUs=(end-start)/1000;
    if(probe!=null)buildDetails="state=BUILD page="+queuedPage+" queueUs="+(start-queued)/1000
        +" buildUs="+buildUs+probe.finishRecording(end);
    if(!result.complete(batch))batch.close();
   }catch(Exception|LinkageError unavailable){result.complete(null);}
   finally{if(probe!=null)probe.cancel();}
  }
  @Override public void close(){
   result.complete(null);
   var batch=result.getNow(null);
   if(batch!=null)batch.close();
  }
 }
 private void mark(String message){
  report.accept("FIRST_USE route="+key.name()+" vinyl="+key.vinyl()+" local="+key.custom()+" "+message);
 }
 synchronized boolean complete(Key target){return finished.contains(target)&&submitted.getOrDefault(target,0)==TransitionSamples.plan(target);}
 synchronized String progress(Key target){
  if(target==null||target.packaging()!=DiscSettings.Packaging.JEWEL)return " warm=NA";
  int mask=submitted.getOrDefault(target,0);
  return " warm="+Integer.bitCount(mask)+"/"+TransitionSamples.countFor(target)
      +" warmFront="+((mask&TransitionSamples.Step.FRONT.bit())!=0)
      +" warmBand="+((mask&TransitionSamples.Step.BAND.bit())!=0)
      +" warmTurn="+((mask&TransitionSamples.Step.TURN.bit())!=0)
      +(target.generatedJewelCd()?"":" warm050="+((mask&TransitionSamples.Step.EARLY_050.bit())!=0)
      +" warm075="+((mask&TransitionSamples.Step.EARLY_075.bit())!=0)
      +" warmEdge="+((mask&TransitionSamples.Step.EDGE.bit())!=0))
      +" warmReveal="+((mask&TransitionSamples.Step.REVEAL.bit())!=0)
      +" warmInside="+((mask&TransitionSamples.Step.INSIDE.bit())!=0);
 }
 synchronized void withdraw(long ticket){if(requested(ticket))pending=false;}
 synchronized boolean requested(long ticket){return pending&&ticket==serial;}
 // A null candidate cancels the ticket immediately. Keep a partially
 // submitted recording briefly across a UI interruption without waiting.
 long idle(Key candidate,long now,BooleanSupplier direct,Executor worker){
  return idle(candidate,now,direct,worker,Page.PRIMARY);
 }
 synchronized long idle(Key candidate,long now,BooleanSupplier direct,Executor worker,Page page){
  if((page==Page.ENTERING||page==Page.SECONDARY)&&
      (candidate==null||candidate.packaging()!=DiscSettings.Packaging.JEWEL))return 0;
  // Never allow a pending ticket from a previous page to leak into this page.
  if(pending&&issuedPage!=page)pending=false;
  if(candidate==null||finished.contains(candidate)){
   pending=false;
   if(key!=null){
    // Reuse the same small batch across entry and the first visit to
    // the viewer, even if the user pauses on the track list.
    if(unreadyUntil==0)unreadyUntil=now+9_000_000_000L;
    if(now>=unreadyUntil)reset();
    else due=now+IDLE;
   }
   return 0;
  }
  unreadyUntil=0;
  if(!candidate.equals(key)){
   reset();key=candidate;used=submitted.getOrDefault(candidate,0);index=Integer.bitCount(used);due=page==Page.SECONDARY?now:now+IDLE;
  }
  if(pending){
   if(now-issued<=DEADLINE)return 0;
   // A missing draw is not proof that the GPU saw this sample.
   pending=false;due=now+IDLE;
   if(++misses>=2)end("NO_DRAW");
   return 0;
  }
  if(job==null){
   if(recheck!=0&&now<recheck)return 0;
   if(!direct.getAsBoolean()){recheck=now+1_000_000_000L;return 0;}
   job=new Job(key,page);
   mark("state=QUEUED resumeAt="+index+" page="+page);
   try{worker.execute(job);}catch(RuntimeException unavailable){end("SKIP");}
   return 0;
  }
  if(page==Page.ENTERING||now<due||!job.result.isDone())return 0;
  var batch=job.result.getNow(null);
  if(batch==null||batch.count()!=TransitionSamples.countFor(key)){end("SKIP");return 0;}
  if(job.buildDetails!=null){
   mark(job.buildDetails);job.buildDetails=null;
  }
  if(!canReplay(page)){
   // A finished recording is reusable in the closed viewer. It has not
   // been submitted. In particular do not arm a ticket just to withdraw it.
   if(!job.readyReported){
    job.readyReported=true;
    mark("state=RECORDED page=SECONDARY mode=RECORD_ONLY count="+batch.count()+" buildUs="+job.buildUs);
   }
   return 0;
  }
  if(!direct.getAsBoolean()){end("BACKEND");return 0;}
  issuedPage=page;
  issued=now;pending=true;
  return ++serial;
 }
 private int misses;
 synchronized void coolDown(long now,long gap){
  if(gap>=45_000_000L&&key!=null)due=Math.max(due,now+Math.min(650_000_000L,2*gap));
 }
 synchronized boolean submit(long ticket,Key current,long now,Canvas canvas){
  if(!requested(ticket))return false;
  pending=false;
  if(now<issued||now-issued>DEADLINE||!key.equals(current)||canvas==null){
   due=now+IDLE;
   return false;
  }
  var batch=job.result.getNow(null);
  int at=TransitionSamples.next(used,key,issuedPage);
  var part=batch.get(at);
  try{
   int depth=canvas.getSaveCount();
   try{
    canvas.save();
    canvas.translate(1,1);
    part.picture().playback(canvas,null);
   }finally{canvas.restoreToCount(depth);}
   // Only a successful playback and restore advance the session.
   used|=1<<at;index=Integer.bitCount(used);submitted.put(key,used);misses=0;
   due=now+SPACING;
   lastKey=key;lastStep=part.name();lastPage=issuedPage;lastSubmission=now;
   mark("state=SUBMIT ticket="+ticket+" page="+issuedPage+" step="+part.name()+" tray="+part.tray()+" n="+index+"/"+batch.count()
        +" ticketUs="+Math.max(0,now-issued)/1000+" recordUs="+Math.max(0,System.nanoTime()-now)/1000);
   if(index==batch.count())end("SUBMITTED");
   return true;
  }catch(RuntimeException|LinkageError unavailable){end("SKIP");return false;}
 }
 private void end(String state){
  mark("state="+state+" parts="+index+" buildUs="+job.buildUs);
  // Never restart a failed optional pass on each observation.
  finished.add(key);reset();
 }
 private void reset(){
  if(job!=null)job.close();
  job=null;key=null;pending=false;unreadyUntil=recheck=0;index=misses=0;
 }
 @Override public synchronized void close(){reset();finished.clear();submitted.clear();lastKey=null;lastStep=null;lastPage=null;lastSubmission=0;}
}

