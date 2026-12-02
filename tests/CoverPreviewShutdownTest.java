package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class CoverPreviewShutdownTest {
 public static void main(String[] args)throws Exception{
  // This regression runs in a fresh JVM. Keep both workers occupied until after shutdown.
  System.setProperty("java.util.concurrent.ForkJoinPool.common.parallelism","2");
  var pool=ForkJoinPool.commonPool();
  if(pool.getParallelism()!=2)throw new AssertionError("two common-pool workers required");
  var occupied=new CountDownLatch(2);
  var release=new CountDownLatch(1);
  for(int i=0;i<2;i++)pool.execute(()->{
   occupied.countDown();
   try{release.await();}
   catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
  });
  var calls=new AtomicInteger();
  var album=new DiscSettings.AlbumKey("Test",null,0,null);
  var first=new FramingAlbumLibrary.Entry(album,List.of("first"));
  var next=new FramingAlbumLibrary.Entry(album,List.of("next"));
  var image=new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB);
  try(var preview=new PlayingCoverPreview(entry->{
   calls.incrementAndGet();
   return CompletableFuture.completedFuture(image);
  })){
   if(!occupied.await(5,TimeUnit.SECONDS))throw new AssertionError("workers did not start");
   var background=preview.request(first);
   var opening=preview.forOpening(next);
   preview.close();
   if(background.join()!=null||opening.join()!=null)throw new AssertionError("closed window received a cover");
  }finally{release.countDown();}
  if(!pool.awaitQuiescence(5,TimeUnit.SECONDS))throw new AssertionError("workers did not finish");
  System.out.println("Cover reader calls after shutdown: "+calls.get());
  if(calls.get()!=0)throw new AssertionError("queued reads reached the host after shutdown");
  try(var reopened=new PlayingCoverPreview(entry->CompletableFuture.completedFuture(image))){
   if(reopened.forOpening(next).get(5,TimeUnit.SECONDS)!=image)throw new AssertionError("re-enabled preview failed");
  }
 }
}
