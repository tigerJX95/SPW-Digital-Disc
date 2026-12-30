package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.ImageBitmap;
import androidx.compose.ui.graphics.layer.GraphicsLayer;
import androidx.compose.ui.graphics.SkiaBackedCanvas;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkiaImageAsset_skikoKt;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.drawscope.DrawStyle;
import androidx.compose.ui.graphics.drawscope.Fill;
import androidx.compose.ui.graphics.ColorFilter;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Shader;
import org.jetbrains.skia.Surface;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.Path;
import org.jetbrains.skia.PathBuilder;
import org.jetbrains.skia.PathDirection;
import org.jetbrains.skia.Rect;
import org.jetbrains.skia.ImageInfo;
import org.jetbrains.skia.ColorType;
import org.jetbrains.skia.ColorAlphaType;
import java.lang.reflect.Method;
/** Owns decoded local pixels. The service lock prevents close while drawing. */
final class DiscImage implements LocalDiscService.Pixels {
 private static final Method DRAW_IMAGE;
 static{
  try{DRAW_IMAGE=DrawScope.class.getMethod("drawImage-9jGpkUE",ImageBitmap.class,long.class,long.class,long.class,long.class,float.class,DrawStyle.class,ColorFilter.class,int.class);}
  catch(Exception e){throw new ExceptionInInitializerError(e);}
 }
 private final Bitmap nativeBitmap;
 private final ImageBitmap bitmap;
 // SkiaBackedCanvas wraps and closes an Image for each Compose bitmap draw.
 // Share one immutable pixel reference for the sleeve, label and custom disc.
 // Workers needing an independently owned handle still use snapshot().
 private Image drawingImage;
 private Paint drawingPaint;
 private boolean nativeUnavailable;
 private boolean blit(DrawScope scope,int sx,int sy,int sw,int sh,int x,int y,int w,int h){
  if(nativeUnavailable||!(scope.getDrawContext().getCanvas() instanceof SkiaBackedCanvas backed))return false;
  if(drawingImage==null){
   try{
    drawingPaint=new Paint();
    drawingPaint.setAntiAlias(true);
    drawingImage=Image.Companion.makeFromBitmap(nativeBitmap);
    if(drawingImage==null){nativeUnavailable=true;return false;}
   }catch(RuntimeException|LinkageError unavailable){nativeUnavailable=true;return false;}
  }
  // Preserve strict sampling for a cropped label. The entire source is
  // otherwise available, so the backend need not clamp to a subrectangle.
  boolean crop=sx!=0||sy!=0||sw!=width||sh!=height;
  SkiaBackedCanvas_skikoKt.getNativeCanvas(backed).drawImageRect(drawingImage,sx,sy,sx+sw,sy+sh,
      x,y,x+w,y+h,org.jetbrains.skia.SamplingMode.Companion.getLINEAR(),drawingPaint,crop);
  return true;
 }
 private final int width,height;
 private final boolean maskedDisc;
 private Path spinClip;
 private int clipX,clipY,clipSide;
 private CoverWhiteBorders.Bounds coverBounds;
 private CoverWhiteBorders.Mode coverMode;
 private Boolean opaque;
 private VinylPattern.Key pattern;
 private int patternAlbum,patternFallback,patternTint=-1;
 private boolean patternFromCover;
 private VinylPattern.Shape patternChoice;
 private JewelCaseRenderer.SheetControls sheetControls;
 private CoverWhiteBorders.Bounds sheetCrop;
 private boolean sheetHasRear;
 // Snapshot clones share just immutable print values, never a bitmap handle.
 private static final class ColorCache {volatile SpinePalette.Sample sample;}
 private final ColorCache colors;
 private DiscImage(Bitmap bitmap,boolean maskedDisc){this(bitmap,maskedDisc,new ColorCache());}
 private DiscImage(Bitmap bitmap,boolean maskedDisc,ColorCache colors){
  this.colors=colors;
  nativeBitmap=bitmap;this.bitmap=SkiaImageAsset_skikoKt.asComposeImageBitmap(bitmap);
  width=bitmap.getWidth();height=bitmap.getHeight();this.maskedDisc=maskedDisc;
 }
 static ImageBitmap loadResource(String path){
  try(var stream=DiscImage.class.getResourceAsStream(path)){
   if(stream==null)return null;
   try(Image image=Image.Companion.makeFromEncoded(stream.readAllBytes())){
    return SkiaImageAsset_skikoKt.toComposeImageBitmap(image);
   }
  }catch(Exception|LinkageError unavailable){
   return null;
  }
 }
 static LocalDiscService.Decoder<DiscImage> decoder(){
  var artwork=new DiscArtwork();
  return (bytes,width,height)->decode(artwork,bytes,width,height);
 }
 private static DiscImage decode(DiscArtwork artwork,byte[] bytes,int width,int height)throws Exception{
  var prepared=artwork.prepare(bytes,width,height);
  try{bytes=DiscArtwork.pixels(prepared);width=height=prepared.getWidth();}finally{prepared.flush();}
  return fromPixels(bytes,width,height,true);
 }
 static DiscImage fromPixels(byte[] bytes,int width,int height){
  return fromPixels(bytes,width,height,false);
 }
 private static DiscImage fromPixels(byte[] bytes,int width,int height,boolean maskedDisc){
  Bitmap bitmap=null;
  try{
   bitmap=new Bitmap();
   if(!bitmap.installPixels(new ImageInfo(width,height,ColorType.BGRA_8888,ColorAlphaType.PREMUL),bytes,width*4))
    throw new IllegalStateException("Cannot install disc pixels");
   bitmap.setImmutable();
   DiscImage result=new DiscImage(bitmap,maskedDisc);bitmap=null;return result;
  }finally{if(bitmap!=null)bitmap.close();}
 }
 static DiscImage capture(Shader shader,float sourceWidth,float sourceHeight)throws Exception{
  if(shader==null||shader.isClosed())throw new IllegalStateException("Host shader is closed");
  return captureHost(shader,null,sourceWidth,sourceHeight);
 }
 static DiscImage captureLayer(GraphicsLayer layer,float width,float height)throws Exception{
  if(layer==null||!PlaybackCoverLayer.recordedCoverReady(layer))throw new IllegalStateException("Host cover layer unavailable");
  return captureHost(null,layer,width,height);
 }
 private static DiscImage captureHost(Shader shader,GraphicsLayer layer,float sourceWidth,float sourceHeight)throws Exception{
  if(!Float.isFinite(sourceWidth)||!Float.isFinite(sourceHeight)||sourceWidth<=0||sourceHeight<=0)
   throw new IllegalArgumentException("Invalid host image dimensions");
  float factor=Math.min(1,(float)DiscArtwork.MAX_SIDE/Math.max(sourceWidth,sourceHeight));
  int w=Math.max(1,Math.round(sourceWidth*factor)),h=Math.max(1,Math.round(sourceHeight*factor));
  Bitmap bitmap=null;
  try{
   bitmap=new Bitmap();
   if(!bitmap.allocN32Pixels(w,h,false))throw new IllegalStateException("Cover allocation failed");
   if(layer!=null){
    // A replay uses SrcOver, so clear our fresh target first. Submit the
    // existing host recording once, without calling or suppressing its Painter.
    try(var canvas=new org.jetbrains.skia.Canvas(bitmap,new org.jetbrains.skia.SurfaceProps())){
     canvas.clear(0);canvas.scale(w/sourceWidth,h/sourceHeight);
     PlaybackCoverLayer.copyRecordedCover(layer,SkiaBackedCanvas_skikoKt.asComposeCanvas(canvas),sourceWidth,sourceHeight);
    }
   }else{
    // Paint the entire target with Src, including transparent pixels. Avoid
    // a separate surface, image snapshot and readback for every new painter.
    try(var canvas=new org.jetbrains.skia.Canvas(bitmap,new org.jetbrains.skia.SurfaceProps());Paint paint=new Paint()){
     paint.setShader(shader);paint.setBlendMode(org.jetbrains.skia.BlendMode.SRC);
     canvas.scale(w/sourceWidth,h/sourceHeight);
     canvas.drawRect(new Rect(0,0,sourceWidth,sourceHeight),paint);
    }catch(LinkageError unavailable){
     // Hosts with older bindings can still capture with the original raster path.
     bitmap.close();bitmap=null;
     try(Surface surface=Surface.Companion.makeRasterN32Premul(w,h);Paint paint=new Paint()){
      paint.setShader(shader);
      var canvas=surface.getCanvas();canvas.scale(w/sourceWidth,h/sourceHeight);
      canvas.drawRect(new Rect(0,0,sourceWidth,sourceHeight),paint);
      try(Image image=surface.makeImageSnapshot()){bitmap=Bitmap.Companion.makeFromImage(image);}
     }
    }
   }
   bitmap.setImmutable();
   DiscImage result=new DiscImage(bitmap,false);bitmap=null;return result;
  }finally{if(bitmap!=null)bitmap.close();}
 }
 int coverBytes(){return nativeBitmap.computeByteSize();}
 DiscImage shareCover(){
  if(maskedDisc||!nativeBitmap.isImmutable())throw new IllegalStateException("Expected immutable cover");
  var share=nativeBitmap.makeClone();
  try{return new DiscImage(share,false,colors);}
  catch(RuntimeException|Error failure){share.close();throw failure;}
 }
 Image snapshot(){return Image.Companion.makeFromBitmap(nativeBitmap);}
 // The captured bitmap is immutable. Sample once even if the selected fallback or album changes.
 static int dominant(org.jetbrains.skia.Bitmap bitmap){
  return VinylPattern.inspect(bitmap.getWidth(),bitmap.getHeight(),bitmap::getColor);
 }
 // Keep permission to publish a vinyl tint separate from sampling a spine.
 // In particular the previous cover cannot fulfil a new record's colour request.
 private SpinePalette.Sample coverColors(){
  var sample=colors.sample;
  if(sample!=null)return sample;
  if(sampleFailed)return SpinePalette.MISSING;
  try{sample=SpinePalette.sample(width,height,nativeBitmap::getColor);}
  catch(RuntimeException|LinkageError unavailable){sampleFailed=true;return SpinePalette.MISSING;}
  colors.sample=sample;
  return sample;
 }
 SpinePalette spinePalette(){return coverColors().spine();}
 private DiscSettings.VinylDye solidTint;
 private boolean sampleFailed;
 // Diagnostics only read cached state. No pixel reads and no album metadata.
 String colorTrace(DiscSettings.Appearance look,boolean albumOverride,DiscSettings.VinylDye dye,VinylPattern.Key key){
  String source=look.picked()!=null?"MANUAL":!look.followCover()?(look.color()==DiscSettings.VinylColor.RANDOM?"RANDOM":"PRESET")
      :sampleFailed?"READ_ERROR":patternTint==0?"FALLBACK_NEUTRAL":patternTint>0?"COVER":patternTint==-2?"UNAVAILABLE":"UNSAMPLED";
  int pigment=key==null?dye.rgb():key.pigment();
  return "VINYL_COLOR scope="+(albumOverride?"ALBUM":"DEFAULT")+" followCover="+look.followCover()
      +" choice="+look.colorChoice()+" source="+source+" rgb=#"+Integer.toHexString(0x1000000|pigment).substring(1)
      +" pattern="+(key==null?"OFF":key.shape());
 }
 int coverTint(){
  if(patternTint==-1)patternTint=coverColors().pigment();
  return patternTint;
 }
 DiscSettings.VinylDye solidColor(DiscSettings.VinylDye pending,boolean maySample,int albumHash){
  if(solidTint!=null)return solidTint;
  int tint=maySample?coverTint():patternTint;
  if(tint<0)return pending;
  var resolved=DiscSettings.VinylDye.fromCover(tint,albumHash);
  if(tint>0)solidTint=resolved;
  return resolved;
 }
 VinylPattern.Key retainedPattern(int albumHash,int fallback,VinylPattern.Shape choice){
  return retainedPattern(albumHash,fallback,choice,true);
 }
 VinylPattern.Key retainedPattern(int albumHash,int fallback,VinylPattern.Shape choice,boolean followCover){
  return patternAlbum==albumHash&&patternFallback==fallback&&patternChoice==choice&&patternFromCover==followCover?pattern:null;
 }
 VinylPattern.Key pattern(int albumHash,int fallback,VinylPattern.Shape choice){
  return pattern(albumHash,fallback,choice,true);
 }
 VinylPattern.Key pattern(int albumHash,int fallback,VinylPattern.Shape choice,boolean followCover){
  if(retainedPattern(albumHash,fallback,choice,followCover)==null){
   patternAlbum=albumHash;patternFallback=fallback;
   patternChoice=choice;patternFromCover=followCover;
   pattern=VinylPattern.select(albumHash,DiscSettings.VINYL_COLOR_SALT,followCover?solidColor(DiscSettings.VinylDye.PENDING,true,albumHash).rgb():0,fallback,choice);
  }
  return pattern;
 }
 boolean opaqueCover(){
  // Host captures use premultiplied alpha even for JPEGs. Inspect immutable
  // pixels once, and only when an occlusion test is actually needed.
  if(opaque==null){
   try{opaque=nativeBitmap.computeIsOpaque();}
   catch(RuntimeException|LinkageError unavailable){opaque=false;}
  }
  return opaque;
 }
 @Override public long pixelBytes(){return 4L*width*height;}
 float aspect(){return (float)width/height;}
 JewelCaseRenderer.SheetControls sheetControls(CoverWhiteBorders.Bounds crop,boolean hasRear){
  if(sheetControls==null||hasRear!=sheetHasRear||!java.util.Objects.equals(sheetCrop,crop)){
   // The immutable captured pixels own this small palette. A new image,
   // a trim change or the arrival of a back scan changes the sample sites.
   try{
    int x=crop==null?0:crop.x(),y=crop==null?0:crop.y();
    sheetControls=JewelCaseRenderer.SheetControls.sample(
        crop==null?width:crop.width(),crop==null?height:crop.height(),
        crop==null?aspect():crop.displayAspect(),hasRear,(u,v)->nativeBitmap.getColor(x+u,y+v));
   }catch(RuntimeException|LinkageError unavailable){
    sheetControls=JewelCaseRenderer.SheetControls.UNKNOWN;
   }
   sheetCrop=crop;
   sheetHasRear=hasRear;
  }
  return sheetControls;
 }
 int colorAt(float x,float y,CoverWhiteBorders.Bounds crop){
  int startX=crop==null?0:crop.x(),startY=crop==null?0:crop.y();
  int w=crop==null?width:crop.width(),h=crop==null?height:crop.height();
  return nativeBitmap.getColor(startX+Math.clamp((int)(x*w),0,w-1),
      startY+Math.clamp((int)(y*h),0,h-1));
 }
 void drawOverlay(DrawScope scope,CoverSignature.Placement at,float alpha)throws Exception{
  DRAW_IMAGE.invoke(scope,bitmap,0L,pack(width,height),pack(Math.round(at.x()),Math.round(at.y())),
      pack(Math.max(1,Math.round(at.width())),Math.max(1,Math.round(at.height()))),alpha,Fill.INSTANCE,null,3);
 }
 CoverWhiteBorders.Bounds labelBounds(VinylLabelFraming.Crop crop){return crop.pixels(width,height);}
 java.awt.image.BufferedImage labelPreview(){return labelPreview(nativeBitmap);}
 static java.awt.image.BufferedImage labelPreview(Bitmap bitmap){
  try(var original=Image.Companion.makeFromBitmap(bitmap)){return labelPreview(original,480);}
 }
 static java.awt.image.BufferedImage labelPreview(Image original,int maxSize){
  int sourceWidth=original.getWidth(),sourceHeight=original.getHeight();
  float scale=Math.min(1,(float)maxSize/Math.max(sourceWidth,sourceHeight));
  int w=Math.max(1,Math.round(sourceWidth*scale)),h=Math.max(1,Math.round(sourceHeight*scale));
  try(var surface=Surface.Companion.makeRasterN32Premul(w,h)){
   surface.getCanvas().clear(0);
   surface.getCanvas().drawImageRect(original,0,0,sourceWidth,sourceHeight,0,0,w,h,
       org.jetbrains.skia.SamplingMode.Companion.getLINEAR(),null,true);
   try(var thumbnail=surface.makeImageSnapshot();var pixels=Bitmap.Companion.makeFromImage(thumbnail)){
    byte[] rgba=pixels.readPixels(new ImageInfo(w,h,ColorType.RGBA_8888,ColorAlphaType.UNPREMUL),w*4,0,0);
    if(rgba==null)return null;
    var preview=new java.awt.image.BufferedImage(w,h,java.awt.image.BufferedImage.TYPE_INT_ARGB);
    int[] argb=((java.awt.image.DataBufferInt)preview.getRaster().getDataBuffer()).getData();
    for(int i=0,j=0;i<argb.length;i++,j+=4)
     argb[i]=(rgba[j+3]&255)<<24|(rgba[j]&255)<<16|(rgba[j+1]&255)<<8|(rgba[j+2]&255);
    return preview;
   }
  }
 }
 void drawCover(DrawScope scope,float w,float h)throws Exception{
  if(blit(scope,0,0,width,height,0,0,Math.max(1,Math.round(w)),Math.max(1,Math.round(h))))return;
  DRAW_IMAGE.invoke(scope,bitmap,0L,pack(width,height),0L,pack(Math.max(1,Math.round(w)),Math.max(1,Math.round(h))),1f,Fill.INSTANCE,null,3);
 }
 CoverWhiteBorders.Bounds coverBounds(CoverWhiteBorders.Mode mode){
  if(mode!=coverMode){
   var found=CoverWhiteBorders.find(width,height,nativeBitmap::getColor,mode);
   coverBounds=found.trimmedFrom(width,height)?found:null;
   coverMode=mode;
  }
  return coverBounds;
 }
 void drawTrimmedCover(DrawScope scope,float w,float h,CoverWhiteBorders.Bounds bounds)throws Exception{
  if(blit(scope,bounds.x(),bounds.y(),bounds.width(),bounds.height(),0,0,Math.max(1,Math.round(w)),Math.max(1,Math.round(h))))return;
  DRAW_IMAGE.invoke(scope,bitmap,pack(bounds.x(),bounds.y()),pack(bounds.width(),bounds.height()),0L,
   pack(Math.max(1,Math.round(w)),Math.max(1,Math.round(h))),1f,Fill.INSTANCE,null,3);
 }
 void draw(DrawScope scope,float centerX,float centerY,float diameter)throws Exception{
  float scale=diameter/Math.max(width,height);
  int w=Math.max(1,Math.round(width*scale)),h=Math.max(1,Math.round(height*scale));
  if(!blit(scope,0,0,width,height,Math.round(centerX-w*.5f),Math.round(centerY-h*.5f),w,h))
   drawBitmap(scope,bitmap,width,height,centerX,centerY,diameter);
 }
 // Only DiscArtwork.prepare guarantees transparent corners. Never clip a
 // generic bitmap, a cover, or a projected/partially opened case this way.
 void drawMounted(DrawScope scope,float cx,float cy,float diameter,float angle,boolean flat)throws Exception{
  // At quarter turns Skia has a specialized axis-aligned sampler. Keep it
  // intact, including the subpixel rounding at the edge of the disc.
  if(!flat||angle%90f==0||!maskedDisc||width<128||width!=height||!(diameter>=192&&diameter<=4096)
      ||!(scope.getDrawContext().getCanvas() instanceof SkiaBackedCanvas backed)){
   draw(scope,cx,cy,diameter);
   return;
  }
  int side=Math.round(width*(diameter/width));
  int x=Math.round(cx-side*.5f),y=Math.round(cy-side*.5f);
  Path clip=spinClip(x,y,side);
  var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(backed);
  canvas.save();
  try{
   canvas.clipPath(clip,false);
   draw(scope,cx,cy,diameter);
  }finally{canvas.restore();}
 }
 private Path spinClip(int x,int y,int side){
  if(spinClip!=null&&clipX==x&&clipY==y&&clipSide==side)return spinClip;
  float r=side*.5f,u=x+r,v=y+r;
  // Leave the original mask, including its filtered edge, inside the clip.
  float margin=3+3f*side/width;
  try(var path=new PathBuilder()){
   path.addCircle(u,v,r+margin,PathDirection.CLOCKWISE);
   // A circle alone tightens Skia's device clip bounds and changes AA at
   // the four tangencies of the rotating bitmap. Two thin diagonal strips
   // keep its extrema even when the window already crops the corners.
   float h=r+8;
   for(int sign=-1;sign<=1;sign+=2){
    float a=v-sign*h,b=v+sign*h;
    path.moveTo(u-h,a-2).lineTo(u+h,b-2).lineTo(u+h,b+2).lineTo(u-h,a+2).closePath();
   }
   Path next=path.snapshot();
   if(spinClip!=null)spinClip.close();
   spinClip=next;clipX=x;clipY=y;clipSide=side;
   return next;
  }
 }
 static void drawBitmap(DrawScope scope,ImageBitmap bitmap,int width,int height,float cx,float cy,float diameter)throws Exception{
  float scale=diameter/Math.max(width,height);int w=Math.max(1,Math.round(width*scale)),h=Math.max(1,Math.round(height*scale));
  int x=Math.round(cx-w*.5f),y=Math.round(cy-h*.5f);
  DRAW_IMAGE.invoke(scope,bitmap,0L,pack(width,height),pack(x,y),pack(w,h),1f,Fill.INSTANCE,null,3);
 }
 private static long pack(int x,int y){return ((long)x<<32)|(y&0xffffffffL);}
 @Override public void close(){
  if(spinClip!=null){spinClip.close();spinClip=null;}
  if(drawingImage!=null){drawingImage.close();drawingImage=null;}
  if(drawingPaint!=null){drawingPaint.close();drawingPaint=null;}
  nativeBitmap.close();
 }
}
