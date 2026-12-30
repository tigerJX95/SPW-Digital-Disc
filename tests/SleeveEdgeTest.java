package io.github.tigerjx95.spwcdprobe;

import java.awt.Color;
import java.awt.geom.Ellipse2D;

/** Flat and rolling sleeves must reveal the disc at the visible print, even with trimming off. */
public final class SleeveEdgeTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}

 private static void rear(int side,int width,int amount,float progress,float angle,boolean trimmed)throws Exception{
  int canvas=Math.round(side*DiscExposure.widthFactor(amount));
  var raster=new RootRasterTest.Raster(canvas,side);
  int left=(side-width)/2,right=left+width,mid=side/2;
  float[] center={-1};
  RootRenderer.paint(raster.scope,(float)width/side,raster::source,(s,x,y,d)->{
   center[0]=x;
   raster.graphics.setColor(Color.MAGENTA);
   raster.graphics.fill(new Ellipse2D.Float(x-d*.5f,y-d*.5f,d,d));
   return true;
  },raster::path,progress,amount,false,null,angle,false,DiscSettings.VinylColor.BLACK,trimmed);
  try{
   check(raster.bitmap.getRGB(left+2,2)==Color.RED.getRGB()
      &&raster.bitmap.getRGB(right-3,side-3)==Color.YELLOW.getRGB(),"both sides of original print survive");
   check(raster.bitmap.getRGB(right-1,mid)==Color.WHITE.getRGB(),"sleeve right edge");
   if(left>0)check(raster.bitmap.getRGB(left-1,mid)==0,"no stretch to the left");
   if(amount==0||progress==0){
    check(center[0]==-1&&(right==canvas||raster.bitmap.getRGB(right,mid)==0),"closed cover only");return;
   }
   int first=right;
   while(first<canvas&&raster.bitmap.getRGB(first,mid)==0)first++;
   float travel=side*(amount/100f)*progress;
   float expected=right-(trimmed?.49f:.5f)*side+travel;
   int rimGap=Math.max(0,Math.round(expected-side*.49f-right));
   check(Math.abs(first-right-rimGap)<=1,"gap "+(first-right)+" px, expected "+rimGap
       +" at "+width+"x"+side+" amount="+amount+" progress="+progress);
   check(Math.abs(center[0]-expected)<.01f,"disc and reveal edge move together");
   check(raster.bitmap.getRGB(first,mid)==Color.MAGENTA.getRGB(),"disc supplies the pixels at reveal");
   check(raster.saved.isEmpty()&&raster.graphics.getTransform().isIdentity(),"canvas restored");
  }finally{raster.graphics.dispose();}
 }

 public static void main(String[] args)throws Exception{
  // Measured in the 1568 x 952 recording. RC63 left 55 px empty during travel.
  rear(630,520,100,.45f,0,false);
  rear(630,520,100,1,0,false);
  for(int width:new int[]{60,198,238,240})for(int amount:new int[]{0,25,50,100})
   for(float progress:new float[]{0,.25f,.5f,.9f,1,.5f,.25f,0})
    for(boolean trimmed:new boolean[]{false,true})
     rear(240,width,amount,progress,progress*173,trimmed);
  // A whole front disc must not slide off the left of a very narrow sleeve.
  for(int amount:new int[]{10,50,100})for(float p:new float[]{.025f,.2f,.5f,1}){
   int w=240+amount*240/100;
   var r=new RootRasterTest.Raster(w,240);
   RootRenderer.paint(r.scope,.25f,r::source,(s,x,y,d)->{
    check(x-d*.5f>=-.001f&&x+d*.5f<=w+.001f,"front disc stays whole");
    if(p==1&&amount>=50)check(Math.abs(x-(30+amount*2.4f))<.01f,"front/rear open alignment");
    return true;
   },r::path,p,amount,true,FrontRendererTest.layer(),0);
   r.graphics.dispose();
  }
  System.out.println("PASS sleeve edge: 520x630, 0/25/50/100 travel, reverse, rolling, white trim, square and front disc");
 }
}
