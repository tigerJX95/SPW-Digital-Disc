package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Deterministic source, clock and output fixtures. No Skia runtime or sleep needed. */
public final class GeneratedCdRecoveryTest {
 private static final long SECOND=1_000_000_000L;
 // Fake captures do not dereference a native cover.
 private static final GeneratedCdRaster.Key A=new GeneratedCdRaster.Key(null,null,1,680,null,false);
 private static final GeneratedCdRaster.Key B=new GeneratedCdRaster.Key(null,null,1,679,null,false);
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static void await(CountDownLatch latch)throws Exception{
  check(latch.await(10,TimeUnit.SECONDS),"worker did not settle");
 }
 private static final class Probe implements GeneratedCdRaster.Capture,AutoCloseable {
  final AtomicLong now=new AtomicLong(Long.MAX_VALUE-SECOND);
  final LinkedBlockingQueue<String> messages=new LinkedBlockingQueue<>();
  final GeneratedCdRaster cache=new GeneratedCdRaster(messages::add,now::get,this);
  final AtomicInteger attempts=new AtomicInteger(),inputs=new AtomicInteger(),outputs=new AtomicInteger();
  final CountDownLatch started=new CountDownLatch(1),unblock=new CountDownLatch(1),retired=new CountDownLatch(1);
  final CountDownLatch firstSnapshotReleased=new CountDownLatch(1);
  String failure="";
  int failThrough=1,painted;
  boolean blockFirst;

  public GeneratedCdRaster.Snapshot snapshot(GeneratedCdRaster.Key key){
   int id=attempts.incrementAndGet();
   if(id<=failThrough&&failure.equals("SNAPSHOT"))throw new IllegalStateException("snapshot");
   inputs.incrementAndGet();
   return new GeneratedCdRaster.Snapshot(){
    boolean closed;
    public DiscSurfaceRaster.Raster bake(GeneratedCdRaster.Key request)throws Exception{
     check(!closed&&request==key,"bake requires a live exact snapshot");
     if(id==1&&blockFirst){
      started.countDown();
      // Simulate a rendering task that completes even after cancellation.
      try{await(unblock);}catch(InterruptedException stopped){await(unblock);}
     }
     if(id<=failThrough&&failure.equals("BAKE"))throw new IllegalStateException("bake");
     if(id<=failThrough&&failure.equals("BINDING"))throw new NoSuchMethodError("setter");
     outputs.incrementAndGet();
     return new DiscSurfaceRaster.Raster(){
      boolean disposed;
      public void draw(DrawScope scope,float x,float y,float size){
       check(!disposed,"retired raster drawn");
       if(id<=failThrough&&failure.equals("DRAW"))throw new IllegalStateException("draw");
       painted=id;
      }
      public void close(){
       check(!disposed,"raster released twice");disposed=true;
       outputs.decrementAndGet();
       if(id==1)retired.countDown();
      }
     };
    }
    public void close(){
     check(!closed,"snapshot released twice");closed=true;inputs.decrementAndGet();
     if(id==1)firstSnapshotReleased.countDown();
    }
   };
  }
  void expect(String fragment)throws Exception{
   String line=messages.poll(10,TimeUnit.SECONDS);
   check(line!=null&&line.contains(fragment),"expected "+fragment+", got "+line);
  }
  boolean draw(){return cache.draw(A,null,0,0,680);}
  public void close(){
   unblock.countDown();
   cache.close();
   check(inputs.get()==0&&outputs.get()==0,"unreleased resources");
  }
 }

 private static void retry(String stage)throws Exception{
  try(var f=new Probe()){
   f.failure=stage;
   f.cache.prepare(A);
   if(stage.equals("DRAW")){f.expect("_READY");check(!f.draw(),"live draw fallback");}
   f.expect("stage="+stage);
   check(!f.draw()&&!f.cache.ready(A),"failure must fall back");
   f.now.addAndGet(5*SECOND-1);
   for(int i=0;i<100;i++)f.cache.prepare(A);
   check(f.attempts.get()==1&&!f.cache.needsPreparation(A,true),"retry during cooldown");
   f.now.incrementAndGet();
   check(!f.cache.requested(A)&&f.cache.needsPreparation(A,true),"expired request remained sticky");
   f.cache.prepare(A,true,false);
   check(f.attempts.get()==1,"retry during travel");
   for(int i=0;i<100;i++)f.cache.prepare(A,true,true);
   f.expect("origin=VISIBLE");
   check(f.draw()&&f.painted==2&&f.attempts.get()==2,"same key recovery after "+stage);
  }
 }
 private static void bounded()throws Exception{
  try(var f=new Probe()){
   f.failure="DRAW";f.failThrough=4;
   for(int seconds:new int[]{5,10,20,0}){
    f.cache.prepare(A);f.expect("_READY");
    check(!f.draw(),"draw failure");
    f.expect("retryMs="+seconds*1000+" ");
    if(seconds>0){
     f.now.addAndGet(seconds*SECOND-1);
     check(!f.cache.needsPreparation(A,true),"short cooldown");
     f.now.incrementAndGet();
    }
   }
   f.now.addAndGet(600*SECOND);
   for(int i=0;i<100;i++)f.cache.prepare(A);
   check(f.attempts.get()==4,"repeated draw failures exhausted");
   f.cache.prepare(B);f.expect("_READY");
   check(f.cache.draw(B,null,0,0,679)&&f.painted==5,"new request bypasses exhausted key");
  }
  try(var f=new Probe()){
   f.failure="BINDING";
   f.cache.prepare(A);f.expect("disabled=true");
   f.now.addAndGet(60*SECOND);
   f.cache.prepare(B);
   check(f.attempts.get()==1&&!f.draw(),"fixed binding failure must stop only this cache");
   // The failure message is published in catch. Ownership ends in the worker's
   // finally block, which can run after the observing thread reads that message.
   await(f.firstSnapshotReleased);
  }
 }
 private static void stale(boolean close,boolean failFirst)throws Exception{
  try(var f=new Probe()){
   f.blockFirst=true;
   if(failFirst)f.failure="BINDING";
   f.cache.prepare(A);await(f.started);
   f.cache.prepare(B);
   if(close)f.cache.close();else f.cache.prepare(A); // exact same Key instance
   f.unblock.countDown();
   if(close){
    await(f.retired);
    f.cache.prepare(A);
    check(f.attempts.get()==2&&!f.draw()&&f.messages.isEmpty(),"late result after close");
   }else{
    f.expect("_READY");
    check(f.draw()&&f.painted==3&&f.messages.isEmpty(),"stale result overwrote replacement");
   }
  }
 }
 public static void main(String[] args)throws Exception{
  for(String stage:new String[]{"SNAPSHOT","BAKE","DRAW"})retry(stage);
  bounded();stale(false,false);stale(false,true);stale(true,false);
  System.out.println("PASS generated CD 5/10/20 s backoff, 100 duplicates, snapshot/bake/draw recovery, binding, A-B-A, shutdown and ownership");
 }
}
