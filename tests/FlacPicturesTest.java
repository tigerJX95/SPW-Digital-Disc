package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;

/** Real metadata bytes, disk-backed lookup, and a small stand-in for the native page texture. */
public class FlacPicturesTest {
 static byte[] picture(int type,byte[] payload)throws IOException{return picture(type,"image/png",payload);}
 static byte[] picture(int type,String mime,byte[] payload)throws IOException{
  var buffer=new ByteArrayOutputStream();
  try(var out=new DataOutputStream(buffer)){
   out.writeInt(type);out.writeInt(mime.length());out.writeBytes(mime);
   var description="页 1 — 内嵌".getBytes(StandardCharsets.UTF_8);
   out.writeInt(description.length);out.write(description);
   // Metadata dimensions are intentionally misleading. Decode the real image.
   out.writeInt(-1);out.writeInt(0);out.writeInt(32);out.writeInt(0);
   out.writeInt(payload.length);out.write(payload);
  }
  return buffer.toByteArray();
 }
 static void flac(Path path,byte[]...pictures)throws IOException{
  try(var out=new DataOutputStream(Files.newOutputStream(path))){
   out.writeBytes("fLaC");out.writeInt(34);out.write(new byte[34]);
   out.writeInt(0x01000020);out.write(new byte[32]);
   for(int i=0;i<pictures.length;i++){
    out.writeInt((i==pictures.length-1?0x86000000:0x06000000)|pictures[i].length);
    out.write(pictures[i]);
   }
  }
 }
 static byte[] pngWidth(int width)throws Exception{
  return DiscArtwork.encode(new BufferedImage(width,16,BufferedImage.TYPE_INT_RGB));
 }
 static void parse(Path dir)throws Exception{
  Path file=dir.resolve("file #01.FLAC");
  var png=pngWidth(60);
  byte[] invalid=picture(4,png);
  ByteBuffer.wrap(invalid).putInt(4,-1);
  byte[] wrapped=picture(4,png);
  ByteBuffer.wrap(wrapped).putInt(17,Integer.MAX_VALUE);
  byte[] excess=picture(4,png);
  ByteBuffer.wrap(excess).putInt(excess.length-png.length-4,0x7fffffff);
  flac(file,invalid,wrapped,excess,picture(4,"-->",png),picture(7,png),picture(19,png),
      picture(1,png),picture(4,png),picture(6,png));
  try(var audio=new RandomAccessFile(file.toFile(),"rw")){audio.setLength(65L*1024*1024);}
  var back=FlacPictures.find(file,4,()->false);
  check(back.size()==1&&Arrays.equals(back.getFirst().read(()->false),png),"valid back only, large file");
  check(FlacPictures.find(file,5,()->false).isEmpty()&&FlacPictures.find(file,6,()->true).isEmpty(),
      "different types and stale discovery");
  try{back.getFirst().read(()->true);throw new AssertionError("stale read");}catch(InterruptedIOException expected){}
  try{
   var link=Files.createSymbolicLink(dir.resolve("linked.flac"),file);
   check(FlacPictures.find(link,4,()->false).isEmpty(),"skip linked tracks");
  }catch(IOException|UnsupportedOperationException ignored){}
  var other=dir.resolve("other.flac");
  flac(other,picture(3,png));
  Files.move(other,file,StandardCopyOption.REPLACE_EXISTING);
  try{back.getFirst().read(()->false);throw new AssertionError("stale metadata reused");}catch(IOException expected){}
  check(FlacPictures.find(file,4,()->false).isEmpty(),"new stamp invalidates index");
  flac(file,picture(4,png));
  try(var audio=new RandomAccessFile(file.toFile(),"rw")){audio.setLength(audio.length()-1);}
  check(FlacPictures.find(file,4,()->false).isEmpty(),"truncated picture rejected");
  Files.write(file,new byte[100]);
  check(FlacPictures.find(file,4,()->false).isEmpty(),"signature required");
 }
 static int live;
 static class Page implements AutoCloseable {
  Page(){live++;}
  public void close(){live--;}
 }
 static BookletScans.View<Page> view;
 static void art(Path dir)throws Exception{
  var audio=dir.resolve("one.FLAC");
  byte[] bad=new byte[64];
  flac(audio,picture(3,pngWidth(48)),picture(4,bad),picture(4,pngWidth(66)),
      picture(5,bad),picture(5,pngWidth(33)),picture(5,pngWidth(44)),picture(6,pngWidth(55)));
  var front=FramingAlbumLibrary.cover(new FramingAlbumLibrary.Entry(
      DiscSettings.AlbumKey.of("Album","Artist","Artist",2026,audio.toString()),List.of(),List.of(audio.toUri().toString())),
      128,id->{throw new AssertionError("host lookup");}).toCompletableFuture().join();
  check(front.getWidth()==48,"front only");
  var back=FramingAlbumLibrary.rearCover(dir,audio,null,()->false);
  check(back.image().getWidth()==66&&back.image().getType()==BufferedImage.TYPE_INT_ARGB_PRE,"embedded back");
  check(FramingAlbumLibrary.rearCover(dir,audio,back.stamp(),()->false).image()==null,"unchanged back");
  var cover=Files.write(dir.resolve("封底.png"),pngWidth(77));
  var external=FramingAlbumLibrary.rearCover(dir,audio,back.stamp(),()->false);
  check(external.image().getWidth()==77,"external first");
  Files.write(cover,bad);
  check(FramingAlbumLibrary.rearCover(dir,audio,external.stamp(),()->false).image().getWidth()==66,
      "corrupt external back falls back to embedded");
  Files.delete(cover);
  var scans=new BookletScans<Page>(Runnable::run,Runnable::run,(w,h,p)->new Page(),v->view=v);
  scans.discover(dir,audio);check(view!=null&&!view.reading()&&view.action().equals("专辑内页"),"book icon");
  scans.toggle();
  check(view.reading()&&view.action().equals("返回曲目")&&view.count()==2&&view.width()==33&&!scans.external(),
      "ordered embedded inserts, damaged first page skipped");
  scans.turn(1);check(view.width()==44&&live==2,"second page");
  scans.turn(-1);check(view.width()==33&&live==2,"previous page cache");
  var art=Files.createDirectory(dir.resolve("Artwork"));
  var page=Files.write(art.resolve("内1.png"),pngWidth(88));
  scans.discover(dir,audio);check(view.width()==88&&view.count()==1&&scans.external(),"external group wins, no mixing");
  Files.write(page,bad);
  scans.discover(dir,audio);check(view.width()==33&&view.count()==2,"bad group fallback");
  var next=dir.resolve("two.flac");flac(next,picture(3,pngWidth(99)),picture(8,pngWidth(22)));
  scans.discover(dir,next);check(view==null&&live==0,"no front or artist as insert");
  check(FramingAlbumLibrary.rearCover(dir,next,null,()->false)==null,"no front as back");
  scans.clear();
 }
 static void labels(Path dir)throws Exception{
  var audio=dir.resolve("private song.flac");
  var next=dir.resolve("two.flac");
  var blue=png(0xff0000ff);var red=png(0xffff0000);
  flac(audio,picture(3,red),picture(4,red),picture(6,new byte[24]),picture(6,blue));
  flac(next,picture(3,red));
  var song=new AtomicReference<>(audio.toUri().toString());
  var made=new ArrayList<Asset>();
  var log=new ArrayList<String>();
  var clock=new AtomicLong(10_000_000_000L);
  try(var service=new LocalDiscService<Asset>(song::get,(b,w,h)->{
   var a=new Asset(b);made.add(a);return a;
  },()->{},log::add,clock::get)){
   service.poll();
   var status=service.artworkStatus(song.get());
   check(status.embedded()&&status==service.artworkStatus(song.get()),"reuse published status");
   var a=get(service,song.get());
   check(a!=null&&a.png.getRGB(32,12)==0xff0000ff&&service.artworkStatus(song.get()).fileName().contains("内嵌"),
       "only a usable media label becomes the disc");
   for(int i=0;i<20;i++){clock.addAndGet(1100000000);service.poll();}
   check(made.size()==1,"unchanged disc is not decoded on each poll");
   var last=service.drawCaseArtwork(song.get(),song.get(),null,false,v->{});
   var old=song.get();song.set(next.toString());service.request(song.get());
   check(service.drawCaseArtwork(old,song.get(),last.painted(),true,v->{throw new AssertionError("stale label");}).pending(),
       "pending file cannot borrow embedded pixels");
   service.poll();check(get(service,song.get())==null&&service.artworkStatus(song.get()).resolved(),
      "front must not replace a missing media label");
   song.set(old);service.poll();
   var custom=Files.write(dir.resolve("cd.png"),red);
   clock.addAndGet(1100000000);service.poll();
   check(get(service,old).png.getRGB(32,12)==0xffff0000,"external supersedes embedded");
   Files.write(custom,new byte[25]);clock.addAndGet(1100000000);service.poll();
   check(get(service,old).png.getRGB(32,12)==0xff0000ff,"unusable external falls back");
   flac(audio,picture(6,red));clock.addAndGet(1100000000);service.poll();
   check(get(service,old).png.getRGB(32,12)==0xffff0000,"retag refresh");
   flac(audio,picture(5,red));clock.addAndGet(1100000000);service.poll();
   check(get(service,old)==null&&service.artworkStatus(old).resolved(),"default after label removed");
   check(log.stream().noneMatch(line->line.contains("private")||line.contains(dir.toString())),"private names");
  }
  for(var a:made)check(a.closed==1,"release once");
 }
 public static void main(String[] args)throws Exception{
  var root=Files.createTempDirectory("flac-pictures");
  try{
   parse(Files.createDirectory(root.resolve("parse")));
   art(Files.createDirectory(root.resolve("art")));
   labels(Files.createDirectory(root.resolve("labels")));
  }finally{
   try(var files=Files.walk(root)){
    for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);
   }
  }
  System.out.println("PASS FLAC picture types 3/4/5/6, bounded seek, URI exclusion, priority, page order, cancellation, cache and file replacement");
 }
}
