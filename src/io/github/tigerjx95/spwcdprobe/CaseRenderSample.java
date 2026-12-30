package io.github.tigerjx95.spwcdprobe;

import java.util.concurrent.ForkJoinPool;

/**
 * Best-effort telemetry for an already late Direct3D frame. Read only
 * the named Skiko blocking workers in the same thread group. No hooks,
 * device calls, synchronous waits, stack text, thread identifiers or paths.
 * This describes a single observation, not a GPU timer or root cause.
 */
final class CaseRenderSample implements Runnable {
 private static final String D3D="org.jetbrains.skiko.renderer.Direct3DRenderer";
 private static final String WORKER="skiko-dispatcher-to-block-on";
 private final ThreadGroup group;
 private final long queued;
 private volatile boolean closed;
 private volatile Observation sample;
 record Observation(String phase,long start,long finish){}
 CaseRenderSample(ThreadGroup group,long queued){this.group=group;this.queued=queued;}
 static CaseRenderSample submit(long now){
  try{
   var request=new CaseRenderSample(Thread.currentThread().getThreadGroup(),now);
   ForkJoinPool.commonPool().execute(request);
   return request;
  }catch(RuntimeException|LinkageError unavailable){return null;}
 }
 @Override public void run(){
  long start=System.nanoTime();
  if(closed||start-queued>24_000_000L||group==null)return;
  String phase;
  try{phase=observe();}
  catch(RuntimeException|LinkageError unavailable){phase="UNAVAILABLE";}
  if(!closed)sample=new Observation(phase,start,System.nanoTime());
 }
 private String observe(){
  // Never walk a parent or child group. If the window's group is large,
  // return no classification instead of looking at a partial list.
  Thread[] threads=new Thread[256];
  int count=group.enumerate(threads,false);
  if(count>=threads.length)return "LIMIT";
  String active=null;
  int seen=0;
  for(int i=0;i<count&&!closed;i++){
   Thread thread=threads[i];
   if(thread==null||!WORKER.equals(thread.getName()))continue;
   if(++seen>4)return "LIMIT";
   if(thread.getState()==Thread.State.TIMED_WAITING||thread.getState()==Thread.State.WAITING)continue;
   String current=classify(thread.getStackTrace());
   if(current==null)continue;
   if(active!=null)return "MULTIPLE";
   active=current;
  }
  return active!=null?active:seen==0?"UNAVAILABLE":"NO_D3D_FRAME";
 }
 static String classify(StackTraceElement[] stack){
  for(var call:stack){
   if(!D3D.equals(call.getClassName()))continue;
   switch(call.getMethodName()){
    case "waitForNextFrame":return "FRAME_WAIT";
    case "waitForComposition":return "COMPOSITION_WAIT";
    case "flush":case "flushFrame":return "FLUSH";
    case "swap":return "SWAP";
    case "initSurface":case "ensureContext":case "changeSize":return "SURFACE";
    case "drawFrame":return "DRAW";
    case "drawAndSwap":return "RENDER";
   }
  }
  return null;
 }
 Observation stop(long draw){
  closed=true;
  var s=sample;
  return s!=null&&s.start()>=queued&&s.finish()<=draw?s:null;
 }
}
