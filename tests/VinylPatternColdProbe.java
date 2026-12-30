package io.github.tigerjx95.spwcdprobe;

import java.util.Arrays;
import java.util.concurrent.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Run in a fresh JVM. The input cover is already decoded, as it is in the player. */
public final class VinylPatternColdProbe {
 public static void main(String[] args)throws Exception{
  var choice=args.length<2||"RANDOM".equals(args[1])?null:VinylPattern.Shape.valueOf(args[1]);
  boolean follow=args.length<3||!"palette".equals(args[2]);
  int side=4000;
  byte[] bytes=new byte[4*side*side];
  for(int k=0;k<bytes.length;k+=4){
   bytes[k]=0x23;bytes[k+1]=0x78;bytes[k+2]=(byte)0xec;bytes[k+3]=(byte)0xff;
  }
  int fallback=VinylColor.BLUE.shade(85);
  var album=AlbumKey.of("Sunset","Band","Singer",2026,"1.flac");
  int salt=VINYL_COLOR_SALT;
  boolean prepared=args.length>0&&args[0].equals("primary");
  var log=new LinkedBlockingQueue<String>();
  Thread caller=Thread.currentThread();
  try(var cover=DiscImage.fromPixels(bytes,side,side);
      var cache=DiscSurfaceRaster.patterns(log::add,worker->{
       if(Thread.currentThread()==caller)throw new AssertionError("bake on caller");
      })){
   if(prepared){
    int tint=0;
    if(follow){
     try(var primary=cover.snapshot();var bitmap=org.jetbrains.skia.Bitmap.Companion.makeFromImage(primary)){
      tint=DiscImage.dominant(bitmap);
     }
    }
    cache.prepare(VinylPattern.select(album.colorHash(),salt,tint,fallback,choice));
    String line=log.poll(10,TimeUnit.SECONDS);
    if(line==null||!line.contains("READY"))throw new AssertionError("idle preparation");
   }
   long start=System.nanoTime();
   var key=cover.pattern(album.colorHash(),fallback,choice,follow);
   long selected=System.nanoTime();
   cache.prepare(key);
   long submitted=System.nanoTime();
   String report=prepared?null:log.poll(10,TimeUnit.SECONDS);
   boolean hit=cache.ready(key,612);
   long done=System.nanoTime();
   if(!hit||choice!=null&&key.shape()!=choice||key.pigment()!=(follow?0xec7823:(fallback&0xffffff))||!prepared&&(report==null||!report.startsWith("VINYL_PATTERN_READY")))
    throw new AssertionError(report);
   if(prepared)report="cacheHit=true";
   startRepeat(cover,cache,album,fallback,key,choice,follow);
   System.out.println("shape="+key.shape()+" sampleUs="+(selected-start)/1000+" submitUs="+(submitted-selected)/1000
       +" toReadyUs="+(done-start)/1000+" "+report);
   if(!log.isEmpty())throw new AssertionError("repeat publication");
  }
 }
 private static void startRepeat(DiscImage cover,DiscSurfaceRaster<VinylPattern.Key> cache,
     AlbumKey album,int fallback,VinylPattern.Key first,VinylPattern.Shape choice,boolean follow){
  long[] samples=new long[40];
  for(int i=0;i<samples.length;i++){
   long t=System.nanoTime();
   for(int j=0;j<1000;j++){
    var k=cover.pattern(album.colorHash(),fallback,choice,follow);
    if(k!=first)throw new AssertionError("changed immutable key");
    cache.prepare(k);
   }
   samples[i]=System.nanoTime()-t;
  }
  Arrays.sort(samples);
  System.out.print("cachedNs="+samples[20]/1000+" ");
 }
}
