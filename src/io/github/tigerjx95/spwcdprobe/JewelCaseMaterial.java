package io.github.tigerjx95.spwcdprobe;

import androidx.compose.material.icons.Icons;
import androidx.compose.material.icons.outlined.ChevronLeftKt;
import androidx.compose.material.icons.outlined.ChevronRightKt;
import androidx.compose.material.icons.outlined.ListKt;
import androidx.compose.material.icons.outlined.ZoomInKt;
import androidx.compose.material.icons.outlined.ZoomOutKt;
import androidx.compose.material.icons.outlined.MenuBookKt;
import androidx.compose.ui.graphics.SkiaBackedPath;
import androidx.compose.ui.graphics.SkiaBackedPath_skikoKt;
import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.compose.ui.graphics.vector.PathParserKt;
import androidx.compose.ui.graphics.vector.VectorPath;
import java.io.IOException;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.Path;
import org.jetbrains.skia.PathAddMode;
import org.jetbrains.skia.PathBuilder;
import org.jetbrains.skia.SamplingMode;
import org.jetbrains.skia.Surface;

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
 final DiscSettings.Packaging packaging;
 final PaperBinding binding;
 final ClearLid lid;
 private final Image tray;
 JewelCaseMaterial(){this(DiscSettings.Packaging.JEWEL);}
 JewelCaseMaterial(DiscSettings.Packaging packaging){
  this(packaging,System.getProperty("os.name","").startsWith("Windows"));
 }
 JewelCaseMaterial(DiscSettings.Packaging packaging,boolean prepareProfiles){
  this.packaging=packaging;
  lid=prepareProfiles&&packaging==DiscSettings.Packaging.JEWEL?new ClearLid():null;
  binding=packaging==DiscSettings.Packaging.GATEFOLD?new PaperBinding(false):null;
  tray=load(packaging==DiscSettings.Packaging.GATEFOLD?"paper-tray.png":"case-tray.png");
  spine=packaging==DiscSettings.Packaging.JEWEL?load("case-spine.png"):null;
 }
 // Optional, per-material RC38 trial. Retain only complete immutable
 // strips. Paint, shaders, renderer, album and window stay with their owner.
 private JewelCaseRenderer.Reflections sharedLights;
 synchronized JewelCaseRenderer.Reflections lights(java.util.function.Supplier<JewelCaseRenderer.Reflections> bake){
  if(disposed)throw new IllegalStateException("Case material closed");
  if(sharedLights!=null)return sharedLights;
  var trial=bake.get();
  if(trial.complete())sharedLights=trial;
  // An incomplete set uses the renderer's ordinary shader fallback. It
  // belongs to this renderer only, and must not poison a later attempt.
  return trial;
 }
 private int trayReaders;
 private boolean disposed;
 private final Image spine;
 private final Image fittings=load("case-fittings.png");

 // These host icons are untransformed, filled paths on a 24-unit grid.
 // Flatten once during material warm-up. The same paths follow the moving
 // lid and stay on the flat page, independent of the SaltUI hit targets.
 final Path previous=icon(ChevronLeftKt.getChevronLeft(Icons.Outlined.INSTANCE));
 final Path next=icon(ChevronRightKt.getChevronRight(Icons.Outlined.INSTANCE));
 final Path book=icon(MenuBookKt.getMenuBook(Icons.Outlined.INSTANCE));
 final Path tracks=icon(ListKt.getList(Icons.Outlined.INSTANCE));
 final Path magnify=icon(ZoomInKt.getZoomIn(Icons.Outlined.INSTANCE));
 final Path fit=icon(ZoomOutKt.getZoomOut(Icons.Outlined.INSTANCE));

 private static Path icon(ImageVector image){
  try(var builder=new PathBuilder()){
   var root=image.getRoot();
   for(int i=0;i<root.getSize();i++){
    var vector=(VectorPath)root.get(i);
    var outline=PathParserKt.toPath(vector.getPathData(),new SkiaBackedPath());
    try(var path=SkiaBackedPath_skikoKt.asSkiaPath(outline)){
     builder.addPath(path,PathAddMode.APPEND);
    }
   }
   return builder.detach();
  }
 }

 static Image load(String name){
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
 // These two textures are sampled in full. Avoid a per-pixel subset
 // constraint, especially on projected panels. The atlas remains strict.
 boolean drawTray(Canvas canvas,Paint paint){
  if(tray==null)return false;
  canvas.drawImageRect(tray,0,0,tray.getWidth(),tray.getHeight(),0,0,1,1,
      SamplingMode.Companion.getLINEAR(),paint,false);
  return true;
 }
 // The predecoded tray is an immutable CPU image. A worker borrows it
 // only while sampling. Closing the plugin never waits for a raster pass.
 Image sampleTray(float side){
  synchronized(this){
   if(disposed||tray==null)return null;
   trayReaders++;
  }
  float offset=side-(int)side;
  try(var layer=Surface.Companion.makeRasterN32Premul((int)Math.ceil(side+offset),(int)Math.ceil(side));
      var ink=new Paint()){
   var canvas=layer.getCanvas();
   canvas.clear(0);
   // The flat hinge starts at x=side. Preserve its subpixel position
   // when the window or the display scaling gives a fractional width.
   canvas.translate(offset,0);
   canvas.scale(side,side);
   ink.setAntiAlias(true);
   ink.setColor(0xffffffff);
   drawTray(canvas,ink);
   return layer.makeImageSnapshot();
  }finally{
   synchronized(this){if(--trayReaders==0&&disposed)tray.close();}
  }
 }
 boolean drawSpine(Canvas canvas,Paint paint,float left,float top,float right,float bottom){
  if(spine==null)return false;
  canvas.drawImageRect(spine,0,0,spine.getWidth(),spine.getHeight(),left,top,right,bottom,
      SamplingMode.Companion.getLINEAR(),paint,false);
  return true;
 }
 boolean draw(Canvas canvas,Paint paint,Fitting part,float x,float y,float width,float height){
  if(fittings==null)return false;
  canvas.drawImageRect(fittings,part.x,part.y,part.x+part.width,part.y+part.height,
      x,y,x+width,y+height,SamplingMode.Companion.getLINEAR(),paint,true);
  return true;
 }
 @Override public void close(){
  previous.close();next.close();book.close();tracks.close();magnify.close();fit.close();
  synchronized(this){
   disposed=true;
   if(sharedLights!=null){sharedLights.close();sharedLights=null;}
   if(tray!=null&&trayReaders==0)tray.close();
  }
  if(binding!=null)binding.close();
  if(lid!=null)lid.close();
  if(spine!=null)spine.close();
  if(fittings!=null)fittings.close();
 }
}
