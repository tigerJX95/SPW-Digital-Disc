package io.github.tigerjx95.spwcdprobe;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.DirectoryChanged;
import io.github.tigerjx95.spwcdprobe.AlbumArtworkDirectory.Stamp;
import io.github.tigerjx95.spwcdprobe.NumberedDiscArtwork.Source;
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
 // Store the source choice and the four filename ranks in one atomic setting.
 // Older versions ignore the optional token. It never becomes a filesystem path.
 record LookupOrder(List<String> files,boolean embeddedFirst){
  static final LookupOrder DEFAULT=new LookupOrder(DEFAULT_NAMES,false);
  private static final String PREFIX="@flac6,";
  LookupOrder{files=candidateNames(String.join(",",files));}
  static LookupOrder parse(String saved){
   if(saved==null||saved.isBlank()||saved.length()>2048)return DEFAULT;
   boolean first=saved.startsWith(PREFIX);
   String names=first?saved.substring(PREFIX.length()):saved;
   return new LookupOrder(Arrays.asList(names.split("[,，]")),first);
  }
  String encode(){return (embeddedFirst?PREFIX:"")+String.join(",",files);}
 }
 interface Pixels extends AutoCloseable {long pixelBytes();}
 interface Decoder<T>{T decode(byte[] bytes,int width,int height)throws Exception;}
 interface Draw<T>{void draw(T asset)throws Exception;}
 static final long LOOKUP_WAIT_NANOS=TimeUnit.SECONDS.toNanos(2);
 static final long REJECT_RETRY_NANOS=TimeUnit.SECONDS.toNanos(5);
 private record Rejected(Stamp stamp,long retryAt){}
 private final Map<Path,Rejected> rejected=new LinkedHashMap<>();
 private final LongSupplier clock;
 private final Supplier<Source> playback;
 private final Decoder<T> decoder;
 private final Runnable changed;
 private final Consumer<String> log;
 private final Object lock=new Object();
 private ScheduledExecutorService worker;
 private volatile Source requested=Source.EMPTY;
 private String publishedSong,lastDiagnostic="";
 private Stamp publishedStamp;
 private ArtworkStatus publishedStatus=ArtworkStatus.GENERATED;
 private T asset;
 // Cache owns all assets, including the current publication. No cache entry
 // becomes drawable until the latest song's ordered metadata lookup succeeds.
 static final int CACHE_ENTRIES=4;
 static final long CACHE_BYTES=32L*1024*1024;
 private final NumberedDiscArtwork numbered=new NumberedDiscArtwork();
 private long reportedConflict=-1;
 private record Cached<A>(A value,long bytes,int number){}
 private final LinkedHashMap<Stamp,Cached<T>> cache=new LinkedHashMap<>(8,.75f,true);
 private long cacheBytes;
 private String resolvedSong;
 private boolean resolved;
 private boolean lookupTimedOut;
 private volatile boolean closed;
 private volatile long generation;
 private long nextScan,requestedAt;
 private LookupOrder order=LookupOrder.DEFAULT;
 void setOrder(LookupOrder next){
  synchronized(lock){
   if(closed||order.equals(next))return;
   order=Objects.requireNonNull(next);generation++;nextScan=0;
   rejected.clear();
  }
 }
 LocalDiscService(Supplier<String> song,Decoder<T> decoder,Runnable changed,Consumer<String> log){this(song,decoder,changed,log,System::nanoTime);}
 LocalDiscService(Supplier<String> song,Decoder<T> decoder,Runnable changed,Consumer<String> log,LongSupplier clock){
  this(decoder,changed,log,clock,()->NumberedDiscArtwork.resolve(song.get(),0));
 }
 static <T extends Pixels> LocalDiscService<T> forPlayback(Supplier<Source> playback,Decoder<T> decoder,Runnable changed,Consumer<String> log){
  return new LocalDiscService<>(decoder,changed,log,System::nanoTime,playback);
 }
 private LocalDiscService(Decoder<T> decoder,Runnable changed,Consumer<String> log,LongSupplier clock,Supplier<Source> playback){
  this.playback=playback;this.decoder=decoder;this.changed=changed;this.log=log;this.clock=clock;
 }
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
  requestSource(NumberedDiscArtwork.resolve(current,0));
 }
 void requestSource(Source source){
  if(closed||source.equals(requested))return;
  String current=source.song();
  synchronized(lock){
   if(closed||source.equals(requested))return;
   generation++;nextScan=0;
   if(current==null||current.isBlank()){clearLocked();clearCacheLocked();rejected.clear();}
   else clearLocked();
   resolved=false;lookupTimedOut=false;requestedAt=clock.getAsLong();requested=source;changed.run();
  }
 }
 // Called by the UI clock, independently of a potentially stalled filesystem worker.
 void resolveSlowLookup(String current){
  if(current==null||current.isBlank())return;
  synchronized(lock){
   if(closed||resolved||!Objects.equals(current,requested.song())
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
  Source source=playback.get();
  String current=source.song();long now=clock.getAsLong(),ticket;
  LookupOrder lookup;
  synchronized(lock){
   // A UI request made during the host read supersedes this poll sample.
   if(closed||observedGeneration!=generation)return;
   requestSource(source);
   if(now<nextScan)return;nextScan=now+TimeUnit.SECONDS.toNanos(1);ticket=generation;lookup=order;
  }
  Path audio=AlbumArtworkDirectory.audioPath(current);
  Path directory=audio==null?null:audio.getParent();
  if(directory==null){
   numbered.discardScan();
   finishDefault(current,ticket);
   diagnostic("LOCAL_CD_DEFAULT no accessible song directory");return;
  }
  try(var album=AlbumArtworkDirectory.open(directory)){
   var track=album.stamp(audio);
   if(track==null)throw new DirectoryChanged();
   if(source.conflict()&&ticket!=reportedConflict){
    reportedConflict=ticket;diagnostic("LOCAL_CD_NUMBER_CONFLICT disc="+source.disc());
   }
   boolean flac=FlacPictures.supports(track.path());
   // Try type 6 before even enumerating multi-disc directories when requested.
   if(flac&&lookup.embeddedFirst()&&scan(album,track,current,ticket,List.of(),true,now)){
    numbered.discardScan();return;
   }
   var ordered=numbered.candidates(album,source,lookup.files(),ticket,now,()->closed||generation!=ticket);
   if(ordered==null){
    // Resume the same iterator on the next existing worker tick. The ordinary
    // two-second lookup fallback remains independent of directory enumeration.
    synchronized(lock){if(!closed&&generation==ticket)nextScan=0;}
    return;
   }
   if(scan(album,track,current,ticket,ordered,flac&&!lookup.embeddedFirst(),now))return;
  }catch(IOException|SecurityException e){
   numbered.discardScan();
   finishDefault(current,ticket);
   diagnostic("LOCAL_CD_DEFAULT album directory unavailable");return;
  }
  finishDefault(current,ticket);
  diagnostic("LOCAL_CD_DEFAULT no usable disc image");
 }
 private boolean matchesPlayback(String expected){
  try{var value=playback.get();return Objects.equals(expected,value.song())&&value.equals(requested);}
  catch(RuntimeException|LinkageError unavailable){return false;}
 }
 private boolean scan(AlbumArtworkDirectory album,Stamp track,String current,long ticket,List<String> candidates,boolean includeEmbedded,long now)throws DirectoryChanged{
  Path directory=album.path();
  int count=candidates.size();
  int attemptsTotal=count+(includeEmbedded?1:0);
  for(int i=0;i<attemptsTotal;i++){
   boolean embedded=i==count;
   if(closed||generation!=ticket||!matchesPlayback(current))return true;
   String name=embedded?"FLAC_PICTURE_6":candidates.get(i);
   Path file=embedded?track.path():directory.resolve(name);
   Stamp observed=null;
   try{
    Stamp stamp=embedded?track:album.stamp(file);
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
     if(closed||ticket!=generation||!matchesPlayback(current))return true;
     evictPathLocked(file,stamp,true);
     Rejected failed=rejected.get(file);
     // Recheck metadata on every scan. A replacement bypasses the cooldown;
     // unchanged failures are retried later so transient decoder errors recover.
     if(failed!=null&&stamp.equals(failed.stamp())&&now-failed.retryAt()<0)continue;
     rejected.remove(file);
     if(Objects.equals(current,publishedSong)&&stamp.equals(publishedStamp)&&asset!=null)return true;
     cached=cache.get(stamp);
     if(cached!=null){
      // Switching to a preferred source does not invalidate the other source.
      // Reuse still requires a fresh stamp check. Retire a failed higher rank.
      boolean promoting=embedded==order.embeddedFirst()&&embedded!=publishedStatus.embedded();
      if(!promoting)retirePublicationLocked();
      publishLocked(current,stamp,cached.value(),embedded,name);
     }
    }
    if(cached!=null){diagnostic("LOCAL_CD_CACHE_HIT "+name);return true;}
    BooleanSupplier stale=()->closed||generation!=ticket;
    var pictures=embedded?FlacPictures.find(album,stamp,FlacPictures.DISC,stale):List.<FlacPictures.Picture>of();
    if(embedded&&pictures.isEmpty())continue;
    if(!embedded&&(stamp.size()>DiscArtwork.MAX_BYTES||stamp.size()<24))throw new IOException("image size limit");
    T decoded=null;
    int[] dimensions=null;
    int attempts=embedded?pictures.size():1;
    for(int n=0;n<attempts;n++){
     if(stale.getAsBoolean())return true;
     try{
      byte[] bytes=embedded?pictures.get(n).read(stale):album.readImage(stamp,stale);
      dimensions=DiscArtwork.dimensions(bytes);
      if(stale.getAsBoolean()||!matchesPlayback(current))return true;
      decoded=decoder.decode(bytes,dimensions[0],dimensions[1]);
      if(decoded!=null)break;
     }catch(Exception invalid){
      if(n+1>=attempts)throw invalid;
     }
    }
    if(decoded==null)throw new IOException("decoder returned no image");
    boolean cachedDecoded=false;
    try{
     if(!stamp.equals(album.stamp(file)))throw new IOException("image changed while decoding");
     synchronized(lock){
      if(closed||ticket!=generation||!matchesPlayback(current))return true;
      long cost=decoded.pixelBytes();
      if(cost<=0||cost>CACHE_BYTES)throw new IOException("image size limit");
      clearLocked();
      // Generic, numbered and embedded faces have distinct replacement scopes.
      // A new CD2 must not evict CD1 from the same directory.
      int number=embedded?-1:NumberedDiscArtwork.imageNumber(name);
      for(var it=cache.entrySet().iterator();it.hasNext();){
       var entry=it.next();
       if(embedded?entry.getKey().path().equals(file):entry.getValue().number()==number
           &&Objects.equals(entry.getKey().path().getParent(),directory))
        removeLocked(it,entry.getValue());
      }
      cache.put(stamp,new Cached<>(decoded,cost,number));
      cachedDecoded=true;
      cacheBytes+=cost;
      while(cache.size()>CACHE_ENTRIES||cacheBytes>CACHE_BYTES){
       var it=cache.entrySet().iterator();var entry=it.next();removeLocked(it,entry.getValue());
      }
      publishLocked(current,stamp,decoded,embedded,name);
     }
    }finally{
     if(!cachedDecoded)closeAsset(decoded);
    }
    diagnostic("LOCAL_CD_READY "+name+" "+dimensions[0]+"x"+dimensions[1]);return true;
   }catch(DirectoryChanged e){throw e;}
   catch(Exception|LinkageError e){
    synchronized(lock){
     if(closed||ticket!=generation||!matchesPlayback(current))return true;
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
 private void publishLocked(String current,Stamp stamp,T value,boolean embedded,String name){
  asset=value;publishedSong=current;publishedStamp=stamp;
  publishedStatus=embedded?ArtworkStatus.EMBEDDED:new ArtworkStatus(true,name);
  resolvedSong=current;resolved=true;lookupTimedOut=false;changed.run();
 }
 private void finishDefault(String current,long ticket){
  synchronized(lock){
   if(closed||ticket!=generation||!matchesPlayback(current))return;
   boolean notify=!resolved||lookupTimedOut||!Objects.equals(current,resolvedSong)||asset!=null;
   retirePublicationLocked();resolvedSong=current;resolved=true;lookupTimedOut=false;if(notify)changed.run();
  }
 }
 // false means lookup completed without usable artwork; true means local image
 // drawn OR still pending (no disc). Resolve and draw under one publication lock.
 record ArtworkStatus(boolean resolved,String fileName){
  private static final ArtworkStatus PENDING=new ArtworkStatus(false,null);
  private static final ArtworkStatus GENERATED=new ArtworkStatus(true,null);
  private static final ArtworkStatus EMBEDDED=new ArtworkStatus(true,"FLAC 内嵌盘面");
  boolean embedded(){return this==EMBEDDED;}
 }
 ArtworkStatus artworkStatus(String current){
  synchronized(lock){
   if(closed||!resolved||!Objects.equals(current,requested.song())||!Objects.equals(current,resolvedSong))
    return ArtworkStatus.PENDING;
   // A frame can query this more than once. No path splitting or allocations here.
   return publishedStatus;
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
  return drawCaseSource(coverSong,NumberedDiscArtwork.resolve(playbackSong,0),lastPainted,sameCaseAlbum,draw);
 }
 CaseArtwork drawCaseSource(String coverSong,Source targetDisc,Stamp lastPainted,boolean sameCaseAlbum,Draw<T> draw){
  String playbackSong=targetDisc.song();
  synchronized(lock){
   // Use the frame's captured playback identity for the entire draw. The worker
   // independently validates host state before it publishes anything.
   if(closed||playbackSong==null||playbackSong.isBlank())return CaseArtwork.PENDING;
   // Requests may already have moved on after the Canvas captured its sample.
   boolean currentRequest=requested.equals(targetDisc);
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
    if(FlacPictures.supports(lastPainted.path())&&!lastPainted.path().equals(audio))return CaseArtwork.PENDING;
    boolean sameDirectory=audio!=null&&Objects.equals(audio.getParent(),lastPainted.path().getParent());
    boolean awaitingAlbumDisc=sameCaseAlbum&&(!currentRequest||clock.getAsLong()-requestedAt<LOOKUP_WAIT_NANOS);
    if(sameDirectory||awaitingAlbumDisc){
     var retained=cache.get(lastPainted);
     if(retained!=null&&retained.number()>0){
      // A numbered face can bridge a change of physical disc only in the
      // verified open album, within the normal lookup window. It is never
      // published as the new track's art. A confirmed miss returned above.
      int target=targetDisc.image();
      if(targetDisc.conflict())return CaseArtwork.DEFAULT;
      if(retained.number()!=target){
       if(!sameCaseAlbum||target==0)return CaseArtwork.PENDING;
       // For a slow same-folder change use the normal generated disc at
       // the existing deadline. PENDING would expose an empty spindle.
       if(!awaitingAlbumDisc)return CaseArtwork.DEFAULT;
      }
     }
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
  while(rejected.size()>order.files().size()+NumberedDiscArtwork.LIMIT+1)rejected.remove(rejected.keySet().iterator().next());
 }
 private void clearLocked(){asset=null;publishedSong=null;publishedStamp=null;publishedStatus=ArtworkStatus.GENERATED;}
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
  numbered.discardScan();
  synchronized(lock){clearLocked();clearCacheLocked();rejected.clear();changed.run();}
 }
}
