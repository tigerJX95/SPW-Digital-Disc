package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Native comparison of a deadline miss, movement, pause, and the filter restored at rest. */
public class BookletDragFrameTest {
 static BookletScans.View<Image> view(Image page,float x){
  return new BookletScans.View<>(page,1280,1280,0,0,1,"1 / 1",new BookletViewport(4,x,.06f),page);
 }
 static byte[] pixels(Bitmap b){
  try(b){return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);}
 }
 static void prime(CaseDrawTiming t,Image page,float x){
  long ms=1_000_000,now=System.nanoTime();
  t.reset();
  t.begin(now-90*ms,356.25f,view(page,x-.18f));t.end(now-75*ms,true);
  t.pan(now-60*ms);t.begin(now-54*ms,356.25f,view(page,x-.09f));t.end(now-7*ms,true);
  t.pan(now-2*ms);
 }
 public static void main(String... args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var painter=new BookletPaperTest();
  int n=0;
  try(var mat=new JewelCaseMaterial();var r=new JewelCaseRenderer(mat);
      var surface=Surface.Companion.makeRasterN32Premul(740,370)){
   r.prepareScanPaper(356.25f,Runnable::run);
   for(boolean translucent:new boolean[]{false,true}){
    var b=new BufferedImage(1500,1500,translucent?BufferedImage.TYPE_INT_ARGB:BufferedImage.TYPE_INT_RGB);
    for(int y=0;y<1500;y++)for(int x=0;x<1500;x++)
      b.setRGB(x,y,(translucent?0x84000000:0xff000000)|((x+y)%3==0?0x105090:0xfaf3ee));
    try(var hd=JewelCaseRenderer.SCAN_FACTORY.decodeDetail(1500,1500,DiscArtwork.encode(b))){
     check(hd!=null&&hd.isOpaque()!=translucent,"image opacity");
     for(float x:new float[]{-.79f,-.381f,.04f,.29f,.782f}){
      var scene=view(hd,x);
      r.drawTiming.reset();
      byte[] a=pixels(painter.draw(r,surface,356.25f,1,scene));
      prime(r.drawTiming,hd,x);
      byte[] drag=pixels(painter.draw(r,surface,356.25f,1,scene));
      check(Arrays.equals(a,drag)==translucent,"adaptive filtering only for a moving opaque scan");
      for(int y=0;y<370;y++)for(int u=0;u<740;u++)if(y>316||u>348){
       int j=(y*740+u)*4;
       if(!Arrays.equals(a,j,j+4,drag,j,j+4))throw new AssertionError("footer or disc changed");
      }
      check(r.drawTiming.needsRefine(System.nanoTime()+100_000_000L)!=translucent,"paused player should request one last frame");
      byte[] stopped=pixels(painter.draw(r,surface,356.25f,1,scene));
      check(Arrays.equals(a,stopped),"settled image must be byte identical");
      check(!r.drawTiming.needsRefine(System.nanoTime()+400_000_000L),"stop invalidating at rest");
      prime(r.drawTiming,hd,x);
      byte[] lid=pixels(painter.draw(r,surface,356.25f,.78f,scene));
      r.drawTiming.reset();
      check(Arrays.equals(lid,pixels(painter.draw(r,surface,356.25f,.78f,scene))),"a turning lid must not inherit the preview");
      n++;
     }
    }finally{b.flush();}
   }
  }
  System.out.println("PASS "+n+" opaque/transparent drag positions, unchanged footer, full quality at rest and during lid movement");
 }
}
