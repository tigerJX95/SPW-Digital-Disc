package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.drawscope.DrawScope;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.ReelColor.*;

public class DiscSurfaceFailureTest {
 private static final class Surface implements DiscSurfaceRaster.Raster {
  final AtomicInteger closes=new AtomicInteger();
  final boolean failClose,failDraw;
  Surface(boolean failClose,boolean failDraw){this.failClose=failClose;this.failDraw=failDraw;}
  public void close(){
   closes.incrementAndGet();
   if(failClose)throw new UnsatisfiedLinkError("controlled release failure");
  }
  public void draw(DrawScope scope,float x,float y,float diameter){
   if(failDraw)throw new IllegalStateException("controlled draw failure");
  }
 }
 private static boolean replacement()throws Exception{
  var silver=new Surface(true,false);
  var gold=new Surface(false,false);
  var first=new CountDownLatch(1);
  var second=new CountDownLatch(1);
  var cache=new DiscSurfaceRaster<DiscSettings.ReelColor>(color->color==SILVER?silver:gold,message->{
   if(message.contains("_READY color=SILVER"))first.countDown();
   if(message.contains("_READY color=GOLD")||message.contains("_FALLBACK"))second.countDown();
  },System::nanoTime,"REEL_RASTER");
  boolean usable;
  try{
   cache.prepare(SILVER);
   if(!first.await(5,TimeUnit.SECONDS))throw new AssertionError("silver never prepared");
   cache.prepare(GOLD);
   if(!second.await(5,TimeUnit.SECONDS))throw new AssertionError("replacement never finished");
   usable=cache.draw(GOLD,null,0,0,420)&&!cache.ready(SILVER,420);
  }finally{try{cache.close();}catch(UnsatisfiedLinkError injected){/* Count repeated releases below. */}}
  System.out.println("Replacement drawable="+usable+", silver closes="+silver.closes+", gold closes="+gold.closes);
  return usable&&silver.closes.get()==1&&gold.closes.get()==1;
 }
 private static boolean drawFailure()throws Exception{
  var bad=new Surface(true,true);
  var ready=new CountDownLatch(1);
  var cache=new DiscSurfaceRaster<DiscSettings.ReelColor>(color->bad,message->{
   if(message.contains("_READY"))ready.countDown();
  },System::nanoTime,"REEL_RASTER");
  boolean fallback=false;
  try{
   cache.prepare(SILVER);
   if(!ready.await(5,TimeUnit.SECONDS))throw new AssertionError("surface never prepared");
   try{fallback=!cache.draw(SILVER,null,0,0,420)&&!cache.ready(SILVER,420);}
   catch(UnsatisfiedLinkError injected){/* The release error escaped into the draw call. */}
  }finally{try{cache.close();}catch(UnsatisfiedLinkError injected){/* Count repeated releases below. */}}
  System.out.println("Draw fallback="+fallback+", failed surface closes="+bad.closes);
  return fallback&&bad.closes.get()==1;
 }
 public static void main(String[] args)throws Exception{
  boolean replaced=replacement();
  boolean recovered=drawFailure();
  if(!replaced||!recovered)throw new AssertionError("surface ownership or fallback failed");
 }
}
