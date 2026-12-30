package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Path;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;

/** The custom face must have the same pixels as an unclipped draw, including tangencies. */
public class DiscClipTest {
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private int compared;

 static DiscImage disc(int w,int h,boolean cutout)throws Exception{
  var b=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
  try{
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int a=255;
    if(cutout){
     if(Math.hypot(x-w*.5,y-h*.5)<w*.1)a=0;
     else if(y>=h/2&&x<w/3)a=117;
    }
    b.setRGB(x,y,(a<<24)|((x*7+y&255)<<16)|((y*5-x*3&255)<<8)|((x/9+y/11)%2==0?128:251));
   }
   return DiscImage.decoder().decode(DiscArtwork.encode(b),w,h);
  }finally{b.flush();}
 }
 private byte[] frame(Surface surface,DiscImage face,float d,float angle,boolean clip,boolean flat,int bg)throws Exception{
  var c=surface.getCanvas();
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(c));
  float cx=surface.getWidth()*.535f,cy=surface.getHeight()*.502f;
  c.clear(bg);
  c.save();
  try{
   c.clipRect(2,1,surface.getWidth()-3,surface.getHeight()-1,false);
   c.translate(cx,cy);c.rotate(angle);c.translate(-cx,-cy);
   int depth=c.getSaveCount();
   if(clip)face.drawMounted(scope,cx,cy,d,angle,flat);
   else face.draw(scope,cx,cy,d);
   check(c.getSaveCount()==depth,"unbalanced canvas");
  }finally{c.restore();}
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   return bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
  }
 }
 private void compare(DiscImage face,int side,boolean flat,boolean expected)throws Exception{
  try(var s=Surface.Companion.makeRasterN32Premul(side,side)){
   float d=JewelCaseRenderer.discDiameter(side);
   Path path=null;
   for(float a:new float[]{0,90,180,270,1.67f,14.8f,32.9f,45,89.9f,91.3f,138.27f,247.67f,359.5f}){
    Path previous=(Path)value(face,"spinClip");
    int bg=compared%2==0?0:0xff834383;
    byte[] before=frame(s,face,d,a,false,flat,bg),after=frame(s,face,d,a,true,flat,bg);
    check(before!=null&&after!=null,"missing pixels");
    if(!Arrays.equals(before,after))throw new AssertionError("changed pixel at "+Arrays.mismatch(before,after)+" side="+side+" angle="+a);
    Path current=(Path)value(face,"spinClip");
    if(a%90f==0){
     check(previous==current,"quarter turn should use the original draw");
     compared++;
     continue;
    }
    check((current!=null)==expected,"clip eligibility");
    if(path!=null)check(path==current&&!path.isClosed(),"recreated on spin");
    path=current;
    compared++;
   }
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var test=new DiscClipTest();
  Path last;
  try(var face=disc(1500,1500,true)){
   test.compare(face,470,false,false);
   test.compare(face,176,true,false);
   test.compare(face,470,true,true);
   Path first=(Path)value(face,"spinClip");
   test.compare(face,950,true,true);
   last=(Path)value(face,"spinClip");
   check(first.isClosed()&&last!=first&&!last.isClosed(),"resize should release previous path");
  }
  check(last.isClosed(),"release final clip");
  try(var photo=disc(601,480,false);var cutout=disc(512,381,true);var small=disc(80,80,false)){
   test.compare(photo,401,true,true);
   test.compare(cutout,342,true,true);
   test.compare(small,300,true,false);
  }
  byte[] square=new byte[4*300*300];
  Arrays.fill(square,(byte)255);
  try(var unmasked=DiscImage.fromPixels(square,300,300)){
   test.compare(unmasked,370,true,false);
  }
  System.out.println("PASS mounted disc, "+test.compared+" pixel comparisons, scope and clip lifecycle");
 }
}
