package io.github.tigerjx95.spwcdprobe;

import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;
import static io.github.tigerjx95.spwcdprobe.FramingAlbumLibrary.Entry;

/** One prepared track. Superseded background reads cannot publish into the new track. */
final class PlayingCoverPreview implements AutoCloseable {
 private static final class Read {
  final Entry entry;
  final CompletableFuture<BufferedImage> image;
  CompletableFuture<BufferedImage> lookup;
  Read(Entry entry,CompletableFuture<BufferedImage> image){this.entry=entry;this.image=image;}
 }
 private final Function<Entry,CompletionStage<BufferedImage>> load;
 private Read current;
 private Read running,foreground;
 private boolean opening,closed;

 PlayingCoverPreview(Function<Entry,CompletionStage<BufferedImage>> load){this.load=load;}

 synchronized CompletableFuture<BufferedImage> request(Entry entry){
  if(closed)return CompletableFuture.completedFuture(null);
  if(current!=null&&current.entry.equals(entry))return current.image;
  clear();
  if(entry==null)return CompletableFuture.completedFuture(null);
  current=new Read(entry,new CompletableFuture<>());
  dispatch();
  return current.image;
 }

 synchronized CompletableFuture<BufferedImage> forOpening(Entry entry){
  var result=request(entry);
  if(!result.isDone()){
   opening=true;
   dispatch();
  }
  return result;
 }

 synchronized void refresh(Entry entry){
  if(current==null||!current.entry.equals(entry))return;
  if(current.image.isDone()){
   current=new Read(entry,new CompletableFuture<>());
  }else if(current==running||current==foreground){
   // Keep existing window waiters, but only the new read may publish to them.
   current=new Read(entry,current.image);
  }
  dispatch();
 }

 private void dispatch(){
  if(current==null||current.image.isDone()||current==running||current==foreground)return;
  if(running==null){
   running=current;
  }else if(opening&&foreground==null){
   foreground=current;
  }else{
   return;
  }
  start(current);
 }

 private void start(Read read){
  // Own the dependent stage. Cancelling it before dispatch skips the host call,
  // while an already running host stage may still have other consumers.
  read.lookup=CompletableFuture.completedFuture(read.entry).thenComposeAsync(load);
  read.lookup.whenComplete((image,error)->finish(read,error==null?image:null));
 }

 private synchronized void finish(Read read,BufferedImage image){
  read.lookup=null;
  if(foreground==read)foreground=null;
  else running=null;
  if(current==read){
   opening=false;
   read.image.complete(image);
  }
  dispatch();
 }

 synchronized void clear(){
  opening=false;
  if(current!=null){
   var previous=current;
   current=null;
   previous.image.complete(null);
  }
 }

 @Override public synchronized void close(){
  closed=true;
  clear();
  if(running!=null)running.lookup.cancel(false);
  if(foreground!=null)foreground.lookup.cancel(false);
 }
}
