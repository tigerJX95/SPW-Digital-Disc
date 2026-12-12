package io.github.tigerjx95.spwcdprobe;

import java.io.IOException;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.SamplingMode;

/** Stationary molded parts in panel coordinates. Cover artwork and the spinning disc are separate layers. */
final class JewelCaseMaterial implements AutoCloseable {
 enum Fitting {
  TOP_TAB(0,0,192,80), BOTTOM_TAB(0,80,192,80), HINGE_ARM(0,160,192,96),
  HUB(256,0,256,256), VINYL_SPINDLE(192,0,64,64), REEL_SPINDLE(192,64,64,64);

  final int x,y,width,height;
  Fitting(int x,int y,int width,int height){
   this.x=x;this.y=y;this.width=width;this.height=height;
  }
 }
 private final Image tray=load("case-tray.png");
 private final Image spine=load("case-spine.png");
 private final Image fittings=load("case-fittings.png");

 private static Image load(String name){
  try(var input=JewelCaseMaterial.class.getResourceAsStream("/cd-material/"+name)){
   if(input==null)return null;
   var encoded=Image.Companion.makeFromEncoded(input.readAllBytes());
   if(encoded==null)return null;
   // Material is usually prepared while the primary page is idle. Decode
   // here so the first moving frame doesn't pay for lazy PNG decompression.
   try(var bitmap=Bitmap.Companion.makeFromImage(encoded)){
    if(bitmap!=null&&bitmap.getWidth()>0&&bitmap.getHeight()>0){
     bitmap.setImmutable();
     var raster=Image.Companion.makeFromBitmap(bitmap);
     if(raster!=null){encoded.close();return raster;}
    }
   }catch(RuntimeException|LinkageError unavailable){/* Keep the encoded fallback. */}
   return encoded;
  }catch(IOException|RuntimeException|LinkageError unavailable){return null;}
 }
 boolean drawTray(Canvas canvas,Paint paint){
  if(tray==null)return false;
  canvas.drawImageRect(tray,0,0,tray.getWidth(),tray.getHeight(),0,0,1,1,
      SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 boolean drawSpine(Canvas canvas,Paint paint,float left,float top,float right,float bottom){
  if(spine==null)return false;
  canvas.drawImageRect(spine,0,0,spine.getWidth(),spine.getHeight(),left,top,right,bottom,
      SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 boolean draw(Canvas canvas,Paint paint,Fitting part,float x,float y,float width,float height){
  if(fittings==null)return false;
  canvas.drawImageRect(fittings,part.x,part.y,part.x+part.width,part.y+part.height,
      x,y,x+width,y+height,SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 @Override public void close(){
  if(tray!=null)tray.close();
  if(spine!=null)spine.close();
  if(fittings!=null)fittings.close();
 }
}
