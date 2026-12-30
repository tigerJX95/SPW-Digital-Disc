package io.github.tigerjx95.spwcdprobe;
/** Native-pixel boundary double. Never packaged in the plugin. */
final class DiscImage implements LocalDiscService.Pixels {
 int coverBytes(){return 0;}
 static float lastOverlayOpacity;
 int closes;
 boolean failOnClose;
 static DiscImage fromPixels(byte[] rgba,int width,int height){return new DiscImage();}
 int colorAt(float x,float y,CoverWhiteBorders.Bounds crop){return 0xff10131e;}
 void drawOverlay(androidx.compose.ui.graphics.drawscope.DrawScope scope,CoverSignature.Placement at,float opacity){
  lastOverlayOpacity=opacity;
 }
 public long pixelBytes(){return 4;}
 public void close(){
  if(++closes>1)throw new AssertionError("double close");
  if(failOnClose)throw new IllegalStateException("simulated release failure");
 }
}
