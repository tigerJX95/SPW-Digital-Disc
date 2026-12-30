package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.WorkshopApi;
import com.xuncorp.spw.workshop.api.PluginPermission;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import org.jetbrains.skia.Image;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

import static io.github.tigerjx95.spwcdprobe.DiscSettings.AlbumKey;

/** Reads albums and artwork through the host's library API without invoking playback. */
final class FramingAlbumLibrary {
 private static final int TRACK_LIMIT=4;
 static boolean isDiscFolder(Path dir){
  return NumberedDiscArtwork.discFolder(dir);
 }
 private static final List<String> COVER_STEMS=List.of("cover","folder","front","album");
 private static final List<String> COVER_EXTENSIONS=List.of(".jpg",".jpeg",".png",".webp");
 private static final List<String> REAR_NAMES=List.of("back.png","back.jpg","back.jpeg","封底.png","封底.jpg","封底.jpeg","背封.png","背封.jpg","背封.jpeg");

 // Presentation identity only. Never persist the user's directory in preferences.
 record PreviewKey(AlbumKey album,Path root){}
 record Entry(AlbumKey key,List<String> trackIds,List<String> trackPaths,PreviewKey previewKey){
  Entry(AlbumKey key,List<String> ids,List<String> paths){
   this(key,ids,paths,new PreviewKey(key,paths.isEmpty()?null:JewelCaseBooklet.albumRoot(paths.getFirst())));
  }
  boolean sameSource(Entry other){return other!=null&&previewKey.equals(other.previewKey);}
  Entry(AlbumKey key,List<String> trackIds){this(key,trackIds,List.of());}
  String artist(){return key.artist()==null?"":key.artist();}
  String searchText(){return (key.album()+" "+artist()+" "+(key.year()>0?key.year():"")).toLowerCase(Locale.ROOT);}
  boolean hasSources(){return !trackIds.isEmpty()||!trackPaths.isEmpty();}
  Entry withAlternatives(Entry other){
   // An explicitly paired ID-only entry can acquire its first directory.
   // Matching entries in the library and caches still requires sameSource().
   if(other==null||!key.equals(other.key))return this;
   if(!trackPaths.isEmpty()&&!other.trackPaths.isEmpty()&&!sameSource(other))return this;
   return new Entry(key,merge(trackIds,other.trackIds),merge(trackPaths,other.trackPaths));
  }
 }
 private record Sources(Set<String> ids,Set<String> paths){
  Sources(){this(new LinkedHashSet<>(),new LinkedHashSet<>());}
 }

 private static List<String> merge(List<String> first,List<String> second){
  var sources=new LinkedHashSet<>(first);
  second.forEach(source->addSource(sources,source));
  return List.copyOf(sources);
 }
 private static void addSource(Set<String> set,String source){
  if(set.size()<TRACK_LIMIT&&source!=null&&!source.isBlank())set.add(source);
 }

 static boolean canReadLibrary(){
  try{return WorkshopApi.manager().isPermissionGranted(PluginPermission.LIBRARY_READ);}
  catch(RuntimeException|LinkageError unavailable){return false;}
 }

 static CompletionStage<List<Entry>> albums(){
  if(!canReadLibrary())return CompletableFuture.failedFuture(new IllegalStateException("未授予曲库读取权限"));
  return WorkshopApi.library().getAllTracks().thenApplyAsync(FramingAlbumLibrary::group);
 }

 static Entry entry(MediaItem track){
  if(track==null||track.getPath()==null||track.getPath().isBlank())return null;
  var album=AlbumKey.of(track.getAlbum(),track.getAlbumArtist(),track.getArtist(),track.getYear(),track.getPath());
  var id=track.getId();
  return new Entry(album,id==null||id.isBlank()?List.of():List.of(id),List.of(track.getPath()));
 }

 static List<Entry> group(List<MediaItem> tracks){
  var albums=new LinkedHashMap<PreviewKey,Sources>();
  for(var track:tracks){
   if(track==null||track.getAlbum()==null||track.getAlbum().isBlank())continue;
   var key=AlbumKey.of(track.getAlbum(),track.getAlbumArtist(),track.getArtist(),track.getYear(),track.getPath());
   var source=new PreviewKey(key,JewelCaseBooklet.albumRoot(track.getPath()));
   var sources=albums.computeIfAbsent(source,ignored->new Sources());
   addSource(sources.ids(),track.getId());
   addSource(sources.paths(),track.getPath());
  }
  var result=new ArrayList<Entry>(albums.size());
  albums.forEach((album,sources)->result.add(new Entry(album.album(),List.copyOf(sources.ids()),List.copyOf(sources.paths()),album)));
  var comparator=java.text.Collator.getInstance(Locale.getDefault());
  result.sort(Comparator.comparing((Entry entry)->entry.key().album(),comparator)
      .thenComparing(Entry::artist,comparator).thenComparingInt(entry->entry.key().year()));
  return List.copyOf(result);
 }

 static CompletionStage<BufferedImage> cover(Entry album,int size){
  if(!canReadLibrary())return CompletableFuture.completedFuture(null);
  return cover(album,size,id->WorkshopApi.library().getCoverById(id));
 }
 static CompletionStage<BufferedImage> cover(Entry album,int size,Function<String,CompletionStage<byte[]>> fetch){
  // Never touch the file system on the editor's UI thread.
  return CompletableFuture.supplyAsync(()->{
   var local=directoryCover(album,size);
   if(local!=null)return local;
   for(String track:album.trackPaths()){
    var audio=AlbumArtworkDirectory.audioPath(track);
    var scan=picture(audio,FlacPictures.FRONT,size,null,()->false);
    if(scan!=null)return scan.image();
   }
   return null;
  }).thenCompose(image->image!=null?CompletableFuture.completedFuture(image)
      :embeddedCover(album.trackIds().iterator(),size,fetch));
 }
 private static CompletionStage<BufferedImage> embeddedCover(Iterator<String> ids,int size,
     Function<String,CompletionStage<byte[]>> fetch){
  while(ids.hasNext()){
   var id=ids.next();
   CompletionStage<byte[]> result;
   try{result=fetch.apply(id);}
   catch(RuntimeException|LinkageError unavailable){continue;}
   if(result==null)continue;
   return result.handleAsync((bytes,error)->error==null?decode(bytes,size):null)
       .thenCompose(image->image==null?embeddedCover(ids,size,fetch):CompletableFuture.completedFuture(image));
  }
  return CompletableFuture.completedFuture(null);
 }
 private static BufferedImage directoryCover(Entry album,int size){
  var directories=new LinkedHashMap<Path,Set<String>>();
  for(var track:album.trackPaths()){
   var audio=AlbumArtworkDirectory.audioPath(track);
   if(audio==null||!Files.isRegularFile(audio,NOFOLLOW_LINKS))continue;
   var stems=directories.computeIfAbsent(audio.getParent(),ignored->new LinkedHashSet<>());
   var name=audio.getFileName().toString();
   int extension=name.lastIndexOf('.');
   if(extension>0)stems.add(name.substring(0,extension).toLowerCase(Locale.ROOT));
  }
  // Prefer artwork beside any representative track before trying a shared multidisc cover.
  var parents=new LinkedHashMap<Path,Set<String>>();
  for(var entry:directories.entrySet()){
   var dir=entry.getKey();
   if(dir.getParent()!=null&&isDiscFolder(dir))
    parents.computeIfAbsent(dir.getParent(),ignored->new LinkedHashSet<>()).addAll(entry.getValue());
  }
  for(var entry:directories.entrySet()){
   var stems=entry.getValue();
   addCoverStems(stems,album.key().album());
   var image=findDirectoryCover(entry.getKey(),stems,size);
   if(image!=null)return image;
  }
  for(var entry:parents.entrySet()){
   var stems=entry.getValue();
   addCoverStems(stems,album.key().album());
   // A disc folder can share its parent with another sampled track. Only try new names there.
   stems.removeAll(directories.getOrDefault(entry.getKey(),Set.of()));
   if(stems.isEmpty())continue;
   var image=findDirectoryCover(entry.getKey(),stems,size);
   if(image!=null)return image;
  }
  return null;
 }

 private static void addCoverStems(Set<String> stems,String album){
  if(album!=null)stems.add(album.toLowerCase(Locale.ROOT));
  stems.addAll(COVER_STEMS);
 }

 private static BufferedImage findDirectoryCover(Path path,Set<String> stems,int size){
  var coverNames=new LinkedHashSet<String>();
  for(var stem:stems)for(var extension:COVER_EXTENSIONS)coverNames.add(stem+extension);
  coverNames.removeAll(LocalDiscService.DEFAULT_NAMES);
  // CD1.wav + CD1.jpg must not turn the disc face into the framing preview.
  coverNames.removeIf(name->NumberedDiscArtwork.imageNumber(name)>0);
  return findDirectoryImage(path,coverNames,size);
 }

 // A non-null result with no pixels means the renderer already owns this exact file.
 record Scan(AlbumArtworkDirectory.Stamp stamp,BufferedImage image){}
 static BufferedImage rearCover(Path trackDirectory){
  var scan=rearCover(trackDirectory,null);
  return scan==null?null:scan.image();
 }
 static Scan rearCover(Path trackDirectory,AlbumArtworkDirectory.Stamp current){
  return rearCover(trackDirectory,null,current,()->false);
 }
 private static Scan picture(Path audio,int type,int size,AlbumArtworkDirectory.Stamp current,
     BooleanSupplier stale){
  for(var picture:FlacPictures.find(audio,type,stale)){
   if(stale.getAsBoolean())break;
   if(picture.source().equals(current))return new Scan(current,null);
   try{
    var image=decode(picture.read(stale),size,stale);
    if(image!=null)return new Scan(picture.source(),image);
   }catch(IOException|RuntimeException unavailable){/* Retry a later picture of the same type. */}
  }
  return null;
 }
 static Scan rearCover(Path trackDirectory,Path audio,AlbumArtworkDirectory.Stamp current,
     BooleanSupplier stale){
  if(trackDirectory==null||stale.getAsBoolean())return null;
  // Always check higher-priority candidates first, including a new shared
  // back scan added while looking at a numbered disc folder.
  Scan scan=null;
  if(isDiscFolder(trackDirectory)&&trackDirectory.getParent()!=null)
   scan=findDirectoryImage(trackDirectory.getParent(),REAR_NAMES,1024,current,stale);
  if(scan==null)scan=findDirectoryImage(trackDirectory,REAR_NAMES,1024,current,stale);
  if(scan==null&&!stale.getAsBoolean()&&audio!=null&&trackDirectory.equals(audio.getParent()))
   scan=picture(audio,FlacPictures.BACK,1024,current,stale);
  if(scan==null||scan.image()==null)return scan;
  var image=scan.image();
  if(stale.getAsBoolean()){image.flush();return null;}
  var prepared=new BufferedImage(image.getWidth(),image.getHeight(),BufferedImage.TYPE_INT_ARGB_PRE);
  Graphics2D g=prepared.createGraphics();
  try{g.drawImage(image,0,0,null);}
  finally{g.dispose();image.flush();}
  if(stale.getAsBoolean()){prepared.flush();return null;}
  return new Scan(scan.stamp(),prepared);
 }

 private static BufferedImage findDirectoryImage(Path path,Collection<String> coverNames,int size){
  var scan=findDirectoryImage(path,coverNames,size,null,()->false);
  return scan==null?null:scan.image();
 }
 private static Scan findDirectoryImage(Path path,Collection<String> coverNames,int size,
     AlbumArtworkDirectory.Stamp current,BooleanSupplier stale){
  if(stale.getAsBoolean())return null;
  try(var directory=AlbumArtworkDirectory.open(path)){
   var candidates=new HashMap<String,List<Path>>();
   for(var file:directory.stream()){
    if(stale.getAsBoolean())return null;
    var name=file.getFileName();
    var key=name.toString().toLowerCase(Locale.ROOT);
    if(coverNames.contains(key))candidates.computeIfAbsent(key,ignored->new ArrayList<>()).add(name);
   }
   for(var name:coverNames){
    var variants=candidates.get(name);
    if(variants==null)continue;
    // On a case-sensitive filesystem each spelling may contain different artwork.
    variants.sort(Comparator.comparing((Path file)->!name.equals(file.toString())).thenComparing(Path::toString));
    for(var file:variants){
     if(stale.getAsBoolean())return null;
     try{
      var stamp=directory.stamp(file);
      if(stamp==null||stamp.size()<24||stamp.size()>DiscArtwork.MAX_BYTES)continue;
      if(stamp.equals(current))return new Scan(stamp,null);
      byte[] bytes=directory.readImage(stamp,stale);
      // Restrict sidecars before invoking any registered reader. The host's
      // independent cover API keeps its own format support.
      if(!name.endsWith(".webp")||!webp(bytes))DiscArtwork.validateSignature(bytes);
      var image=decode(bytes,size,stale);
      if(image!=null)return new Scan(stamp,image);
     }catch(IOException|RuntimeException unavailable){/* Try the next matching cover. */}
    }
   }
  }catch(IOException|RuntimeException unavailable){/* Try the remaining track or disc folders. */}
  return null;
 }

 static VinylLabelFraming.Crop pairedCrop(BufferedImage image){
  int width=image.getWidth(),height=image.getHeight();
  var bounds=CoverWhiteBorders.find(width,height,image::getRGB);
  return bounds.trimmedFrom(width,height)?VinylLabelFraming.Crop.fromPixels(bounds,width,height):null;
 }

 private static boolean webp(byte[] b){
  return b.length>=24&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&
      b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P'&&b[12]=='V'&&b[13]=='P'&&b[14]=='8'
      &&(b[15]==' '||b[15]=='L'||b[15]=='X');
 }
 static BufferedImage decode(byte[] bytes,int maxSize){
  return decode(bytes,maxSize,()->false);
 }
 private static BufferedImage decode(byte[] bytes,int maxSize,BooleanSupplier stale){
  if(bytes==null||bytes.length==0||bytes.length>DiscArtwork.MAX_BYTES||maxSize<1)return null;
  if(stale.getAsBoolean())return null;
  try(var input=new DiscArtwork.ArtworkInput(bytes,stale)){
   var readers=ImageIO.getImageReaders(input);
   if(readers.hasNext()){
    var reader=readers.next();
    try{
     reader.setInput(input,true,true);
     int width=reader.getWidth(0),height=reader.getHeight(0);
     if(stale.getAsBoolean()||!DiscArtwork.allowedDimensions(width,height))return null;
     var preview=readPreview(reader,width,height,maxSize,stale);
     if(preview!=null)return preview;
    }finally{reader.dispose();}
   }
  }catch(IOException|RuntimeException unavailable){/* Try the host's image codec. */}
  // A cancelled ImageIO read must not restart the decode through Skia.
  if(stale.getAsBoolean())return null;
  try(var encoded=Image.Companion.makeFromEncoded(bytes)){
   if(encoded==null||stale.getAsBoolean()||!DiscArtwork.allowedDimensions(encoded.getWidth(),encoded.getHeight()))return null;
   return DiscImage.labelPreview(encoded,maxSize);
  }catch(RuntimeException|LinkageError invalid){return null;}
 }
 private static BufferedImage readPreview(javax.imageio.ImageReader reader,int width,int height,int maxSize,BooleanSupplier stale)throws IOException{
  int step=Math.max(1,Math.max(width,height)/maxSize);
  var image=DiscArtwork.readSampled(reader,width,height,step);
  if(image!=null&&stale.getAsBoolean()){image.flush();return null;}
  if(image==null||Math.max(width,height)<=maxSize)return image;
  try{return scaled(image,width,height,maxSize);}finally{image.flush();}
 }
 static BufferedImage scaled(BufferedImage image,int width,int height,int maxSize){
  int edge=Math.max(width,height);
  if(edge<=maxSize)return image;
  int w=Math.max(1,(int)Math.round((double)width*maxSize/edge));
  int h=Math.max(1,(int)Math.round((double)height*maxSize/edge));
  var scaled=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
  Graphics2D g=scaled.createGraphics();
  try{
   g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
   g.drawImage(image,0,0,w,h,null);
  }finally{g.dispose();}
  return scaled;
 }

 private FramingAlbumLibrary(){}
}
