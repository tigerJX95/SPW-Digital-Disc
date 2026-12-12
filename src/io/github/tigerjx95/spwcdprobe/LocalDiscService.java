package io.github.tigerjx95.spwcdprobe;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.DirectoryChanged;
import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.Stamp;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
/** Read-only, background disc artwork lookup. Publications and drawing share one lock. */
final class LocalDiscService<T extends LocalDiscService.Pixels> implements AutoCloseable {
 static final List<String> DEFAULT_NAMES=List.of("cd.png","cd.jpg","disc.png","disc.jpg");
 static List<String> candidateNames(String configured){
  if(configured==null||configured.isBlank()||configured.length()>2048)return DEFAULT_NAMES;
  var ordered=new LinkedHashSet<String>();
  for(String entry:configured.split("[,，]")){
   String name=entry.strip();
   if(DEFAULT_NAMES.contains(name))ordered.add(name);
  }
  ordered.addAll(DEFAULT_NAMES);
  return List.copyOf(ordered);
 }
 interface Pixels extends AutoCloseable {long pixelBytes();}
 interface Decoder<T>{T decode(byte[] bytes,int width,int height)throws Exception;}
 interface Draw<T>{void draw(T asset)throws Exception;}
 static final long LOOKUP_WAIT_NANOS=TimeUnit.SECONDS.toNanos(2);
 static final long REJECT_RETRY_NANOS=TimeUnit.SECONDS.toNanos(5);
 private record Rejected(Stamp stamp,long retryAt){}
 private final Map<Path,Rejected> rejected=new LinkedHashMap<>();
 private final LongSupplier clock;
 private final Supplier<String> song;
 private final Decoder<T> decoder;
 private final Runnable changed;
 private final Consumer<String> log;
 private final Object lock=new Object();
 private ScheduledExecutorService worker;
 private volatile String requestedSong;
 private String publishedSong,lastDiagnostic="";
 private Stamp publishedStamp;
 private T asset;
 // Cache owns all assets, including the current publication. No cache entry
 // becomes drawable until the latest song's ordered metadata lookup succeeds.
 static final int CACHE_ENTRIES=4;
 static final long CACHE_BYTES=32L*1024*1024;
 private record Cached<A>(A value,long bytes){}
 private final LinkedHashMap<Stamp,Cached<T>> cache=new LinkedHashMap<>(8,.75f,true);
 private long cacheBytes;
 private String resolvedSong;
 private boolean resolved;
 private boolean lookupTimedOut;
 private volatile boolean closed;
 private volatile long generation;
 private long nextScan,requestedAt;
 private List<String> names=DEFAULT_NAMES;
 void setNames(List<String> candidates){
  synchronized(lock){
   if(closed||names.equals(candidates))return;
   names=List.copyOf(candidates);generation++;nextScan=0;
   rejected.clear();
  }
 }
 LocalDiscService(Supplier<String> song,Decoder<T> decoder,Runnable changed,Consumer<String> log){this(song,decoder,changed,log,System::nanoTime);}
 LocalDiscService(Supplier<String> song,Decoder<T> decoder,Runnable changed,Consumer<String> log,LongSupplier clock){this.song=song;this.decoder=decoder;this.changed=changed;this.log=log;this.clock=clock;}
 void start(){
  worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"Reborn-CD-local-image");t.setDaemon(true);return t;});
  worker.scheduleWithFixedDelay(()->{try{poll();}catch(Throwable e){diagnostic("LOCAL_CD_ERROR "+failure(e));}},0,100,TimeUnit.MILLISECONDS);
 }
 static Path directory(String song){
  Path audio=AlbumArtworkDirectory.audioPath(song);return audio==null||!Files.isRegularFile(audio,NOFOLLOW_LINKS)?null:audio.getParent();
 }
 private static String failure(Throwable e){
  while(e.getCause()!=null&&e.getCause()!=e)e=e.getCause();
  String reason=switch(String.valueOf(e.getMessage())){
   case "image size limit","image dimensions limit","not PNG or JPEG","unsupported PNG/JPEG","image changed while decoding" -> e.getMessage();
   default -> null;
  };
  return e.getClass().getSimpleName()+(reason==null?"":": "+reason);
 }
 // UI song observations invalidate in-flight decode, including A -> B -> A.
 void request(String current){
  if(closed||Objects.equals(current,requestedSong))return;
  synchronized(lock){
   if(closed||Objects.equals(current,requestedSong))return;
   generation++;nextScan=0;
   if(current==null||current.isBlank()){clearLocked();clearCacheLocked();rejected.clear();}
   else clearLocked();
   resolved=false;lookupTimedOut=false;requestedAt=clock.getAsLong();requestedSong=current;changed.run();
  }
 }
 // Called by the UI clock, independently of a potentially stalled filesystem worker.
 void resolveSlowLookup(String current){
  if(current==null||current.isBlank())return;
  synchronized(lock){
   if(closed||resolved||!Objects.equals(current,requestedSong)
     ||clock.getAsLong()-requestedAt<LOOKUP_WAIT_NANOS)return;
   resolvedSong=current;resolved=true;lookupTimedOut=true;changed.run();
  }
 }
 void poll(){
  long observedGeneration;
  synchronized(lock){
   if(closed)return;
   observedGeneration=generation;
  }
  String current=song.get();long now=clock.getAsLong(),ticket;
  List<String> candidates;
  synchronized(lock){
   // A UI request made during the host read supersedes this poll sample.
   if(closed||observedGeneration!=generation)return;
   request(current);
   if(now<nextScan)return;nextScan=now+TimeUnit.SECONDS.toNanos(1);ticket=generation;candidates=names;
  }
  Path audio=AlbumArtworkDirectory.audioPath(current);
  Path directory=audio==null?null:audio.getParent();
  if(directory==null){
   finishDefault(current,ticket);
   diagnostic("LOCAL_CD_DEFAULT no accessible song directory");return;
  }
  try(var album=AlbumArtworkDirectory.open(directory)){
   if(album.stamp(audio)==null)throw new DirectoryChanged();
   if(scan(album,current,ticket,candidates,now))return;
  }catch(IOException|SecurityException e){
   finishDefault(current,ticket);
   diagnostic("LOCAL_CD_DEFAULT album directory unavailable");return;
  }
  finishDefault(current,ticket);
  diagnostic("LOCAL_CD_DEFAULT no usable same-directory image");
 }
 private boolean matchesPlayback(String expected){
  try{return Objects.equals(expected,song.get());}
  catch(RuntimeException|LinkageError unavailable){return false;}
 }
 private boolean scan(AlbumArtworkDirectory album,String current,long ticket,List<String> candidates,long now)throws DirectoryChanged{
  Path directory=album.path();
  for(String name:candidates){
   if(closed||!matchesPlayback(current))return true;
   Path file=directory.resolve(name);Stamp observed=null;
   try{
    Stamp stamp=album.stamp(file);
    if(stamp==null){
     synchronized(lock){
      if(closed||ticket!=generation)return true;
      evictPathLocked(file,null,true);
     }
     continue;
    }
    observed=stamp;
    Cached<T> cached;
    synchronized(lock){
     if(closed||ticket!=generation||!Objects.equals(current,requestedSong)||!matchesPlayback(current))return true;
     evictPathLocked(file,stamp,true);
     Rejected failed=rejected.get(file);
     // Recheck metadata on every scan. A replacement bypasses the cooldown;
     // unchanged failures are retried later so transient decoder errors recover.
     if(failed!=null&&stamp.equals(failed.stamp())&&now-failed.retryAt()<0)continue;
     rejected.remove(file);
     if(Objects.equals(current,publishedSong)&&stamp.equals(publishedStamp)&&asset!=null)return true;
     cached=cache.get(stamp);
     if(cached!=null){
      retirePublicationLocked();asset=cached.value();
      publishedSong=current;publishedStamp=stamp;resolvedSong=current;resolved=true;lookupTimedOut=false;changed.run();
     }
    }
    if(cached!=null){diagnostic("LOCAL_CD_CACHE_HIT "+name);return true;}
    if(stamp.size()>DiscArtwork.MAX_BYTES||stamp.size()<24)throw new IOException("image size limit");
    byte[] bytes=album.readImage(stamp,()->closed||generation!=ticket);
    int[] dimensions=DiscArtwork.dimensions(bytes);
    synchronized(lock){
     if(closed||ticket!=generation||!Objects.equals(current,requestedSong)||!matchesPlayback(current))return true;
    }
    T decoded=decoder.decode(bytes,dimensions[0],dimensions[1]);
    if(decoded==null)throw new IOException("decoder returned no image");
    boolean cachedDecoded=false;
    try{
     if(!stamp.equals(album.stamp(file)))throw new IOException("image changed while decoding");
     synchronized(lock){
      if(closed||ticket!=generation||!Objects.equals(current,requestedSong)||!matchesPlayback(current))return true;
      long cost=decoded.pixelBytes();
      if(cost<=0||cost>CACHE_BYTES)throw new IOException("image size limit");
      clearLocked();
      // Keep one selected image per directory; unrelated albums stay cached.
      for(var it=cache.entrySet().iterator();it.hasNext();){
       var entry=it.next();
       if(Objects.equals(entry.getKey().path().getParent(),directory))removeLocked(it,entry.getValue());
      }
      cache.put(stamp,new Cached<>(decoded,cost));
      cachedDecoded=true;
      cacheBytes+=cost;
      while(cache.size()>CACHE_ENTRIES||cacheBytes>CACHE_BYTES){
       var it=cache.entrySet().iterator();var entry=it.next();removeLocked(it,entry.getValue());
      }
      asset=decoded;publishedSong=current;publishedStamp=stamp;resolvedSong=current;resolved=true;lookupTimedOut=false;changed.run();
     }
    }finally{
     if(!cachedDecoded)closeAsset(decoded);
    }
    diagnostic("LOCAL_CD_READY "+name+" "+dimensions[0]+"x"+dimensions[1]);return true;
   }catch(DirectoryChanged e){throw e;}
   catch(Exception|LinkageError e){
    synchronized(lock){
     if(closed||ticket!=generation||!Objects.equals(current,requestedSong)||!matchesPlayback(current))return true;
     if(observed!=null){
      rejected.put(file,new Rejected(observed,clock.getAsLong()+REJECT_RETRY_NANOS));
      trimRejectedLocked();
     }
    }
    diagnostic("LOCAL_CD_REJECTED "+name+" "+failure(e));
   }
  }
  return false;
 }
 private void finishDefault(String current,long ticket){
  synchronized(lock){
   if(closed||ticket!=generation||!Objects.equals(current,requestedSong)||!matchesPlayback(current))return;
   boolean notify=!resolved||lookupTimedOut||!Objects.equals(current,resolvedSong)||asset!=null;
   retirePublicationLocked();resolvedSong=current;resolved=true;lookupTimedOut=false;if(notify)changed.run();
  }
 }
 // false means lookup completed without usable artwork; true means local image
 // drawn OR still pending (no disc). Resolve and draw under one publication lock.
 record ArtworkStatus(boolean resolved,String fileName){}
 ArtworkStatus artworkStatus(String current){
  synchronized(lock){
   if(closed||!resolved||!Objects.equals(current,requestedSong)||!Objects.equals(current,resolvedSong))
    return new ArtworkStatus(false,null);
   return new ArtworkStatus(true,asset==null?null:publishedStamp.path().getFileName().toString());
  }
 }
 boolean isResolved(String currentSong){
  synchronized(lock){return !closed&&currentSong!=null&&!currentSong.isBlank()&&resolved&&Objects.equals(currentSong,resolvedSong)&&matchesPlayback(currentSong);}
 }
 boolean drawResolved(String currentSong,Draw<T> draw)throws Exception{
  synchronized(lock){
   if(closed||currentSong==null||currentSong.isBlank()||!matchesPlayback(currentSong))return true;
   if(asset!=null&&Objects.equals(currentSong,publishedSong))return paintAsset(publishedStamp,asset,draw);
   return !resolved||!Objects.equals(currentSong,resolvedSong);
  }
 }
 record CaseArtwork(boolean pending,Stamp painted,boolean retained){
  private static final CaseArtwork PENDING=new CaseArtwork(true,null,false);
  private static final CaseArtwork DEFAULT=new CaseArtwork(false,null,false);
 }
 CaseArtwork drawCaseArtwork(String coverSong,String playbackSong,Stamp lastPainted,boolean sameCaseAlbum,Draw<T> draw){
  synchronized(lock){
   // Use the frame's captured playback identity for the entire draw. The worker
   // independently validates host state before it publishes anything.
   if(closed||playbackSong==null||playbackSong.isBlank())return CaseArtwork.PENDING;
   // Requests may already have moved on after the Canvas captured its sample.
   boolean currentRequest=Objects.equals(requestedSong,playbackSong);
   if(currentRequest&&(Objects.equals(coverSong,playbackSong)||sameCaseAlbum)){
    if(asset!=null&&Objects.equals(publishedSong,playbackSong)){
     Stamp current=publishedStamp;
     return paintAsset(current,asset,draw)?new CaseArtwork(false,current,false):CaseArtwork.DEFAULT;
    }
    if(resolved&&!lookupTimedOut&&Objects.equals(resolvedSong,playbackSong))return CaseArtwork.DEFAULT;
   }
   // A numbered disc folder can change inside the same open album. Carry its
   // actual last painted face through the lookup, separate from publication.
   if(lastPainted!=null){
    Path audio=AlbumArtworkDirectory.audioPath(playbackSong);
    boolean sameDirectory=audio!=null&&Objects.equals(audio.getParent(),lastPainted.path().getParent());
    boolean awaitingAlbumDisc=sameCaseAlbum&&(!currentRequest||clock.getAsLong()-requestedAt<LOOKUP_WAIT_NANOS);
    if(sameDirectory||awaitingAlbumDisc){
     var retained=cache.get(lastPainted);
     if(retained!=null&&paintAsset(lastPainted,retained.value(),draw))return new CaseArtwork(false,lastPainted,true);
    }
   }
   return CaseArtwork.PENDING;
  }
 }
 private boolean paintAsset(Stamp stamp,T value,Draw<T> draw){
  try{draw.draw(value);return true;}
  catch(Exception|LinkageError error){
   rejected.put(stamp.path(),new Rejected(stamp,clock.getAsLong()+REJECT_RETRY_NANOS));
   trimRejectedLocked();
   evictPathLocked(stamp.path(),null,false);changed.run();
   diagnostic("LOCAL_CD_DRAW_ERROR "+failure(error));
   return false;
  }
 }
 boolean drawFor(String currentSong,Draw<T> draw)throws Exception{
  synchronized(lock){
   if(closed||asset==null||!Objects.equals(currentSong,publishedSong)||!matchesPlayback(currentSong))return false;
   draw.draw(asset);return true;
  }
 }
 void discard(String currentSong){
  synchronized(lock){if(publishedStamp!=null&&Objects.equals(currentSong,publishedSong)){retirePublicationLocked();changed.run();}}
  diagnostic("LOCAL_CD_DEFAULT image draw failed");
 }
 private void trimRejectedLocked(){
  while(rejected.size()>names.size())rejected.remove(rejected.keySet().iterator().next());
 }
 private void clearLocked(){asset=null;publishedSong=null;publishedStamp=null;}
 private void removeLocked(Iterator<?> iterator,Cached<T> entry){
  iterator.remove();cacheBytes-=entry.bytes();
  if(asset==entry.value())clearLocked();
  closeAsset(entry.value());
 }
 private void retirePublicationLocked(){
  if(publishedStamp!=null)evictPathLocked(publishedStamp.path(),null,false);
 }
 private void evictPathLocked(Path path,Stamp keep,boolean keepPublished){
  for(var it=cache.entrySet().iterator();it.hasNext();){
   var entry=it.next();
   // Keep the current image drawable until the scan can publish its replacement or fallback.
   if(entry.getKey().path().equals(path)&&!entry.getKey().equals(keep)
     &&(!keepPublished||entry.getValue().value()!=asset))removeLocked(it,entry.getValue());
  }
 }
 private void clearCacheLocked(){
  for(Cached<T> entry:cache.values())closeAsset(entry.value());cache.clear();cacheBytes=0;
 }
 private void closeAsset(T value){
  if(value==null)return;
  try{value.close();}
  catch(Exception|LinkageError error){diagnostic("LOCAL_CD_CLOSE_ERROR "+error.getClass().getSimpleName());}
 }
 private void diagnostic(String value){if(!value.equals(lastDiagnostic)){lastDiagnostic=value;log.accept(value);}}
 @Override public void close(){
  closed=true;if(worker!=null){worker.shutdownNow();worker=null;}
  synchronized(lock){clearLocked();clearCacheLocked();rejected.clear();changed.run();}
 }
}
