package io.github.tigerjx95.spwcdprobe;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;

public final class CaseBoundaryTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static void images()throws Exception{
  Path folder=Files.createTempDirectory("spw-case-boundary");
  Path first=folder.resolve("back.png"),fallback=folder.resolve("back.jpg");
  try{
   var bitmap=new BufferedImage(512,320,BufferedImage.TYPE_INT_RGB);
   check(ImageIO.write(bitmap,"bmp",first.toFile()),"BMP fixture");
   check(FramingAlbumLibrary.rearCover(folder)==null,"unexpected sidecar format");
   check(ImageIO.write(new BufferedImage(48,36,BufferedImage.TYPE_INT_RGB),"jpg",fallback.toFile()),"JPEG fixture");
   var back=FramingAlbumLibrary.rearCover(folder);
   check(back!=null&&back.getWidth()==48,"valid fallback must remain available");
   back.flush();
   check(ImageIO.write(bitmap,"png",first.toFile()),"PNG fixture");
   var calls=new AtomicInteger();
   check(FramingAlbumLibrary.rearCover(folder,null,null,()->calls.incrementAndGet()>=2)==null,
       "cancelled scan cannot fall through to another candidate");
   var decode=FramingAlbumLibrary.class.getDeclaredMethod("decode",byte[].class,int.class,BooleanSupplier.class);
   decode.setAccessible(true);
   byte[] bytes=Files.readAllBytes(first);
   calls.set(0);
   BooleanSupplier cancelled=()->calls.incrementAndGet()>=3;
   check(decode.invoke(null,bytes,64,cancelled)==null&&calls.get()>=3,"no codec retry after cancellation");
   var healthy=FramingAlbumLibrary.decode(bytes,64);
   check(healthy!=null&&healthy.getWidth()==64&&healthy.getHeight()==40,"later read unaffected");
   healthy.flush();
   var local=folder.resolve("01 空格.flac");
   check(local.toAbsolutePath().normalize().equals(AlbumArtworkDirectory.audioPath(local.toUri().toString())),"file URI");
   check(AlbumArtworkDirectory.audioPath("https://invalid.example/one\ntwo.flac")==null,"multi-line remote URI");
   check(AlbumArtworkDirectory.audioPath("C:\\Music\\01.flac")!=null,"local drive path");
  }finally{Files.deleteIfExists(first);Files.deleteIfExists(fallback);Files.deleteIfExists(folder);}
 }
 private static void labels(){
  String limit="星".repeat(1024);
  check(JewelCaseRenderer.displayText(limit).equals(limit),"exact boundary");
  String longName=limit.repeat(8),prefix=limit.substring(0,1022);
  for(String cluster:List.of("𠀀","e\u0301","👩‍🎤")){
   check(JewelCaseRenderer.displayText(prefix+cluster+"end").equals(prefix+"…"),"keep graphemes intact");
  }
  check(JewelCaseRenderer.verticalSpineCells(longName).size()==1024,"bounded native text work");
  check(JewelCaseRenderer.verticalSpineCells("逆光").equals(List.of("逆","光")),"upright Han");
  check(JewelCaseRenderer.verticalSpineCells("逆光 Backlight").isEmpty(),"one mixed line");
  var item=new MediaItem("title","artist",longName,"artist","/music/one.flac","id",2026,"",1,120000,false,true);
  var album=JewelCaseBooklet.group(item,List.of(item),true);
  check(album.title().equals(longName)&&JewelCaseBooklet.key(item).title().equals(longName),"original key and metadata");
 }
 public static void main(String[] args)throws Exception{
  images();labels();
  System.out.println("PASS: sidecar signature, next candidate, cancellation during scan and decode, paths, bounded labels");
 }
}
