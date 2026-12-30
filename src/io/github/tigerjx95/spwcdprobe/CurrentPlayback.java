package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Workshop's current item can wait for the library. UI readers only use the published sample. */
final class CurrentPlayback implements AutoCloseable {
 // Publish both album identities with the immutable Workshop item. Do path
 // parsing and disc-directory matching once, away from animation and draw.
 record Sample(MediaItem item, boolean available, DiscSettings.AlbumKey album, JewelCaseBooklet.Key caseAlbum,
               NumberedDiscArtwork.Source disc) {
  static final Sample INITIAL = new Sample(null, false);
  Sample(MediaItem item,boolean available){
   this(item,available,albumKey(item),caseKey(item),source(item));
  }
  private static NumberedDiscArtwork.Source source(MediaItem item){
   return item==null?NumberedDiscArtwork.Source.EMPTY:NumberedDiscArtwork.resolve(item.getPath(),item.getNumber());
  }
  private static DiscSettings.AlbumKey albumKey(MediaItem item){
   if(item==null||item.getPath()==null||item.getPath().isBlank())return null;
   return DiscSettings.AlbumKey.of(item.getAlbum(),item.getAlbumArtist(),item.getArtist(),item.getYear(),item.getPath());
  }
  private static JewelCaseBooklet.Key caseKey(MediaItem item){
   if(item==null||item.getPath()==null||item.getPath().isBlank())return null;
   var key=JewelCaseBooklet.key(item);
   return key.folder()!=null&&!key.title().isBlank()?key:null;
  }
  // A CUE handoff can deliberately hold the previous physical file. Never
  // give that frame the key from a newer sample just because paths match.
  DiscSettings.AlbumKey albumFor(MediaItem visible){
   return item==visible?album:albumKey(visible);
  }
  JewelCaseBooklet.Key caseAlbumFor(MediaItem visible){
   return item==visible?caseAlbum:caseKey(visible);
  }
  NumberedDiscArtwork.Source discFor(MediaItem visible){
   return item==visible?disc:source(visible);
  }
 }

 private final Supplier<MediaItem> read;
 private volatile Sample latest = Sample.INITIAL;
 private ScheduledExecutorService worker;
 private volatile boolean closed;

 CurrentPlayback(Supplier<MediaItem> read) {
  this.read = read;
 }

 synchronized void start() {
  if(closed||worker!=null)return;
  worker = Executors.newSingleThreadScheduledExecutor(task -> {
   Thread thread = new Thread(task, "SPW Digital Disc current track");
   thread.setDaemon(true);
   return thread;
  });
  worker.scheduleWithFixedDelay(this::sample, 0, 50, TimeUnit.MILLISECONDS);
 }

 void sample() {
  if(closed)return;
  var previous=latest;
  Sample next;
  try {
   var item=read.get();
   // MediaItem equality covers every metadata field, including changes
   // made in place to the same song. Preserve identity on equal snapshots.
   if(Objects.equals(previous.item(),item)){
    if(previous.available())return;
    next=new Sample(previous.item(),true,previous.album(),previous.caseAlbum(),previous.disc());
   }else next=new Sample(item,true);
  } catch (RuntimeException | LinkageError unavailable) {
   if(!previous.available())return;
   next=new Sample(previous.item(),false,previous.album(),previous.caseAlbum(),previous.disc());
  }
  // Closing never waits for a blocked database query.
  synchronized(this){if(!closed)latest=next;}
 }

 Sample latest() {
  return latest;
 }

 @Override public synchronized void close() {
  closed=true;
  latest=Sample.INITIAL;
  if(worker!=null){worker.shutdownNow();worker=null;}
 }
}
