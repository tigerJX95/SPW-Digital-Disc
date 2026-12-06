package io.github.tigerjx95.spwcdprobe;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.atomic.*;

/** File-backed LRU, aggregate pixel budget, invalidation and exact ownership. */
public class CrossAlbumCacheTest {
 static void check(boolean b,String reason){if(!b)throw new AssertionError(reason);}
 static class Asset implements LocalDiscService.Pixels {
  final int side;
  int closed;
  Asset(int side){this.side=side;}
  public long pixelBytes(){return 4L*side*side;}
  public void close(){closed++;}
 }
 static long bytes(LocalDiscService<?> service)throws Exception{var f=LocalDiscService.class.getDeclaredField("cacheBytes");f.setAccessible(true);return f.getLong(service);}
 static int size(LocalDiscService<?> service)throws Exception{var f=LocalDiscService.class.getDeclaredField("cache");f.setAccessible(true);return ((Map<?,?>)f.get(service)).size();}
 static Asset get(LocalDiscService<Asset> service,String song)throws Exception{var a=new AtomicReference<Asset>();service.drawFor(song,a::set);return a.get();}
 static void select(LocalDiscService<Asset> service,AtomicReference<String> song,String target){song.set(target);service.request(target);service.poll();}
 static String album(Path root,String name,byte[] image)throws Exception{
  Path dir=Files.createDirectory(root.resolve(name));Files.write(dir.resolve("cd.png"),image);return Files.write(dir.resolve("track.flac"),new byte[]{1}).toString();
 }
 private static void closeDespiteNativeError(List<String> tracks)throws Exception{
  var song=new AtomicReference<String>();
  var assets=new ArrayList<Asset>();
  var log=new ArrayList<String>();
  var service=new LocalDiscService<Asset>(song::get,(data,w,h)->{
   Asset asset=assets.isEmpty()?new Asset(w){
    @Override public void close(){super.close();throw new UnsatisfiedLinkError("test release failure");}
   }:new Asset(w);
   assets.add(asset);
   return asset;
  },()->{},log::add);
  for(String track:tracks)select(service,song,track);
  check(assets.size()==tracks.size(),"all test albums were cached");
  service.close();
  service.close();
  check(assets.stream().allMatch(a->a.closed==1),"each cached image must receive one release attempt");
  check(size(service)==0&&bytes(service)==0,"cache must clear after a native release error");
  check(log.stream().anyMatch(line->line.equals("LOCAL_CD_CLOSE_ERROR UnsatisfiedLinkError")),"native close failure is recorded");
 }
 private static void repeatedAlbumChanges(List<String> tracks)throws Exception{
  var song=new AtomicReference<String>();
  var images=new ArrayList<Asset>();
  try(var service=new LocalDiscService<Asset>(song::get,(data,width,height)->{
   var asset=new Asset(width);
   images.add(asset);
   return asset;
  },()->{},s->{})){
   for(int step=0;step<1000;step++){
    String track=tracks.get(step%tracks.size());
    select(service,song,track);
    var current=get(service,track);
    check(current!=null&&current.closed==0,"current album keeps its own open artwork");
    check(size(service)<=LocalDiscService.CACHE_ENTRIES&&bytes(service)<=LocalDiscService.CACHE_BYTES,
        "both cache limits hold throughout repeated album changes");
    if(step%25==24){
     song.set(null);
     service.request(null);
     check(size(service)==0&&bytes(service)==0,"clearing playback retires all cached artwork");
    }
   }
  }
  check(images.stream().allMatch(asset->asset.closed==1),"release every image once after repeated album changes");
  System.out.println("PASS 1000 album changes and 40 playback resets stay within both cache limits and release every image");
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("cross-album-cache");byte[] png=LocalDiscServiceTest.png(0xffb42658);
  var songs=new ArrayList<String>();for(int i=0;i<6;i++)songs.add(album(root,"album"+i,png));
  closeDespiteNativeError(songs.subList(0,3));
  repeatedAlbumChanges(songs);
  var song=new AtomicReference<String>();var made=new ArrayList<Asset>();var decodes=new AtomicInteger();var revisions=new AtomicInteger();var duringDecode=new AtomicReference<Runnable>();var log=new ArrayList<String>();
  var service=new LocalDiscService<Asset>(song::get,(b,w,h)->{decodes.incrementAndGet();var probe=duringDecode.getAndSet(null);if(probe!=null)probe.run();var a=new Asset(w);made.add(a);return a;},revisions::incrementAndGet,log::add);
  var first=new ArrayList<Asset>();
  for(int i=0;i<4;i++){select(service,song,songs.get(i));first.add(get(service,song.get()));}
  check(size(service)==4&&decodes.get()==4,"four small albums share bounded cache");
  select(service,song,songs.get(0));check(get(service,song.get())==first.get(0)&&decodes.get()==4,"A-B-C-D-A exact reuse");
  select(service,song,songs.get(4));check(size(service)==4&&first.get(1).closed==1&&first.get(0).closed==0,"least recently used B evicted, touched A retained");
  // Even a cache hit cannot publish on request, before ordered file validation.
  song.set(songs.get(0));service.request(song.get());check(!service.isResolved(song.get())&&get(service,song.get())==null,"pending cache is not drawable");
  service.poll();check(get(service,song.get())==first.get(0),"revalidated cache publication");
  Path art=Path.of(song.get()).getParent().resolve("cd.png");
  Files.setLastModifiedTime(art,FileTime.fromMillis(Files.getLastModifiedTime(art).toMillis()+5000));
  duringDecode.set(()->check("cd.png".equals(service.artworkStatus(song.get()).fileName())&&first.get(0).closed==0,"replacement decode keeps active artwork drawable"));
  int before=decodes.get();LocalDiscServiceTest.fresh(service);service.poll();
  check(first.get(0).closed==1&&decodes.get()==before+1&&get(service,song.get())!=first.get(0),"changed metadata invalidates active cached pixels");
  Asset changed=get(service,song.get());
  // Atomic replacement keeps byte size and mtime; file identity must invalidate.
  FileTime time=Files.getLastModifiedTime(art);Path replacement=art.resolveSibling("replacement.png");Files.write(replacement,png);Files.setLastModifiedTime(replacement,time);
  Object oldKey=Files.readAttributes(art,java.nio.file.attribute.BasicFileAttributes.class).fileKey();
  Files.move(replacement,art,StandardCopyOption.REPLACE_EXISTING);
  Object newKey=Files.readAttributes(art,java.nio.file.attribute.BasicFileAttributes.class).fileKey();
  LocalDiscServiceTest.fresh(service);service.poll();
  if(oldKey!=null&&!oldKey.equals(newKey))check(changed.closed==1&&get(service,song.get())!=changed,"same-size/time replacement invalidated by file identity");
  Asset current=get(service,song.get());service.discard(song.get());
  check(current.closed==1&&get(service,song.get())==null,"draw failure removes cache ownership");
  LocalDiscServiceTest.fresh(service);service.poll();check(get(service,song.get())!=current,"discarded asset never reused");
  int beforeDeletion=revisions.get();
  current=get(service,song.get());Files.delete(art);LocalDiscServiceTest.fresh(service);service.poll();
  check(current.closed==1&&get(service,song.get())==null,"deleted image invalidated, no stale cache display");
  check(revisions.get()==beforeDeletion+1&&service.isResolved(song.get()),"deleting the last artwork publishes the default and invalidates drawing exactly once");
  select(service,song,songs.get(2));check(get(service,song.get())!=null,"another album survives deletion/default in A");
  check(log.stream().anyMatch(s->s.startsWith("LOCAL_CD_CACHE_HIT")),"cache hits observable in diagnostics");
  song.set(null);service.request(null);check(size(service)==0&&bytes(service)==0,"no-media clears entire cache");
  service.close();service.close();for(var a:made)check(a.closed==1,"each small asset closes exactly once");

  // Test accounting with real 4000px PNG metadata; fake assets avoid a native backend.
  var large=new BufferedImage(4000,4000,BufferedImage.TYPE_BYTE_GRAY);byte[] largePng=DiscArtworkTest.bytes(large,"png");large.flush();
  var bigSongs=new ArrayList<String>();for(int i=0;i<3;i++)bigSongs.add(album(root,"big"+i,largePng));
  made.clear();decodes.set(0);song.set(null);
  var big=new LocalDiscService<Asset>(song::get,(b,w,h)->{check(w==4000&&h==4000,"real image dimensions");decodes.incrementAndGet();var a=new Asset(2048);made.add(a);return a;},()->{},s->{});
  select(big,song,bigSongs.get(0));Asset a=get(big,song.get());select(big,song,bigSongs.get(1));Asset b=get(big,song.get());
  check(size(big)==2&&bytes(big)==32L*1024*1024,"two 2048px display copies reach 32MiB including active");
  select(big,song,bigSongs.get(0));check(get(big,song.get())==a&&decodes.get()==2,"large A-B-A saves a decode");
  select(big,song,bigSongs.get(2));check(size(big)==2&&bytes(big)<=LocalDiscService.CACHE_BYTES&&b.closed==1&&a.closed==0,"byte budget evicts LRU before entry-count limit");
  big.close();for(var asset:made)check(asset.closed==1,"large cache cleanup exactly once");
  // Four tall opaque scans have small square display copies. Charging the
  // source's long edge would evict two of these even though all four fit.
  var scan=new BufferedImage(1000,4000,BufferedImage.TYPE_INT_RGB);
  byte[] scanBytes=DiscArtworkTest.bytes(scan,"jpg");scan.flush();
  var scans=new ArrayList<String>();
  for(int i=0;i<4;i++)scans.add(album(root,"scan"+i,scanBytes));
  var artwork=new DiscArtwork();
  decodes.set(0);
  try(var narrow=new LocalDiscService<Asset>(song::get,(data,w,h)->{
   var prepared=artwork.prepare(data,w,h);
   try{decodes.incrementAndGet();return new Asset(prepared.getWidth());}
   finally{prepared.flush();}
  },()->{},s->{})){
   for(String track:scans)select(narrow,song,track);
   for(int repeat=0;repeat<5;repeat++)for(String track:scans)select(narrow,song,track);
   check(decodes.get()==4 && size(narrow)==4 && bytes(narrow)==16_000_000L,
     "twenty revisits reuse four cropped display images within the existing pixel budget");
  }
  System.out.println("PASS cross-album LRU reuse, 4-entry/32MiB aggregate bounds, pending isolation, replacement/deletion/discard invalidation, diagnostics, no-media and exact disposal");
 }
}
