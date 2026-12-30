package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.Arrays;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Optional CPU raster comparison. Preload the same artwork, vary only
 * the timing of the static tray preparation. No window or compositor.
 * Waiting for a completed job is for this conditional measurement only. */
public final class PickupBackingProbe {
 static byte[] bytes(VinylPatternRasterTest f){
  try(var image=f.surface.makeImageSnapshot();var bmp=org.jetbrains.skia.Bitmap.Companion.makeFromImage(image)){
   return bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
  }
 }
 static void ready(JewelCaseRenderer r)throws Exception{
  var layer=value(r,"transfer");check(layer!=null,"missing transfer");
  var task=(CompletableFuture<?>)value(value(layer,"job"),"result");
  check(task.get(10,TimeUnit.SECONDS)!=null,"null layer");
 }
 static void run(int side,int steps)throws Exception{
  var cache=new CoverSnapshots();
  try(var h=CaseArtworkReuseTest.painter(side,side,255);var t=new VinylPatternRasterTest(678.48f);
       var m=new JewelCaseMaterial(Packaging.GATEFOLD);var a=new JewelCaseRenderer(m);var b=new JewelCaseRenderer(m)){
   var cp=HostCoverBridge.capture(h,cache,"record");
   try(var art=cp.image()){
    System.err.println("input="+side+" host="+cp.hostWidth()+"x"+cp.hostHeight()+" bytes="+art.coverBytes());
    var source=new RootRenderer.Source(){
     public boolean opaqueCover(){return true;}
     public void draw(androidx.compose.ui.graphics.drawscope.DrawScope target,float w,float h)throws Exception{art.drawCover(target,w,h);}
    };
    t.prepare(a);t.prepare(b);t.slider(20);t.load(VinylPattern.Shape.MARBLE,0x25b5d6);
    var disc=t.generated;
    var open=JewelCaseHinge.assemble(LATCHED,.81f,0);
    var tray=JewelCaseDisc.tray(LATCHED,.26f);
    var lift=JewelCaseDisc.flight(.26f);
    t.timedSpread(a,open,null,0,true);t.timedSpread(b,open,null,0,true);
    int max=0;
    for(int i=-10;i<steps;i++){
     long[] ns=new long[4];byte[] left=null,right=null;
     for(int which=0;which<2;which++){
      int j=(i+which)&1;
      boolean early=j==1;
      var r=early?b:a;r.clearTransfer();
      float angle=(i+15)*.462f;
      t.surface.getCanvas().clear(t.background);
      long x=System.nanoTime();
      r.drawSpread(t.scope,source,disc,t.layer,t.layout,1,0,open,t.box,t.area,null,false,angle,Style.COLORED_VINYL,VinylColor.BLUE,ReelColor.DEFAULT,t.album,t.item,-1,false,false,false,0,11,null,early);
      long y=System.nanoTime();ns[j]=y-x;
      check(!r.transferDrawn()&&r.preparedEarly()==early,"premature drawing");
      if(i%10==0){byte[] pix=bytes(t);if(which==0)left=pix;else check(Arrays.equals(left,pix),"mounted changed");}
      if(early)ready(r); // Only the harness waits, outside the timed draw.
      t.surface.getCanvas().clear(t.background);
      x=System.nanoTime();
      r.drawSpread(t.scope,source,disc,t.layer,t.layout,1,0,tray,t.box,t.area,lift,false,angle+1,Style.COLORED_VINYL,VinylColor.BLUE,ReelColor.DEFAULT,t.album,t.item,-1,false,false,false,0,11,null,false);
      ns[2+j]=System.nanoTime()-x;
      check(r.transferDrawn()==early,"cache path");
      if(!early)ready(r);
      if(i%10==0){byte[] pix=bytes(t);if(which==0)right=pix;else for(int k=0;k<pix.length;k++)max=Math.max(max,Math.abs((pix[k]&255)-(right[k]&255)));}
      r.clearTransfer();
     }
     if(i>=0)System.out.println(side+","+i+","+ns[0]+","+ns[1]+","+ns[2]+","+ns[3]);
    }
    check(max<=2,"pixel drift "+max);
    System.err.println("PASS "+side+" peak="+max);
   }
  }finally{cache.clear();}
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int steps=Integer.parseInt(args[0]);
  if(steps<10||steps>200)throw new IllegalArgumentException("Use 10 to 200 pairs");
  System.out.println("input_side,pair,opening_late_ns,opening_early_ns,lift_late_ns,lift_early_ns");
  run(1024,steps);
  run(4000,steps);
 }
}
