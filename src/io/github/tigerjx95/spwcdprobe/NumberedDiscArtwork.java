package io.github.tigerjx95.spwcdprobe;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** Resolve physical disc identity for both the booklet and sibling CD/Disc images.
 * Only the local artwork worker enumerates files. A bare track number is never a disc number. */
final class NumberedDiscArtwork {
 private static final String TOKEN="(cd|disc|disk)[ _.-]*([0-9]{1,3})";
 private static final Pattern AUDIO=Pattern.compile("(?i)(?<![a-z0-9])"+TOKEN+"(?![a-z0-9])");
 private static final Pattern IMAGE=Pattern.compile("(?i)"+TOKEN+"\\.(png|jpg|jpeg)");
 private static final Pattern FOLDER=Pattern.compile("(?i)(?:cd|disc|disk)[ _.-]*([0-9]+)");
 static final int LIMIT=16;
 private static final long MAX_AGE=TimeUnit.SECONDS.toNanos(5);

 // SPW may default an untagged track to 1000 + track. Only a packed second
 // or higher disc is unambiguous. A conflict keeps the booklet's priority
 // but must not select or transiently reuse a numbered image.
 record Source(String song,int disc,int image){
  static final Source EMPTY=new Source(null,1,0);
  boolean conflict(){return image<0;}
 }
 static Source resolve(String song,int packed){
  if(song==null)return Source.EMPTY;
  Path audio=AlbumArtworkDirectory.audioPath(song);
  int tag=packed>=2000?packed/1000:0;
  int folder=folderNumber(audio==null?null:audio.getParent());
  int file=audioNumber(audio);
  int disc=tag>0?tag:folder>0?folder:Math.max(0,file);
  boolean conflict=folder!=0&&folder!=disc||file!=0&&file!=disc;
  return new Source(song,Math.max(1,disc),conflict?-1:disc);
 }
 static boolean discFolder(Path dir){
  return dir!=null&&dir.getFileName()!=null&&FOLDER.matcher(dir.getFileName().toString()).matches();
 }
 private static int folderNumber(Path dir){
  if(dir==null||dir.getFileName()==null)return 0;
  var match=FOLDER.matcher(dir.getFileName().toString());
  if(!match.matches())return 0;
  try{int n=Integer.parseInt(match.group(1));return n==0?-1:n;}
  catch(NumberFormatException tooLarge){return -1;}
 }
 private static int audioNumber(Path audio){
  if(audio==null||audio.getFileName()==null)return 0;
  String name=audio.getFileName().toString();
  int dot=name.lastIndexOf('.');
  var marker=AUDIO.matcher(name).region(0,dot>0?dot:name.length());
  int number=0;
  while(marker.find()){
   int found=Integer.parseInt(marker.group(2));
   if(found==0||number!=0&&found!=number)return -1;
   number=found;
  }
  return number;
 }

 static int imageNumber(String name){
  var match=IMAGE.matcher(name);
  return match.matches()?Integer.parseInt(match.group(2)):0;
 }

 // Match priority follows the four existing preference rows. Within a row,
 // prefer the canonical extension/spelling, then choose deterministically.
 private record Hit(String name,int row,boolean alias,boolean jpeg){}
 private static final Comparator<Hit> ORDER=Comparator.comparingInt(Hit::row)
     .thenComparing(Hit::alias).thenComparing(Hit::jpeg)
     .thenComparingInt(h->h.name().length()).thenComparing(Hit::name,String.CASE_INSENSITIVE_ORDER)
     .thenComparing(Hit::name);

 // Cache only the ordered basenames for this request. Pixel reuse still requires
 // LocalDiscService to check the directory and file stamp on every poll.
 private record Listing(long request,Object directory,FileTime modified,long time,List<String> names){}
 // One resumable, worker-owned enumeration. Never publish a partial priority list.
 static final int BATCH=4096;
 private static final class Scan implements AutoCloseable {
  final Object directory;
  final long ticket;
  final FileTime stamp;
  final TreeSet<Hit> hits=new TreeSet<>(ORDER);
  final DirectoryStream<Path> files;
  final Iterator<Path> iterator;
  Scan(AlbumArtworkDirectory album,long ticket,FileTime stamp)throws IOException{
   this.ticket=ticket;this.stamp=stamp;directory=album.identity();
   files=Files.newDirectoryStream(album.verifiedPath());
   try{iterator=files.iterator();}
   catch(RuntimeException e){close();throw e;}
  }
  public void close(){try{files.close();}catch(IOException ignored){}}
 }
 private final AtomicReference<Scan> paused=new AtomicReference<>();
 void discardScan(){
  var scan=paused.getAndSet(null);
  if(scan!=null)scan.close();
 }
 private Listing listing;

 List<String> candidates(AlbumArtworkDirectory album,Source source,List<String> order,
                         long request,long now,BooleanSupplier cancelled){
  int number=source.image();
  if(number<=0||number>999){discardScan();listing=null;return order;}
  FileTime modified=null;
  try{modified=Files.getLastModifiedTime(album.path());}
  catch(IOException|SecurityException ignored){}
  if(modified!=null&&listing!=null&&listing.request()==request&&listing.directory().equals(album.identity())&&modified.equals(listing.modified())
      &&now-listing.time()<MAX_AGE){discardScan();return listing.names();}
  var scan=paused.getAndSet(null);
  if(scan!=null&&(scan.ticket!=request||!Objects.equals(scan.stamp,modified)||!scan.directory.equals(album.identity()))){
   scan.close();scan=null;
  }
  try{
   if(scan==null)scan=new Scan(album,request,modified);
   var hits=scan.hits;
   for(int n=0;!cancelled.getAsBoolean()&&scan.iterator.hasNext();n++){
    if(n==BATCH){
     paused.set(scan);scan=null;
     if(cancelled.getAsBoolean())discardScan();
     return null;
    }
    Path entry=scan.iterator.next();
    String name=entry.getFileName().toString();
    var m=IMAGE.matcher(name);
    if(!m.matches()||Integer.parseInt(m.group(2))!=number)continue;
    String stem=m.group(1).toLowerCase(Locale.ROOT),ext=m.group(3).toLowerCase(Locale.ROOT);
    boolean alias=stem.equals("disk"),jpeg=ext.equals("jpeg");
    int row=order.indexOf((alias?"disc":stem)+"."+(jpeg?"jpg":ext));
    if(row<0)continue;
    hits.add(new Hit(name,row,alias,jpeg));
    if(hits.size()>LIMIT)hits.pollLast();
   }
   if(cancelled.getAsBoolean())return null;
   album.verify();
   var names=new ArrayList<String>(hits.size()+order.size());
   for(var hit:hits)names.add(hit.name());
   names.addAll(order);
   listing=new Listing(request,album.identity(),modified,now,List.copyOf(names));
   return listing.names();
  }catch(IOException|DirectoryIteratorException|SecurityException unavailable){
   return order;
  }finally{if(scan!=null)scan.close();}
 }
}
