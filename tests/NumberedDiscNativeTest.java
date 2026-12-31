package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.LocalDiscServiceTest.check;
import static io.github.tigerjx95.spwcdprobe.LocalDiscFixTest.image;

/** Physical media handoff with simulated CUE segment markers and production Skia disc pixels. */
public final class NumberedDiscNativeTest {
 private static String marker(String song,long start)throws Exception{
  var bytes=MessageDigest.getInstance("SHA-256").digest(song.getBytes(StandardCharsets.UTF_8));
  return HexFormat.of().formatHex(bytes)+":"+start+":test";
 }
 private static DiscImage read(LocalDiscService<DiscImage> service,String song,int expected)throws Exception{
  LocalDiscServiceTest.fresh(service);
  var painted=new AtomicReference<DiscImage>();
  check(service.drawFor(song,disc->{
   try(var im=disc.snapshot();var bitmap=Bitmap.Companion.makeFromImage(im)){
    int rgb=bitmap.getColor(bitmap.getWidth()/4,bitmap.getHeight()/2);
    for(int shift:new int[]{0,8,16})check(Math.abs(((rgb>>shift)&255)-((expected>>shift)&255))<8,"wrong Skia disc");
    painted.set(disc);
   }
  })&&painted.get()!=null,"disc pixels not rendered");
  return painted.get();
 }
 private static void mounted(JewelCaseDiscTest.Player player,LocalDiscService<DiscImage> service,
     String cover,String path,int expected)throws Exception{
  var track=new MediaItem("Song","Artist","Album","Artist",path,path,2003,"",1001,59000,false,true);
  var method=JewelCaseHingeTest.method(player.type,"drawCaseDisc",LocalDiscService.class,String.class,
      MediaItem.class,LocalDiscService.Draw.class);
  var scope=new CanvasDrawScope();
  try(var surface=Surface.Companion.makeRasterN32Premul(256,256)){
   surface.getCanvas().clear(0xff222222);
   scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
   LocalDiscService.Draw<DiscImage> draw=im->im.drawMounted(scope,128,128,256,37,true);
   var face=method.invoke(player.frame,service,cover,track,draw);
   check(face==RootRenderer.LocalFace.CUSTOM,"mounted disc disappeared: "+face);
   try(var img=surface.makeImageSnapshot();var pixels=Bitmap.Companion.makeFromImage(img)){
    int rgb=pixels.getColor(64,128);
    for(int shift:new int[]{0,8,16})check(Math.abs(((rgb>>shift)&255)-((expected>>shift)&255))<8,"incorrect mounted pixels");
   }
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  Path folder=Files.createTempDirectory("spw-multi-");
  try{
   String first=Files.createFile(folder.resolve("CD1.wav")).toString();
   String second=Files.createFile(folder.resolve("专辑 [CD2](2003)[WAV].wav")).toString();
   var red=image("jpg",0xffff0000);var green=image("png",0xff00ff00);
   Files.write(folder.resolve("CD1.jpg"),red);
   Files.write(folder.resolve("disc02.png"),green);
   Files.write(folder.resolve("cover.png"),image("png",0xff0000ff));
   var album=new FramingAlbumLibrary.Entry(new DiscSettings.AlbumKey("Album","Artist",2003,null),List.of(),List.of(first));
   var preview=FramingAlbumLibrary.cover(album,42,id->null).toCompletableFuture().get();
   check(preview!=null&&preview.getRGB(0,0)==0xff0000ff,"CD1.jpg must not replace cover.png");
   preview.flush();
   var cue=new CuePlaybackTrack.MediaHandoff<String>(s->s);
   var playing=new AtomicReference<>(cue.observe(first,marker(first,0),0));
   try(var service=new LocalDiscService<DiscImage>(playing::get,DiscImage.decoder(),()->{},s->{})){
    var a=read(service,first,0xffff0000);
    playing.set(cue.observe(null,null,1));
    check(read(service,first,0xffff0000)==a,"short empty CUE sample");
    playing.set(cue.observe(first,marker(first,750),2));
    check(read(service,first,0xffff0000)==a,"same WAV across CUE segments");
    var player=new JewelCaseDiscTest.Player();
    mounted(player,service,first,first,0xffff0000);
    playing.set(cue.observe(second,marker(first,750),3));
    mounted(player,service,first,second,0xffff0000);
    service.request(second);
    mounted(player,service,null,second,0xffff0000);
    check(!service.artworkStatus(second).resolved(),"bridge must not claim readiness");
    check(read(service,second,0xff00ff00)!=a,"physical WAV wins over outgoing segment");
    mounted(player,service,null,second,0xff00ff00);
    playing.set(cue.observe(first,marker(first,0),4));
    service.request(first);
    mounted(player,service,first,first,0xff00ff00);
    check(read(service,first,0xffff0000)==a,"return to first WAV reuses its own verified image");
    mounted(player,service,first,first,0xffff0000);

    Path flac=folder.resolve("Album CD3.flac");
    FlacPicturesTest.flac(flac,FlacPicturesTest.picture(6,green));
    playing.set(flac.toString());
    read(service,playing.get(),0xff00ff00);
    check(service.artworkStatus(playing.get()).embedded(),"missing numbered disc falls back to embedded type 6");
    Files.write(folder.resolve("disc3.jpg"),red);
    read(service,playing.get(),0xffff0000);
    check("disc3.jpg".equals(service.artworkStatus(playing.get()).fileName()),"new numbered file replaces embedded");
    var song=playing.get();
    mounted(player,service,song,song,0xffff0000);
    service.setOrder(new LocalDiscService.LookupOrder(LocalDiscService.DEFAULT_NAMES,true));
    read(service,song,0xff00ff00);
    check(service.artworkStatus(song).embedded(),"embedded preference wins over a numbered disc");
    mounted(player,service,song,song,0xff00ff00);
    service.setOrder(LocalDiscService.LookupOrder.DEFAULT);
    read(service,song,0xffff0000);
    mounted(player,service,song,song,0xffff0000);
    FlacPicturesTest.flac(flac,FlacPicturesTest.picture(6,new byte[24]));
    service.setOrder(new LocalDiscService.LookupOrder(LocalDiscService.DEFAULT_NAMES,true));
    read(service,song,0xffff0000);
    check(!service.artworkStatus(song).embedded(),"unreadable media picture falls back to numbered file");
    mounted(player,service,song,song,0xffff0000);
   }
  }finally{
   try(var files=Files.walk(folder)){for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);}
  }
  System.out.println("PASS numbered JPG and PNG with Skia, simulated CUE handoffs, same-name framing, FLAC type 6 priority changes, fallback and mounted pixels");
 }
}
