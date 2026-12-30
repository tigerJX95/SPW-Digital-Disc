package io.github.tigerjx95.spwcdprobe;

import java.util.Arrays;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Real Skia pixels. The same pose must lose its highlights on release
 * without another pointer movement or a replacement of the artwork. */
public final class CaseLightRasterTest extends CasePackagingTest {
 CaseLightRasterTest(float side)throws Exception{super(side);}
 byte[] render(JewelCaseRenderer r,Pose pose,float lift,boolean drag)throws Exception{
  var canvas=surface.getCanvas();
  canvas.clear(background);
  int saved=canvas.getSaveCount();
  if(lift==0)r.drawOrbit(scope,cover,2*side,side,1,pose,box,side*.5f,album.title(),false,drag);
  else r.drawSpread(scope,cover,disc,layer,layout,1,0,JewelCaseHinge.assemble(pose,lift,0),box,area,
      null,true,0,Style.CD,VinylColor.BLUE,ReelColor.SILVER,album,item,-1,false,false,false,0,11,null,false,drag);
  check(saved==canvas.getSaveCount(),"unbalanced case light");
  try(var snapshot=surface.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(snapshot)){
   var pixels=b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
   check(pixels!=null,"failed to read pixels");
   return pixels;
  }
 }
 int run(Packaging packaging)throws Exception{
  int checks=0;
  try(var stock=new JewelCaseMaterial(packaging,true);var r=new JewelCaseRenderer(stock,true,true)){
   prepare(r);frame(r,2,0);
   for(var pose:new Pose[]{HOME,LATCHED.rotate(.2,2.81),LATCHED.rotate(.15,-1.18)}){
    for(float lift:new float[]{0,.035f,.052f,.42f,.73f,1}){
     byte[] idle=render(r,pose,lift,false),drag=render(r,pose,lift,true),end=render(r,pose,lift,false);
     check(Arrays.equals(idle,end),"stale or baked highlight "+packaging+" "+lift);
     if(packaging==Packaging.GATEFOLD||lift>0&&lift<1)
      check(Arrays.equals(idle,drag),"drag overrode hinge or paper");
     else if(lift==0)check(!Arrays.equals(idle,drag),"missing reflection on rotated closed case");
     checks++;
    }
   }
  }
  return checks;
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int n=0;
  for(int width:new int[]{320,632})try(var t=new CaseLightRasterTest(width)){
   for(var stock:Packaging.values())n+=t.run(stock);
  }
  System.out.println("PASS "+n+" idle/drag/release pixel triplets across packaging, hinge poses, zoom and front/rear views");
 }
}
