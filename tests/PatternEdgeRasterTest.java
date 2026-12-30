package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.PictureRecorder;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.DiscSurfaceRaster.PatternPass;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Draw the same projected panels twice. The reference always takes the
 * original circular clip. Picture command counts do not measure GPU time. */
public final class PatternEdgeRasterTest extends CasePackagingTest {
 private final LinkedBlockingQueue<String> ready=new LinkedBlockingQueue<>();
 private final DiscSurfaceRaster<VinylPattern.Key> cache=DiscSurfaceRaster.patterns(ready::add,null);
 private VinylPattern.Key key;
 private JewelCaseRenderer renderer;
 private JewelCaseHinge.View view;
 private boolean reference;
 private PatternPass used;
 private int commands,frames,affected,identical,maxDelta;
 private long changed,channelsOnSwing,changedOnSwing;
 private String action="OPEN";
 private int swings,maxSwingDelta,maxSwingChanged;
 private final RootRenderer.Disc printed=new RootRenderer.Disc(){
  public boolean draw(DrawScope scope,float x,float y,float d){return false;}
  public VinylPattern.Key drawVinylStrip(DrawScope scope,float radius,float angle){return draw(scope,radius,angle,true);}
  public VinylPattern.Key drawVinylPattern(DrawScope scope,float radius,float angle){return draw(scope,radius,angle,false);}
  private VinylPattern.Key draw(DrawScope dest,float radius,float angle,boolean clipped){
   used=JewelCaseRenderer.patternPass(renderer,view,clipped,radius,action);
   check(reference?cache.drawVinyl(key,dest,radius,angle,false):used.draw(cache,key,dest,radius,angle),"missed pattern");
   return key;
  }
 };
 PatternEdgeRasterTest(float side)throws Exception{super(side);}
 private void load(VinylPattern.Shape shape)throws Exception{
  var next=new VinylPattern.Key(shape,shape==VinylPattern.Shape.AMBER?VinylColor.AMBER.rgb():0x952038);
  if(next.equals(key))return;
  key=next;cache.prepare(key);
  var line=ready.poll(10,TimeUnit.SECONDS);
  check(line!=null&&line.startsWith("VINYL_PATTERN_READY")&&cache.ready(key,side),"bake "+line);
 }
 private byte[] frame(float angle,float size,boolean baseline,RootRenderer.Source source)throws Exception{
  reference=baseline;used=null;
  var out=surface.getCanvas();
  out.clear(background);
  try(var rec=new PictureRecorder()){
   var canvas=rec.beginRecording(0,0,surface.getWidth(),surface.getHeight(),null);
   int depth=canvas.getSaveCount();
   scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(canvas));
   renderer.drawSpread(scope,source,printed,layer,layout,1,0,view,size,area,null,false,angle,
       Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,album,item,-1,false,false,false,0,11,null);
   check(depth==canvas.getSaveCount(),"clip leaked");
   try(var pic=rec.finishRecordingAsPicture()){
    commands=pic.getApproximateOpCount();pic.playback(out,null);
   }
  }finally{scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(out));}
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   return bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
  }
 }
 private void compare(Pose pose,float lift,float angle,float size,RootRenderer.Source source)throws Exception{
  view=JewelCaseHinge.assemble(pose,lift,0);
  byte[] before=frame(angle,size,true,source);
  int old=commands;
  String stage=renderer.trayPass();
  byte[] after=frame(angle,size,false,source);
  String context=key+" "+side+" "+angle+" "+lift+" "+stage+" "+used;
  frames++;
  check(stage.equals(renderer.trayPass()),"different culling "+context);
  boolean strip=renderer.direct3D&&renderer.packaging==Packaging.JEWEL&&"EDGE".equals(stage)&&view.swinging();
  boolean swing=renderer.direct3D&&renderer.packaging==Packaging.JEWEL&&"FACE".equals(stage)&&view.swinging()
      &&("OPEN".equals(action)||"CLOSE".equals(action));
  check(strip==(used==PatternPass.STRIP)&&swing==(used==PatternPass.SWING),"route "+action+" "+context);
  if(swing){
   swings++;channelsOnSwing+=before.length;
   check(JewelCaseRenderer.patternPass(renderer,view,false,95.9f,action)==PatternPass.FULL,"small face");
   check(JewelCaseRenderer.patternPass(renderer,view,false,96,action)==PatternPass.SWING,"large face");
  }
  boolean same=Arrays.equals(before,after);
  if(same)identical++;
  if(!strip&&!swing){
   check(same&&commands==old,"unrelated path "+context);return;
  }
  if(strip)affected++;
  check(commands==old-3,"expected save, guard, restore to disappear "+context+" "+commands+"/"+old);
  // The Skia raster backend rounds differently at the beginning of a
  // filtered span. Bound the extent as well as the maximum channel delta.
  if(!same){
   int diff=0,peak=0;
   for(int i=0;i<before.length;i++)if(before[i]!=after[i]){
    diff++;
    peak=Math.max(peak,Math.abs((before[i]&255)-(after[i]&255)));
   }
   if(swing){
    maxSwingDelta=Math.max(peak,maxSwingDelta);changedOnSwing+=diff;maxSwingChanged=Math.max(maxSwingChanged,diff);
    check(diff<=before.length/2000&&peak<=12,"face changed "+context+" bytes="+diff+" peak="+peak);
    return;
   }
   maxDelta=Math.max(peak,maxDelta);changed+=diff;
   check(diff<=before.length/2000&&peak<=10,"unexpected visual difference "+context+" bytes="+diff+" peak="+peak);
  }
 }
 private void run(Packaging kind,boolean d3d)throws Exception{
  try(var material=new JewelCaseMaterial(kind,d3d);var r=new JewelCaseRenderer(material,true,d3d)){
   renderer=r;action="OPEN";prepare(r);
   var pose=JewelCaseHinge.assemble(HOME,.31f,0);
   check(JewelCaseRenderer.patternPass(r,null,true,300,action)==PatternPass.PLANAR,"flat");
   check(JewelCaseRenderer.patternPass(r,pose,true,95.9f,action)==PatternPass.FULL,"small");
   check(JewelCaseRenderer.patternPass(r,pose,false,300,action)==PatternPass.FULL,"no mounted tray");
   check(JewelCaseRenderer.patternPass(r,JewelCaseHinge.assemble(HOME,1,0),true,300,action)==PatternPass.FULL,"fully open");
   check(JewelCaseRenderer.patternPass(r,pose,true,96,action)==(kind==Packaging.JEWEL&&d3d?PatternPass.STRIP:PatternPass.FULL),"threshold");
   if(kind==Packaging.JEWEL&&d3d){
    for(var shape:VinylPattern.Shape.values()){
     load(shape);
     int start=affected,initial=swings;action="OPEN";
     for(float t:new float[]{.21f,.294f,.297f,.300f,.312f,.315f,.317f,.35f,.45f,.35f,.315f,.294f,.21f})
      compare(HOME,t,74.2f,side*.94f,cover);
     check(affected>start,"missed "+shape);
     for(float t:new float[]{.30f,.33f,.37f,.42f})
      compare(HOME,t,216,side*.51f,cover);
     for(float t:new float[]{.376f,.395f,.53f,.78f,.9999f,1f})compare(HOME,t,0,side*.94f,cover);
     check(swings>initial,"opening face "+shape);initial=swings;
     action="CLOSE";
     for(float t:new float[]{1,.9999f,.77f,.5f,.395f,.375f,.314f})compare(HOME,t,123,side*.94f,cover);
     check(swings>initial,"closing face "+shape);
     action="OPEN";
     compare(HOME,.457f,123,side*.94f,cover);
    }
    for(String other:new String[]{null,"ENTER","EXIT","TAKE","FIT","RESTORE","RETURN"}){
     action=other;compare(HOME,.58f,35,side*.9f,cover);
    }
    action="OPEN";
    for(float t:new float[]{.19f,.30f,.32f,.46f,1,.32f,.19f})
     compare(HOME.rotate(.13,-.08),t,0,side*.72f,cover);
    compare(HOME,.312f,26,side*.9f,(target,w,h)->art.drawCover(target,w,h));
    for(double yaw:new double[]{-.92,-.37,.34,.94})for(float lift:new float[]{.52f,.91f,1f})
     compare(HOME.rotate(.18,yaw),lift,26,side*.72f,(target,w,h)->art.drawCover(target,w,h));
   }else{
    load(VinylPattern.Shape.INK);
    for(float t:new float[]{.21f,.30f,.32f,.37f,.48f,1,.31f})compare(HOME,t,36,side*.88f,cover);
   }
  }
 }
 @Override public void close(){cache.close();super.close();}
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(float side:new float[]{397.125f,630.96f})try(var test=new PatternEdgeRasterTest(side)){
   for(var kind:Packaging.values())for(boolean d3d:new boolean[]{true,false})test.run(kind,d3d);
   System.out.println("PASS pattern edge side="+side+" frames="+test.frames+" strips="+test.affected+
       " identical="+test.identical+" differingChannels="+test.changed+" peak="+test.maxDelta+
       " swings="+test.swings+" faceDiffering="+test.changedOnSwing+"/"+test.channelsOnSwing+
       " maxFaceChanged="+test.maxSwingChanged+" facePeak="+test.maxSwingDelta);
  }
 }
}
