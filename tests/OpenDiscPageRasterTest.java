package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Compare the very first restored pixels with an ordinary lid's endpoint at a frozen angle. */
public final class OpenDiscPageRasterTest {
 static byte[] render(CasePackagingTest f,JewelCaseRenderer renderer,JewelCaseBooklet.Album album,
                      boolean cover,float exposure,float angle)throws Exception{
  var canvas=f.surface.getCanvas();
  canvas.clear(f.background);
  f.flat=exposure==1;f.angle=angle;
  renderer.draw(f.scope,f.cover,f.disc,f.layer,f.side,1,0,exposure,angle,DiscSettings.Style.CD,
      DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,album,f.item,-1,cover,
      JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
  try(var snap=f.surface.makeImageSnapshot();var pixels=Bitmap.Companion.makeFromImage(snap)){
   return pixels.readPixels(pixels.getImageInfo(),pixels.getRowBytes(),0,0);
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int count=0,peak=0;
  for(var kind:DiscSettings.Packaging.values())try(var material=new JewelCaseMaterial(kind)){
   for(float side:new float[]{263.5f,480f})for(boolean cover:new boolean[]{false,true})
    try(var f=new CasePackagingTest(side);var normal=new JewelCaseRenderer(material);var fresh=new JewelCaseRenderer(material)){
     var sheet=cover?JewelCaseRenderer.Sheet.COVER:JewelCaseRenderer.Sheet.TRACKS;
     var saved=new OpenDiscPage(f.item,-1,DiscMotionStyle.JEWEL_CASE,kind,100,sheet,0,f.album);
     normal.prepareOpening(f.side,f.box,f.album,f.item,-1,0,11,Runnable::run);
     for(float p:new float[]{0,.18f,.57f,.93f})render(f,normal,f.album,cover,p,0);
     byte[] before=render(f,normal,f.album,cover,1,57.5f);
     var motion=new DiscTransition();motion.setStyle(saved.style());motion.restoreOpen();
     byte[] first=render(f,fresh,saved.preview(),cover,motion.pose().exposed(),57.5f);
     byte[] reloaded=render(f,fresh,f.album,cover,motion.pose().exposed(),57.5f);
     check(before!=null&&before.length>0&&Arrays.equals(before,first),"first open pixels "+kind+" "+side+" "+sheet);
     check(Arrays.equals(first,reloaded),"booklet publication changed pixels "+kind+" "+side+" "+sheet);
     // Compare like tray modes exactly, and also compare the change from
     // direct to cached sampling under JewelCaseTrayTest's existing limits.
     for(var r:new JewelCaseRenderer[]{normal,fresh}){
      r.prepareTray(side,Runnable::run);r.prepareTray(side,Runnable::run);
     }
     var a=render(f,normal,f.album,cover,1,57.5f);
     var b=render(f,fresh,saved.preview(),cover,1,57.5f);
     check(Arrays.equals(a,b),"warmed open pixels "+kind+" "+side+" "+sheet);
     int width=f.surface.getWidth();
     for(int i=0;i<a.length;i++)if(a[i]!=first[i]){
      int x=i/4%width,y=i/4/width;
      check(x>=(int)side&&x<Math.ceil(2*side)&&y<Math.ceil(side),"changed outside tray");
      peak=Math.max(peak,Math.abs((a[i]&255)-(first[i]&255)));
     }
     check(peak<=3,"cached tray exceeds the existing per-channel limit");
     count++;
    }
  }
  System.out.println("PASS "+count+" exact open endpoint, first restored frame and booklet comparisons in each tray mode, cross-mode peak="+peak);
 }
}
