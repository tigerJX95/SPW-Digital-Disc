package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import org.jetbrains.skia.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest.Scene.*;

/** Both paths run with identical clear material, shader rows and album.
 * Replay recorded pictures after closing the rim to check shader lifetime. */
public class ClearRimTest {
 static Picture render(VinylPatternRasterTest t,JewelCaseRenderer r,VinylPatternRasterTest.Scene scene,float progress)throws Exception{
  var original=t.scope.getDrawContext().getCanvas();
  try(var rec=new PictureRecorder()){
   try{
    t.scope.getDrawParams().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(
        rec.beginRecording(0,0,t.surface.getWidth(),t.surface.getHeight(),null)));
    t.timed(r,scene,progress,24,true);
    return rec.finishRecordingAsPicture();
   }finally{t.scope.getDrawParams().setCanvas(original);}
  }
 }
 static byte[] replay(VinylPatternRasterTest t,Picture p){
  var c=t.surface.getCanvas();
  c.clear(t.background);int n=c.getSaveCount();
  p.playback(c,null);check(n==c.getSaveCount(),"canvas balance");
  return PickupBackingProbe.bytes(t);
 }
 static void edges()throws Exception{
  int samples=0;
  for(int n:new int[]{320,480,672,896,1152,1536})for(boolean page:new boolean[]{false,true}){
   try(var s=Surface.Companion.makeRasterN32Premul(n,n);var pen=new Paint();var rim=ClearRim.make(page)){
    check(rim!=null,"missing rim material");pen.setAntiAlias(true);
    var c=s.getCanvas();c.scale(n,n);c.clear(0);
    check(!rim.draw(c,pen,200,1)&&!rim.draw(c,pen,1800,1),"size fallback");
    check(rim.draw(c,pen,n,1),"corner and edge mesh");
    try(var img=s.makeImageSnapshot();var a=Bitmap.Companion.makeFromImage(img)){
     c.clear(0);
     if(page)ClearRim.page(c,pen,1);else ClearRim.front(c,pen,JewelCaseOrbit.INSERT,0x57283136);
     try(var ref=s.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(ref)){
      byte[] x=a.readPixels(a.getImageInfo(),a.getRowBytes(),0,0);
      byte[] y=b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
      long alpha=0,error=0;
      for(int i=3;i<x.length;i+=4){
       alpha+=y[i]&255;error+=Math.abs((x[i]&255)-(y[i]&255));
      }
      System.out.println("edge n="+n+" page="+page+" alpha="+alpha+" delta="+error);
      check(alpha>n*500L&&error<alpha*.05,"rim coverage "+n);
      int border=(int)Math.ceil(n*.032);
      for(int j=border;j<n-border;j++){
       for(int k=border;k<n-border;k++)check(x[(j*n+k)*4+3]==0,"clear center");
      }
      samples++;
     }
    }
    rim.close();check(!rim.draw(c,pen,n,1),"released fallback");
   }
  }
  System.out.println("PASS "+samples+" border masks, alpha coverage, center and fallback");
 }
 static void scenes(float size)throws Exception{
  int n=0,changed=0,reduction=0;
  double worst=0;
  for(var kind:DiscSettings.Packaging.values())try(var live=new JewelCaseMaterial(kind,true);var ref=new JewelCaseMaterial(kind,true);
      var t=new VinylPatternRasterTest(size);var a=new JewelCaseRenderer(ref,true,true);var b=new JewelCaseRenderer(live,true,true)){
   if(kind==JEWEL){ref.lid.pageRim.close();ref.lid.frontRim.close();}
   check(!a.rimReady(),"released rim must use vectors");
   check(b.rimReady()==(kind==JEWEL),"material isolation");
   t.prepare(a);t.prepare(b);t.load(VinylPattern.Shape.INK,0xf4a8cb);
   for(var scene:new VinylPatternRasterTest.Scene[]{OPEN,ORBIT,HINGE}){
    for(float p:new float[]{.024f,.084f,.19f,.267f,.308f,.328f,.341f,.42f,.48f,.52f,.61f,.64f,.65f,.81f,1f}){
     try(var old=render(t,a,scene,p);var next=render(t,b,scene,p)){
      byte[] x=replay(t,old),y=replay(t,next);
      n++;
      check(!a.rimDrawn(),"fallback still using mesh");
      if(!b.rimDrawn())check(Arrays.equals(x,y),"unrelated draw changed "+kind+" "+scene+" "+p);
      else{
       check(kind==JEWEL,"paper must stay vector");
       int delta=old.getApproximateOpCount()-next.getApproximateOpCount();
       check(delta>0,"no operation savings "+scene+" "+p);
       long sum=0,count=0;
       for(int i=0;i<x.length;i++){
        int diff=Math.abs((x[i]&255)-(y[i]&255));
        sum+=diff;if(diff!=0)count++;
       }
       double mean=(double)sum/x.length;
       System.out.printf("%s %.3f ops=%d delta=%d changed=%.3f mean=%.4f%n",scene,p,old.getApproximateOpCount(),delta,(double)count/x.length,mean);
       check(count>0&&count<x.length*.08&&mean<1.5,"projected edge bound");
       worst=Math.max(worst,mean);changed++;reduction+=delta;
      }
     }
    }
   }
   if(kind==JEWEL){
    try(var pic=render(t,b,OPEN,.31f)){
     var first=replay(t,pic);
     live.lid.pageRim.close();
     check(Arrays.equals(first,replay(t,pic)),"deferred picture lost its shader");
    }
   }
  }
  check(changed>10,"missing clear poses");
  System.out.println("PASS "+n+" paired frames, "+changed+" optimized, "+reduction+" fewer ops, max mean channel delta "+worst);
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  edges();scenes(args.length==0?420:Float.parseFloat(args[0]));
 }
}
