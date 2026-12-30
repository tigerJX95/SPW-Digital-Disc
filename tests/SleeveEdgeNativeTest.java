package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;

import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Pixel checks on a CPU Skia surface. Exercise the real cover, disc, layer and reflection paths. */
public final class SleeveEdgeNativeTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}

 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var scope=new CanvasDrawScope();
  var plan=new SelfDrawLayout(0,0,630,1260,710,true);
  var layer=new FlatArtworkLayer();
  var sleeve=new RootRenderer.CoverLayer();
  var mirror=new ReflectionRenderer();
  byte[] bgra=new byte[520*630*4];
  for(int i=0;i<bgra.length;i+=4){bgra[i+1]=(byte)183;bgra[i+2]=(byte)79;bgra[i+3]=(byte)255;}
  int frames=0;
  try(var cover=DiscImage.fromPixels(bgra,520,630);var local=DiscClipTest.disc(600,600,false);
      var target=Surface.Companion.makeRasterN32Premul(1260,710);var out=new Bitmap()){
   check(out.allocN32Pixels(1260,710,false),"readback buffer");
   var nativeCanvas=target.getCanvas();
   var canvas=SkiaBackedCanvas_skikoKt.asComposeCanvas(nativeCanvas);
   var params=scope.getDrawParams();
   params.setCanvas(canvas);
   params.getClass().getMethod("setSize-uvyYCjk",long.class).invoke(params,RootRenderer.pack(1260,710));
   for(var motion:new DiscMotionStyle[]{DiscMotionStyle.CLASSIC,DiscMotionStyle.ROLLING})
    for(boolean custom:new boolean[]{true,false})
     for(String backend:new String[]{"DIRECT3D","OPENGL"}){
      layer.select(backend);
      RootRenderer.Disc disc=(s,x,y,d)->{if(custom)local.draw(s,x,y,d);return custom;};
      for(float p:new float[]{0,.12f,.45f,.8f,.99f,1,.8f,.45f,.12f,0}){
       nativeCanvas.clear(0);
       int depth=nativeCanvas.getSaveCount();
       ReflectionRenderer.Content paint=()->RootRenderer.paint(scope,cover.aspect(),cover::drawCover,
         disc,ComposeHostBindings::path,p,100,false,null,motion.roll(p,100),Style.CD,
         VinylColor.BLACK,false,ReelColor.DEFAULT,sleeve,14);
       boolean isolated=layer.begin(canvas,motion,100,plan,false);
       try{paint.draw();}finally{if(isolated)canvas.restore();}
       mirror.draw(scope,630,1260,76,4,paint);
       check(depth==nativeCanvas.getSaveCount()&&target.readPixels(out,0,0),"balanced canvas and readback");
       String where=motion+" "+backend+" custom="+custom+" p="+p;
       check(out.getColor(54,315)==0&&out.getColor(55,315)==0xff4fb700
          &&out.getColor(574,315)==0xff4fb700,"full width of portrait "+where);
       if(p==0){
        check(out.getColor(575,315)==0&&out.getColor(585,665)==0,"no disc residue "+where);
       }else if(p==1){
        // Only the square sleeve's normal 1% radial clearance may remain.
        check((out.getColor(584,315)>>>24)>0,"disc end position "+where);
       }else{
        // Test away from the spindle hole, and away from the arc at nearly full travel.
        int row=p>.9f?315:380;
        for(int x=575;x<=590;x++)
         check((out.getColor(x,row)>>>24)>0,"transparent strip at "+x+" "+where);
        if(p==.45f)check((out.getColor(585,665)>>>24)>0,"reflected disc still starts too far right "+where);
       }
       frames++;
      }
     }
  }
  System.out.println("PASS "+frames+" Skia CPU portrait frames with both layer routes, local/generated discs, rolling, return and mirrors");
 }
}
