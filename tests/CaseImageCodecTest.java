package io.github.tigerjx95.spwcdprobe;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class CaseImageCodecTest {
 public static void main(String[] args)throws Exception{
  // A lossless WebP test buffer of six by three zero-valued RGB pixels.
  byte[] bytes=Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA4AAAAvBYAAAAcQEf0PRET/Aw==");
  Path folder=Files.createTempDirectory("spw-codec-");
  Path track=folder.resolve("one.flac"),path=folder.resolve("cover.webp"),back=folder.resolve("back.png");
  try{
   Files.createFile(track);Files.write(path,bytes);
   var key=new DiscSettings.AlbumKey("test","artist",2026,null);
   var album=new FramingAlbumLibrary.Entry(key,List.of(),List.of(track.toString()));
   var image=FramingAlbumLibrary.cover(album,42,id->{throw new AssertionError("local WebP missed");})
       .toCompletableFuture().get(5,TimeUnit.SECONDS);
   if(image==null||image.getWidth()!=6||image.getHeight()!=3)throw new AssertionError("WebP preview");
   image.flush();
   Files.move(path,back);
   if(FramingAlbumLibrary.rearCover(folder)!=null)throw new AssertionError("unexpected WebP rear accepted");
  }finally{Files.deleteIfExists(track);Files.deleteIfExists(path);Files.deleteIfExists(back);Files.deleteIfExists(folder);}
  System.out.println("PASS local WebP preview, rear format restriction with native codec available");
 }
}
