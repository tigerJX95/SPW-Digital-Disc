package io.github.tigerjx95.spwcdprobe;

import java.util.concurrent.atomic.AtomicInteger;
import static io.github.tigerjx95.spwcdprobe.SpinePalette.*;

/** No Skia runtime is needed by the packaging gate. */
public final class SpinePaletteTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static SpinePalette solid(int color){return sample(1,1,(x,y)->color).spine();}
 private static int print(SpinePalette p,int stock){return mix(stock,p.wash(),p.wash()>>>24);}
 private static double contrast(int foreground,int background){
  double a=luma(foreground)+.05,b=luma(background)+.05;
  return Math.max(a,b)/Math.min(a,b);
 }
 public static void main(String[] args){
  check(sample(0,70,(x,y)->0).spine()==STOCK&&solid(0x00ff3344)==STOCK,"missing or transparent cover");
  int red=print(solid(0xffe23654),0xe7dfcf);
  check((red>>16&255)-(red>>8&255)>80&&(red>>8&255)<95,"red became pastel");
  var blue=solid(0xff194b9b);
  check(blue.ink()==LIGHT_INK&&solid(0xfff3dc9d).ink()==DARK_INK,"light and dark stock");
  check(solid(0xff0a0a0a).ink()==LIGHT_INK&&solid(0xfffafafa).ink()==DARK_INK,"monochrome lightness");
  check(solid(0xff031635).wash()!=solid(0xff245db7).wash(),"preserve dark sleeve value");
  var result=sample(32,32,(x,y)->x<16?0x0011ffff:x<28?0xff194b9b:0xffe22510);
  check(result.pigment()==VinylPattern.inspect(32,32,(x,y)->x<16?0x0011ffff:x<28?0xff194b9b:0xffe22510),"vinyl changed");
  check((result.spine().wash()&255)>(result.spine().wash()>>16&255),"main hue, ignore transparency");
  for(int width:new int[]{1,40,1111,4000}){
   var reads=new AtomicInteger();
   var grey=sample(width,4000,(x,y)->{
    check(x>=0&&x<width&&y>=0&&y<4000,"bounds");
    reads.incrementAndGet();return 0xff808080;
   });
   check(grey.pigment()==0&&grey.spine()!=STOCK&&reads.get()<=1280,"neutral pass budget");
  }
  double min=100;
  int checked=0;
  for(int r=0;r<256;r+=17)for(int g=0;g<256;g+=17)for(int b=0;b<256;b+=17){
   int argb=0xff000000|r<<16|g<<8|b;
   var p=solid(argb);
   check(p!=STOCK&&p.wash()>>>24<255,"paper texture");
   check(p.equals(solid(argb)),"non-deterministic");
   for(int paper:new int[]{0xb5ad9c,0xe7dfcf,0xffffff}){
    int bg=print(p,paper);
    double measured=contrast(p.ink(),bg);
    check(measured>=5.5,"low contrast "+Integer.toHexString(argb)+" "+measured);
    check(contrast(p.rule(),bg)>1.4,"missing rules");
    min=Math.min(min,measured);
    checked++;
   }
  }
  System.out.printf(java.util.Locale.ROOT,"PASS %d spine/stock pairs, minimum modelled contrast %.2f, hue, neutral, alpha and read limits%n",checked,min);
 }
}
