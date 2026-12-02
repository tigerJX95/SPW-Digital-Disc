package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class PlayingCoverPreviewTest {
 private static FramingAlbumLibrary.Entry track(String id){
  return new FramingAlbumLibrary.Entry(new DiscSettings.AlbumKey("Shared album",null,0,null),List.of(id),List.of(id+".flac"));
 }
 private static void refreshDuringRead()throws Exception{
  var entry=track("playing");var started=new CountDownLatch(1);
  var delayed=new CompletableFuture<BufferedImage>();
  var valid=new BufferedImage(4,4,2);var calls=new AtomicInteger();
  try(var cache=new PlayingCoverPreview(item->{
   if(calls.incrementAndGet()==1){started.countDown();return delayed;}
   return CompletableFuture.completedFuture(valid);
  })){
   var opening=cache.forOpening(entry);
   if(!started.await(3,TimeUnit.SECONDS))throw new AssertionError("read never started");
   cache.refresh(entry);
   delayed.complete(null);
   if(opening.get(3,TimeUnit.SECONDS)!=valid||cache.request(entry).join()!=valid||calls.get()!=2)
    throw new AssertionError("a late miss hid the newly available cover");
  }finally{delayed.complete(null);}
 }

 private static void queuedOpening()throws Exception{
  var first=track("first");var second=track("second");var latest=track("third");
  var background=new CompletableFuture<BufferedImage>();var foreground=new CompletableFuture<BufferedImage>();
  var bothStarted=new CountDownLatch(2);var valid=new BufferedImage(4,4,2);
  try(var cache=new PlayingCoverPreview(item->{
   if(item.equals(first)){bothStarted.countDown();return background;}
   if(item.equals(second)){bothStarted.countDown();return foreground;}
   return CompletableFuture.completedFuture(valid);
  })){
   cache.request(first);cache.forOpening(second);
   if(!bothStarted.await(3,TimeUnit.SECONDS))throw new AssertionError("reads never started");
   var opening=cache.forOpening(latest);
   foreground.complete(null);
   if(opening.get(3,TimeUnit.SECONDS)!=valid)throw new AssertionError("latest window did not get the free read slot");
  }finally{foreground.complete(null);background.complete(null);}
 }
 private static void closeWithPendingReads()throws Exception{
  var first=track("first");var second=track("second");var latest=track("latest");
  var background=new CompletableFuture<BufferedImage>();var foreground=new CompletableFuture<BufferedImage>();
  var started=new CountDownLatch(2);var calls=new AtomicInteger();
  try(var cache=new PlayingCoverPreview(entry->{
   calls.incrementAndGet();started.countDown();
   return entry.equals(first)?background:foreground;
  })){
   var old=cache.request(first);
   var previous=cache.forOpening(second);
   if(!started.await(3,TimeUnit.SECONDS))throw new AssertionError("reads never started");
   var waiting=cache.forOpening(latest);
   cache.refresh(latest);
   cache.close();
   var stale=new BufferedImage(4,4,2);
   if(!foreground.complete(stale)||!background.complete(stale))
    throw new AssertionError("closing the preview cancelled a shared host read");
   if(waiting.join()!=null||previous.join()!=null||old.join()!=null||cache.forOpening(latest).join()!=null||calls.get()!=2)
    throw new AssertionError("a preview was published or started after close");
  }finally{foreground.complete(null);background.complete(null);}
 }

 public static void main(String[] args)throws Exception{
  closeWithPendingReads();
  refreshDuringRead();
  queuedOpening();
  var old=track("old");var skipped=track("skipped");var latest=track("latest");
  var started=new CountDownLatch(1);var blocked=new CompletableFuture<BufferedImage>();
  var blue=new BufferedImage(4,4,2);var calls=new AtomicInteger();
  try(var cache=new PlayingCoverPreview(entry->{
   calls.incrementAndGet();
   if(entry.equals(old)){started.countDown();return blocked;}
   if(!entry.equals(latest))throw new AssertionError("superseded read started");
   return CompletableFuture.completedFuture(blue);
  })){
   var obsolete=cache.request(old);
   if(!started.await(3,TimeUnit.SECONDS))throw new AssertionError("missing old read");
   var queued=cache.request(skipped);
   var current=cache.request(latest);
   if(current!=cache.forOpening(latest)||current.get(3,TimeUnit.SECONDS)!=blue||calls.get()!=2)
    throw new AssertionError("explicit open should bypass the older read and share the current result");
   blocked.complete(new BufferedImage(4,4,2));
   if(obsolete.join()!=null||queued.join()!=null||cache.request(latest).getNow(null)!=blue)
    throw new AssertionError("stale same-album completion leaked");
   cache.refresh(latest);
   if(cache.request(latest).get(3,TimeUnit.SECONDS)!=blue||calls.get()!=3)
    throw new AssertionError("new host publication should update the preview");
   cache.close();
   if(cache.request(old).join()!=null||calls.get()!=3)throw new AssertionError("preview survived shutdown");
  }
  System.out.println("PASS track-specific preview reuse, shared read, old network read bypass, latest-only queue, refresh and close");
 }
}
