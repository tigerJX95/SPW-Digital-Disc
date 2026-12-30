package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Surface;

import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;

/** Hold the preparation queue while the real desktop renderer keeps drawing. */
public class BookletPaperTest {
 private static final float SIDE=356.25f;
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final MediaItem item=new MediaItem("Track","Band","Album","Band","/music/1.wav","1",2013,"",1,150000,false,true);
 private final JewelCaseBooklet.Album album=JewelCaseBooklet.group(item,List.of(item),true);

 @SuppressWarnings("unchecked")
 private static CompletableFuture<Image> job(JewelCaseRenderer r)throws Exception{
  return (CompletableFuture<Image>)value(r,"scanPaper");
 }
 Bitmap draw(JewelCaseRenderer r,Surface surface,float side,float turn,BookletScans.View<Image> scan)throws Exception{
  surface.getCanvas().clear(0xff53616f);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  r.draw(scope,(s,w,h)->{},(s,x,y,d)->true,null,side,1,0,turn,0,DiscSettings.Style.CD,
      DiscSettings.VinylColor.BLACK,DiscSettings.ReelColor.SILVER,album,item,-1,false,SheetControls.BOOKLET,
      true,false,0,11,null,null,scan);
  try(var snapshot=surface.makeImageSnapshot()){return Bitmap.Companion.makeFromImage(snapshot);}
 }
 private static void same(Bitmap a,Bitmap b,float turn){
  for(int y=0;y<a.getHeight();y++)for(int x=0;x<a.getWidth();x++){
   int p=a.getColor(x,y),q=b.getColor(x,y);
   if(p==q)continue;
   // Only translucent plastic can round differently when composited over
   // a nontransparent background. Artwork, controls and animated poses match.
   check(turn==1&&x<=SIDE+1&&(x<.04f*SIDE||x>.96f*SIDE||y<.04f*SIDE||y>.96f*SIDE),
       "unexpected print change at "+x+","+y);
   for(int n=0;n<32;n+=8)check(Math.abs((p>>>n&255)-(q>>>n&255))<=3,"rim changed");
  }
 }
 private void run(DiscSettings.Packaging stock)throws Exception{
  var queue=new ArrayDeque<Runnable>();
  try(var material=new JewelCaseMaterial(stock);var live=new JewelCaseRenderer(material);
      var cached=new JewelCaseRenderer(material);var s=Surface.Companion.makeRasterN32Premul(740,370)){
   live.prepareScanPaper(SIDE,queue::add);
   live.prepareScanPaper(SIDE,queue::add);
   check(queue.size()==1&&!job(live).isDone(),"one job per size");
   cached.prepareScanPaper(SIDE,Runnable::run);
   var layer=job(cached).getNow(null);
   check(layer!=null&&!layer.isClosed(),"missing prepared paper");
   for(int page=0;page<2;page++){
    int w=page==0?640:450,h=page==0?380:670;
    var pixels=new BufferedImage(w,h,page==0?BufferedImage.TYPE_INT_RGB:BufferedImage.TYPE_INT_ARGB);
    for(int y=0;y<h;y++)for(int x=0;x<w;x++)
     pixels.setRGB(x,y,((x&255)<<24)|((y&255)<<16)|((x&255)<<8)|((x+y)&255));
    try(var image=SCAN_FACTORY.decodeDetail(w,h,DiscArtwork.encode(pixels))){
     check(image!=null&&image.isOpaque()==(page==0),"opacity");
     for(float turn:new float[]{1f,.78f})for(float delta:new float[]{0,-3,-9}){
      var crop=BookletViewport.FIT.wheel(w,h,.76f,.39f,delta).drag(w,h,-.14f,.21f);
      var view=new BookletScans.View<>(image,w,h,page,page,2,(page+1)+" / 2",crop,null);
      try(var a=draw(live,s,SIDE,turn,view);var b=draw(cached,s,SIDE,turn,view)){
       same(a,b,turn);
      }
      check(job(cached).getNow(null)==layer&&!job(live).isDone(),"pan or flip changed the job");
     }
     if(page==1){
      var view=new BookletScans.View<>(image,w,h,1,1,2,"2 / 2");
      for(int i=1;i<=12;i++)try(var resized=draw(cached,s,SIDE+i,1,view)){
       check(job(cached)==null&&layer.isClosed(),"resize must not build per frame");
      }
      cached.prepareScanPaper(SIDE+12,Runnable::run);
      var replacement=job(cached).getNow(null);
      check(replacement!=null&&replacement.getWidth()>SIDE+10,"new size");
      try(var cleared=draw(cached,s,SIDE+12,1,null)){
       check(job(cached)==null&&replacement.isClosed(),"no scans releases layer");
      }
     }
    }
   }
   var old=job(live);
   live.clearScanPaper();
   queue.remove().run();
   check(old.isDone()&&old.getNow(null)==null&&job(live)==null,"cancelled job resurrected");
   live.prepareScanPaper(1201,queue::add);
   check(queue.isEmpty()&&job(live)==null,"size guard");
   live.prepareScanPaper(SIDE,task->{throw new RejectedExecutionException();});
   live.prepareScanPaper(SIDE,queue::add);
   check(queue.isEmpty()&&job(live).isDone()&&job(live).getNow(null)==null,"retry loop after rejection");
   var last=new JewelCaseRenderer(material);
   Image held;
   try(last){
    last.prepareScanPaper(SIDE,Runnable::run);
    held=job(last).getNow(null);
   }
   check(held!=null&&held.isClosed(),"shutdown releases layer");
  }
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var stock:DiscSettings.Packaging.values())new BookletPaperTest().run(stock);
  System.out.println("PASS booklet paper reuse, transparent scans, controls, resize, worker fallback and release");
 }
}
