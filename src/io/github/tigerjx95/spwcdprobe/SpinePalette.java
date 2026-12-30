package io.github.tigerjx95.spwcdprobe;

import java.util.function.IntBinaryOperator;
import static io.github.tigerjx95.spwcdprobe.VinylPattern.MIN_PIGMENT_PEAK;

/** Immutable print colours. The wash is translucent so the existing paper grain,
 * folds and shadows survive. Never keep a reference to a cover or a painter. */
record SpinePalette(int wash,int ink,int rule) {
 static final SpinePalette STOCK=new SpinePalette(0,0xff362821,0xff927058);
 static final int LIGHT_INK=0xfffffcf6,DARK_INK=0xff191719;
 record Sample(int pigment,SpinePalette spine){}
 static final Sample MISSING=new Sample(-2,STOCK);

 // Pigment selection is shared with coloured vinyl. The average of visible
 // samples also retains the value of black-and-white and deep-toned sleeves.
 private static final class Meter implements IntBinaryOperator {
  final IntBinaryOperator pixels;
  int count,red,green,blue;
  Meter(IntBinaryOperator pixels){this.pixels=pixels;}
  @Override public int applyAsInt(int x,int y){
   int argb=pixels.applyAsInt(x,y);
   if((argb>>>24)>=144){
    count++;red+=argb>>>16&255;green+=argb>>>8&255;blue+=argb&255;
   }
   return argb;
  }
 }
 static Sample sample(int width,int height,IntBinaryOperator pixels){
  var meter=new Meter(pixels);
  int pigment=VinylPattern.inspect(width,height,meter);
  if(pigment<0||meter.count==0)return MISSING;
  int mean=(meter.red/meter.count)<<16|(meter.green/meter.count)<<8|meter.blue/meter.count;
  int rgb=pigment==0?mean:pigment;
  // The record pigment lifts dark colours. Restore depth on the
  // printed binding without turning a bright accent on black into grey.
  if(peak(rgb)==MIN_PIGMENT_PEAK&&pigment!=0&&peak(mean)<MIN_PIGMENT_PEAK)
   rgb=mix(0,rgb,Math.max(80,peak(mean))*255/MIN_PIGMENT_PEAK);
  return new Sample(pigment,print(rgb));
 }
 private static int peak(int rgb){return Math.max(rgb>>16&255,Math.max(rgb>>8&255,rgb&255));}
 private static SpinePalette print(int rgb){
  // Compare the two readable prints, including the native paper underneath.
  // Use the nearer colour so saturated reds need not turn pastel for dark ink.
  final int paper=0xe7dfcf,darkAlpha=221,paleAlpha=197;
  int dark=rgb,pale=rgb;
  for(int i=0;i<24&&luma(mix(0xffffff,dark,darkAlpha))>.127;i++)dark=mix(dark,0,12);
  for(int i=0;i<24&&luma(mix(0xb5ad9c,pale,paleAlpha))<.31;i++)pale=mix(pale,0xfffcf5,14);
  int deep=mix(paper,dark,darkAlpha),pastel=mix(paper,pale,paleAlpha);
  boolean lightInk=distance(deep,rgb)<distance(pastel,rgb);
  int wash=lightInk?darkAlpha<<24|dark:paleAlpha<<24|pale;
  int ink=lightInk?LIGHT_INK:DARK_INK;
  int rule=0xff000000|mix(lightInk?deep:pastel,ink,141);
  return new SpinePalette(wash,ink,rule);
 }
 private static int distance(int a,int b){
  int r=(a>>16&255)-(b>>16&255),g=(a>>8&255)-(b>>8&255),blue=(a&255)-(b&255);
  return r*r+g*g+blue*blue;
 }
 private static int channel(int a,int b,int k){return ((a&255)*(255-k)+(b&255)*k+127)/255;}
 static int mix(int a,int b,int k){
  return channel(a>>>16,b>>>16,k)<<16|channel(a>>>8,b>>>8,k)<<8|channel(a,b,k);
 }
 private static double linear(int value){
  double x=(value&255)/255.0;
  return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);
 }
 static double luma(int rgb){
  return .2126*linear(rgb>>>16)+.7152*linear(rgb>>>8)+.0722*linear(rgb);
 }
}
