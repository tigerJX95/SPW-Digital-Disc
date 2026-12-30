package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;

public class FramingAlbumLibraryTest {
 public static void main(String[] args)throws Exception{
  var albums=FramingAlbumLibrary.group(List.of(
      track("first","Artist","Album","1",2024),
      track("second","Artist","Album","2",2024),
      track("third","Artist","Album","3",2025),
      track("other","Guest","Album","4",2024),
      track("untagged","Guest","","5",0)));
  check(albums.size()==3,"album grouping distinguishes artist and year and skips missing album names");
  var first=albums.stream().filter(entry->entry.trackIds().contains("1")).findFirst().orElseThrow();
  check(first.trackIds().equals(List.of("1","2")),"one library row contains representative track ids");
  check(first.searchText().contains("album artist"),"album title and artist are searchable");
  var original=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB);
  original.setRGB(300,200,Color.ORANGE.getRGB());
  var bytes=DiscArtwork.encode(original);
  var preview=FramingAlbumLibrary.decode(bytes,480);
  check(preview.getWidth()==480&&preview.getHeight()==320,"cover preview preserves the original aspect");
  var thumbnail=FramingAlbumLibrary.decode(bytes,42);
  check(thumbnail.getWidth()==42&&thumbnail.getHeight()==28,"album list loads small thumbnails");
  checkPreviewPixelLimit();
  check(FramingAlbumLibrary.decode(new byte[]{1,2,3},48)==null,"invalid artwork degrades to no cover");
  check(FramingAlbumLibrary.pairedCrop(coverWithMargins(10)).equals(new VinylLabelFraming.Crop(100,0,100,0)),
      "first album uses its own 10 percent white margins");
  check(FramingAlbumLibrary.pairedCrop(coverWithMargins(5)).equals(new VinylLabelFraming.Crop(50,0,50,0)),
      "second album uses its own 5 percent white margins");
  check(FramingAlbumLibrary.pairedCrop(coverWithMargins(0))==null,"third album with no white margins is skipped");
  check(first.trackPaths().equals(List.of("/music/1","/music/2")),"album keeps representative paths for directory covers");
  checkCoverSources(first.key(),bytes);
  checkMultidiscCover();
  checkMixedTrackFolders();
  checkFilenameCaseVariants(first.key());
  checkRearArtwork();
  System.out.println("PASS album grouping, search, bounded preview decoding, failed track lookup fallback and same-directory covers");
 }
 private static void checkRearArtwork()throws Exception{
  var root=Files.createTempDirectory("spw-album-rear");
  try{
   var disc=Files.createDirectory(root.resolve("CD2"));
   var other=Files.createDirectory(root.resolve("Other Album"));
   var shared=root.resolve("Back.PNG");
   var unavailable=root.resolve("back.jpg");
   var local=disc.resolve("背封.jpeg");
   var back=new BufferedImage(1500,900,BufferedImage.TYPE_INT_RGB);
   var inset=new BufferedImage(96,72,BufferedImage.TYPE_INT_RGB);
   try{
    ImageIO.write(back,"png",shared.toFile());
    ImageIO.write(inset,"jpeg",local.toFile());
    ImageIO.write(inset,"png",other.resolve("cover.png").toFile());
   }finally{back.flush();inset.flush();}
   var imported=FramingAlbumLibrary.rearCover(disc);
   check(imported!=null&&imported.getWidth()==1024&&imported.getHeight()==614
       &&imported.getType()==BufferedImage.TYPE_INT_ARGB_PRE,"album-root back scan wins and preserves its aspect");
   check(FramingAlbumLibrary.rearCover(other)==null,"ordinary folders do not borrow a parent back scan or use cover.png");
   var loaded=FramingAlbumLibrary.rearCover(disc,null);
   var hit=FramingAlbumLibrary.rearCover(disc,loaded.stamp());
   check(hit.stamp().equals(loaded.stamp())&&hit.image()==null,"unchanged scan has no replacement pixels");
   ImageIO.write(new BufferedImage(120,120,BufferedImage.TYPE_INT_RGB),"png",shared.toFile());
   var changed=FramingAlbumLibrary.rearCover(disc,hit.stamp());
   check(!changed.stamp().equals(hit.stamp())&&changed.image().getWidth()==120,"edited scan reloads");
   Files.delete(shared);
   var fallback=FramingAlbumLibrary.rearCover(disc,changed.stamp());
   check(fallback.image().getWidth()==96,"deleted shared scan falls back to disc");
   ImageIO.write(new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB),"png",shared.toFile());
   var priority=FramingAlbumLibrary.rearCover(disc,fallback.stamp());
   check(priority.image().getWidth()==128,"new shared scan supersedes the cached disc scan");
   Files.delete(shared);
   Files.write(unavailable,new byte[]{1,2,3});
   var second=FramingAlbumLibrary.rearCover(disc);
   check(second!=null&&second.getWidth()==96&&second.getHeight()==72,"corrupt shared file falls back to numbered disc artwork");
   Files.delete(local);
   check(FramingAlbumLibrary.rearCover(disc,fallback.stamp())==null,"do not retain stale deleted artwork");
   check(FramingAlbumLibrary.rearCover(disc)==null,"missing, corrupt and unrelated files fall back to printed metadata");
  }finally{
   try(var tree=Files.walk(root)){
    for(var path:tree.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(path);
   }
  }
  System.out.println("PASS rear artwork: shared and per-disc scans, Unicode and case, bounded non-square crop-free preview, confirmed fallback");
 }

 private static void checkPreviewPixelLimit()throws Exception{
  for(int width:new int[]{4096,4097}){
   var image=new BufferedImage(width,4096,BufferedImage.TYPE_BYTE_BINARY);
   var bytes=new java.io.ByteArrayOutputStream();
   try{ImageIO.write(image,"png",bytes);}finally{image.flush();}
   var preview=FramingAlbumLibrary.decode(bytes.toByteArray(),42);
   try{
    check((preview!=null)==(width==4096),"preview must enforce the source pixel budget before subsampling");
   }finally{if(preview!=null)preview.flush();}
  }
 }

 private static void checkCoverSources(DiscSettings.AlbumKey album,byte[] embedded)throws Exception{
  var directory=Files.createTempDirectory("spw-cover-library");
  try{
   var track=Files.createFile(directory.resolve("有形的翅膀.flac"));
   var corrupt=Files.write(directory.resolve("cover.jpg"),new byte[]{1,2,3});
   var external=directory.resolve("Folder.PNG");
   var disc=directory.resolve("cd.png");
   var externalCover=new BufferedImage(90,60,BufferedImage.TYPE_INT_RGB);
   externalCover.setRGB(0,0,Color.BLUE.getRGB());
   ImageIO.write(externalCover,"png",external.toFile());
   ImageIO.write(externalCover,"png",disc.toFile());
   var path=track.toUri().toString();
   var fromDirectory=new FramingAlbumLibrary.Entry(album,List.of(),List.of(path));
   var source=new FramingAlbumLibrary.Entry(album,List.of("throws","fails","empty","works"));
   var attempts=new ArrayList<String>();
   var local=FramingAlbumLibrary.cover(source.withAlternatives(fromDirectory),480,id->{
    throw new AssertionError("valid external cover should short-circuit embedded lookup");
   }).toCompletableFuture().join();
   check(local.getWidth()==90,"external cover priority");
   var preferred=FramingAlbumLibrary.cover(source,480,id->{
    attempts.add(id);
    return switch(id){
     case "throws"->throw new IllegalStateException("invalid track");
     case "fails"->CompletableFuture.failedFuture(new IllegalStateException("stale ID"));
     case "empty"->CompletableFuture.completedFuture(null);
     default->CompletableFuture.completedFuture(embedded);
    };
   }).toCompletableFuture().join();
   check(attempts.equals(source.trackIds())&&preferred.getWidth()==480,"failed track IDs do not discard the next embedded cover");
   var thumbnail=FramingAlbumLibrary.cover(fromDirectory,42,id->{throw new AssertionError("no library ID");})
       .toCompletableFuture().join();
   check(thumbnail.getWidth()==42&&thumbnail.getHeight()==28,"same-directory folder art, case-insensitive and after broken candidate");
   var preview=FramingAlbumLibrary.cover(source.withAlternatives(fromDirectory),480,id->CompletableFuture.completedFuture(null))
       .toCompletableFuture().join();
   check(preview.getRGB(0,0)==Color.BLUE.getRGB(),"preview shares the directory fallback and preserves the cover pixels");
   Files.delete(external);
   var named=directory.resolve("有形的翅膀.PNG");
   ImageIO.write(externalCover,"png",named.toFile());
   check(FramingAlbumLibrary.cover(fromDirectory,42,id->null).toCompletableFuture().join()!=null,
       "Unicode cover with the same basename as the audio file");
   Files.delete(named);
   check(FramingAlbumLibrary.cover(fromDirectory,42,id->null).toCompletableFuture().join()==null,
       "local disc artwork and corrupt covers are not selected as album cover");
  }finally{
   try(var files=Files.newDirectoryStream(directory)){
    for(var file:files)Files.delete(file);
   }
   Files.delete(directory);
  }
 }

 private static void checkFilenameCaseVariants(DiscSettings.AlbumKey album)throws Exception{
  var directory=Files.createTempDirectory("spw-cover-case");
  try{
   var track=Files.createFile(directory.resolve("01.flac"));
   var lowercase=Files.createFile(directory.resolve("folder.png"));
   var mixed=directory.resolve("Folder.PNG");
   if(Files.exists(mixed))return; // This filesystem aliases both names.
   var image=new BufferedImage(12,12,BufferedImage.TYPE_INT_RGB);
   image.setRGB(0,0,Color.BLUE.getRGB());
   ImageIO.write(image,"png",mixed.toFile());
   var entry=new FramingAlbumLibrary.Entry(album,List.of(),List.of(track.toString()));
   for(int size:List.of(42,480)){
    var preview=FramingAlbumLibrary.cover(entry,size,id->null).toCompletableFuture().join();
    check(preview!=null&&preview.getRGB(0,0)==Color.BLUE.getRGB(),
        "unreadable lowercase cover must not hide a valid case variant");
   }
   image.setRGB(0,0,Color.RED.getRGB());
   ImageIO.write(image,"png",lowercase.toFile());
   var preferred=FramingAlbumLibrary.cover(entry,480,id->null).toCompletableFuture().join();
   check(preferred!=null&&preferred.getRGB(0,0)==Color.RED.getRGB(),
       "valid lowercase cover retains priority over its case variants");
  }finally{
   try(var files=Files.newDirectoryStream(directory)){
    for(var file:files)Files.delete(file);
   }
   Files.delete(directory);
  }
 }

 private static void checkMultidiscCover()throws Exception{
  var root=Files.createTempDirectory("spw-multidisc");
  try{
   var folder=Files.createDirectory(root.resolve("THE BEST OF 2008"));
   var cover=new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB);
   var shared=folder.resolve("folder.jpg");
   ImageIO.write(cover,"jpg",shared.toFile());
   var album=new DiscSettings.AlbumKey("THE BEST OF 2008-2012","邓紫棋",2013,null);
   for(var name:List.of("CD1","Disc 1","Other Album")){
    var dir=Files.createDirectory(folder.resolve(name));
    var track=Files.createFile(dir.resolve("01.flac"));
    var entry=new FramingAlbumLibrary.Entry(album,List.of(),List.of(track.toString()));
    for(int size:List.of(42,480)){
     var image=FramingAlbumLibrary.cover(entry,size,id->null).toCompletableFuture().join();
     if(name.equals("Other Album"))check(image==null,"ordinary album folders do not inherit parent covers");
     else check(image!=null&&image.getWidth()==Math.min(100,size),"shared parent cover: "+name+" at "+size);
    }
    if(name.equals("Disc 1")){
     cover.setRGB(0,0,Color.BLUE.getRGB());
     ImageIO.write(cover,"png",dir.resolve("cover.png").toFile());
     check(FramingAlbumLibrary.cover(entry,480,id->null).toCompletableFuture().join().getRGB(0,0)==Color.BLUE.getRGB(),
         "disc-specific cover takes precedence over shared folder.jpg");
    }
   }
  }finally{
   try(var tree=Files.walk(root)){
    for(var path:tree.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(path);
   }
  }
 }

 private static void checkMixedTrackFolders()throws Exception{
  var root=Files.createTempDirectory("spw-mixed-album");
  try{
   var intro=Files.createFile(root.resolve("Intro.flac"));
   var disc=Files.createDirectory(root.resolve("CD1"));
   var single=Files.createFile(disc.resolve("Single.flac"));
   var album=new DiscSettings.AlbumKey("Mixed album","Artist",2024,null);
   var cover=new BufferedImage(90,60,BufferedImage.TYPE_INT_RGB);
   try{ImageIO.write(cover,"png",root.resolve("Single.png").toFile());}finally{cover.flush();}
   for(boolean besideTrack:List.of(false,true)){
    if(besideTrack){
     var local=new BufferedImage(12,12,BufferedImage.TYPE_INT_RGB);
     try{ImageIO.write(local,"png",disc.resolve("folder.png").toFile());}finally{local.flush();}
    }
    for(var paths:List.of(List.of(intro.toString(),single.toString()),List.of(single.toString(),intro.toString()))){
     var entry=new FramingAlbumLibrary.Entry(album,List.of(),paths);
     for(int size:List.of(42,480)){
      var preview=FramingAlbumLibrary.cover(entry,size,id->null).toCompletableFuture().join();
      try{
       check(preview!=null,"missing shared Single.png when root and CD1 both contain tracks at preview size "+size);
       check(preview.getWidth()==(besideTrack?12:Math.min(size,90)),"prefer the sampled track folders before shared artwork");
      }finally{if(preview!=null)preview.flush();}
     }
    }
   }
  }finally{
   try(var tree=Files.walk(root)){
    for(var path:tree.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(path);
   }
  }
 }

 private static BufferedImage coverWithMargins(int margin){
  var image=new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB);
  var graphics=image.createGraphics();
  try{
   graphics.setColor(Color.WHITE);
   graphics.fillRect(0,0,100,100);
   graphics.setColor(Color.BLUE);
   graphics.fillRect(margin,0,100-2*margin,100);
  }finally{graphics.dispose();}
  return image;
 }

 private static MediaItem track(String title,String artist,String album,String id,int year){
  return new MediaItem(title,artist,album,artist,"/music/"+id,id,year,"",0,0,false,true);
 }

 private static void check(boolean condition,String message){
  if(!condition)throw new AssertionError(message);
 }
}
