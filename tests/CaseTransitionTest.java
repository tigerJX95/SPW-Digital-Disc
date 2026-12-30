package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.VinylColor;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;

/** Native pixel regression. Optional paired CPU profile, with no timing assertion. */
public class CaseTransitionTest implements AutoCloseable {
 private final CanvasDrawScope scope=new CanvasDrawScope();
 private final MediaItem item=new MediaItem("Track","Band","Album","Band","/music/1.wav","1",2013,"",1,150000,false,true);
 private final JewelCaseBooklet.Album album=JewelCaseBooklet.group(item,List.of(item),true);
 private final JewelCaseMaterial material=new JewelCaseMaterial();
 private final JewelCaseRenderer reference=new JewelCaseRenderer(material,false);
 private final JewelCaseRenderer current=new JewelCaseRenderer(material);
 private final RootRenderer.CoverLayer layer=new RootRenderer.CoverLayer();
 private final DiscImage face=LongFrameProbe.makeDisc();
 private final DiscImage print;
 private final Surface surface;
 private final float side;
 private final VinylColor color;
 private final DiscSurfaceRaster<DiscSettings.VinylDye> cache;
 private boolean vinyl,optimized,flat,opaque=true;
 private float angle;
 private long discNs,marker=-1;
 private int vinylDraws,cdDraws,labelRequests;
 private final RootRenderer.Source cover=new RootRenderer.Source(){
  public boolean opaqueCover(){return opaque;}
  @Override public RootRenderer.FramedArtwork vinylLabel(){labelRequests++;return null;}
  public void draw(DrawScope target,float w,float h)throws Exception{print.drawCover(target,w,h);}
 };
 private final RootRenderer.Disc disc=new RootRenderer.Disc(){
  public boolean draw(DrawScope target,float x,float y,float d)throws Exception{
   if(vinyl)return false;
   long t=System.nanoTime();
   face.drawMounted(target,x,y,d,angle,flat);
   discNs=System.nanoTime()-t;
   cdDraws++;
   return true;
  }
  public boolean drawVinylSurface(DrawScope target,float radius){
   long t=System.nanoTime();
   boolean drawn=optimized?cache.drawMountedVinyl(color,target,radius):cache.draw(color,target,0,0,radius*2);
   discNs=System.nanoTime()-t;
   check(drawn,"expected prepared vinyl surface");
   vinylDraws++;
   return true;
  }
 };
 private CaseTransitionTest(float side,VinylColor color)throws Exception{
  this.side=side;this.color=color;
  surface=Surface.Companion.makeRasterN32Premul((int)Math.ceil(side*2)+3,(int)Math.ceil(side)+3);
  scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(surface.getCanvas()));
  byte[] pixels=new byte[512*512*4];
  for(int i=0;i<pixels.length;i+=4){
   pixels[i]=(byte)(i/4);pixels[i+1]=(byte)(i/2048);pixels[i+2]=120;pixels[i+3]=-1;
  }
  print=DiscImage.fromPixels(pixels,512,512);
  var ready=new CountDownLatch(1);
  cache=DiscSurfaceRaster.vinyl(message->ready.countDown());
  check(!cache.drawMountedVinyl(color,scope,128),"pending cache must fall back");
  cache.prepare(color);
  check(ready.await(15,TimeUnit.SECONDS)&&cache.ready(color,256),"vinyl did not load");
  check(!cache.drawMountedVinyl(color,scope,513),"oversized raster");
  check(!cache.drawMountedVinyl(VinylColor.BLUE,scope,150),"different pigment");
  for(var renderer:List.of(current,reference)){
   renderer.prepareTray(side,Runnable::run);
   renderer.prepareTray(side,Runnable::run);
  }
 }
 // A negative pose denotes travel towards the latch. Both runs use the same
 // angle, translation, page and tray. Clearing and readback are outside timing.
 private long draw(float pose,boolean useNew)throws Exception{
  var canvas=surface.getCanvas();
  canvas.clear(opaque?0xff474748:0);
  int depth=canvas.getSaveCount();
  optimized=useNew;flat=pose==1f;discNs=0;
  var closing=pose<0?JewelCaseOrbit.Closing.at(-pose,side,.8f*side,.47f*side):null;
  var style=!vinyl?DiscSettings.Style.CD:color==VinylColor.BLACK?DiscSettings.Style.BLACK_VINYL:DiscSettings.Style.COLORED_VINYL;
  long t=System.nanoTime();
  (useNew?current:reference).draw(scope,cover,disc,layer,side,1,0,closing==null?pose:closing.progress(),angle,
      style,color,DiscSettings.ReelColor.SILVER,album,item,marker,false,JewelCaseRenderer.SheetControls.BOOKLET,
      true,false,0,11,closing,null,null);
  long elapsed=System.nanoTime()-t;
  check(depth==canvas.getSaveCount(),"unbalanced clip");
  return elapsed;
 }
 private byte[] pixels(){
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   var bytes=bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
   check(bytes!=null,"pixel readback");
   return bytes;
  }
 }
 private void checkPose(float pose)throws Exception{
  draw(pose,false);var before=pixels();
  draw(pose,true);var after=pixels();
  int at=Arrays.mismatch(before,after);
  if(at!=-1)throw new AssertionError("side="+side+" pose="+pose+" vinyl="+vinyl+" angle="+angle+" byte="+at);
 }
 // A difference clip can change Skia's antialias rounding at a molded
 // edge. Only an uncached moving page may use this comparison. Invert
 // the lid projection to keep the printed interior and the tray byte-exact.
 private void checkLivePage(float pose)throws Exception{
  draw(pose,false);var before=pixels();
  draw(pose,true);var after=pixels();
  float p=pose<0?JewelCaseOrbit.Closing.at(-pose,side,.8f*side,.47f*side).progress():pose;
  double depth=.1*Math.sin(Math.PI*p),width=-Math.cos(Math.PI*p);
  int changed=0;
  for(int i=0;i<before.length;i++)if(before[i]!=after[i]){
   int x=i/4%surface.getWidth(),y=i/4/surface.getWidth();
   double dx=JewelCaseRenderer.hinge(p)-(x+.5)/side;
   double u=dx/(width+dx*depth);
   double v=.5+((y+.5)/side-.5)*(1-u*depth);
   double edge=Math.min(Math.min(u,1-u),Math.min(v,1-v));
   boolean onRim=side>=192&&p>=.65f&&edge>=-.02&&edge<=.05;
   if(!onRim||Math.abs((before[i]&255)-(after[i]&255))>2)
    throw new AssertionError("live sheet changed at "+side+" pose="+pose+" x="+x+" y="+y+" edge="+edge);
   changed++;
  }
  check(changed<before.length/1000,"unexpectedly broad edge difference");
 }
 private int compare()throws Exception{
  check(value(current,"lidBand")!=null&&value(current,"caseBand")!=null,"missing highlight");
  // Start inside a turn, before a flat frame has supplied a reusable page.
  checkLivePage(-.11f);
  check(value(current,"bookletLayer")==null,"built a page during the transition");
  int count=1;
  for(boolean useVinyl:new boolean[]{false,true}){
   vinyl=useVinyl;
   for(float p:new float[]{1,.036f,.18f,.369f,.419f,.421f,.5f,.73f,-.06f,-.28f,-.367f,-.446f,-.513f,-.588f,-.636f}){
    angle=count*17.19f;opaque=(count%2)==0;
    checkPose(p);count++;
   }
   // A changed track marker invalidates the page without allowing a rebuild.
   var oldPage=value(current,"bookletLayer");
   check(oldPage!=null,"missing flat track page");
   marker=12345;
   for(float p:new float[]{-.11f,-.164f,-.229f,.649f,.65f,.735f,.83f,.969f}){checkLivePage(p);count++;}
   check(value(current,"bookletLayer")==oldPage,"replaced the page during motion");
   marker=-1;
  }
  check(cdDraws>0&&vinylDraws>0,"disc branches");
  // Compare the same hinge position in both directions. The baseline always
  // resolves the label, even when fully hidden. A translucent insert and a
  // small projected disc must stay on the original path.
  vinyl=true;
  for(boolean solid:new boolean[]{true,false}){
   opaque=solid;
   for(float p:new float[]{-.369f,-.393f,-.403f,-.418f,-.447f,-.458f,-.447f,-.418f,-.403f,-.393f,-.369f}){
    int before=labelRequests;
    angle=(angle+67.9f)%360;
    checkPose(p);
    boolean hidden=solid&&side>=300&&p<=-.447f;
    check(labelRequests-before==(hidden?1:2),"unexpected label draw count at "+side+" / "+p+" / "+solid);
    count++;
   }
  }
  var saved=value(cache,"vinylClip");
  check((saved!=null)==(JewelCaseRenderer.discDiameter(side)>=192),"clip cutoff");
  checkPose(1);
  check(saved==value(cache,"vinylClip"),"rebuilt a clip at fixed size");
  cache.close();
  check(!cache.drawMountedVinyl(color,scope,150),"retired surface");
  return count+1;
 }
 private static float pose(int scene,int step,int n){
  float t=(step+.5f)/n;
  return switch(scene){
   case 0->t;
   case 1->-JewelCaseOrbit.LATCH_POINT*t;
   case 2->-JewelCaseOrbit.LATCH_POINT*(1-t);
   case 4->-.24f*(1-t);
   default->1f;
  };
 }
 private void profile(int rounds)throws Exception{
  for(boolean useVinyl:new boolean[]{false,true}){
   vinyl=useVinyl;marker=-1;
   for(int i=0;i<12;i++){
    angle=11.1f+i*7.993f;
    float p=i==0?1f:pose(i%3,i,12);
    draw(p,false);draw(p,true);
   }
   int[] scenes=vinyl?new int[]{0,1,2,3,4}:new int[]{0,1,2,4};
   for(int rep=0;rep<rounds;rep++)for(int scene:scenes)for(int i=0;i<32;i++){
    marker=scene==4?12345:-1;
    float p=pose(scene,i,32);
    angle=(rep*46.3f+scene*87.456f+i*7.25f+22.3f)%360;
    boolean newFirst=(rep+i+scene)%2==1;
    long a=draw(p,newFirst),aDisc=discNs;
    long b=draw(p,!newFirst),bDisc=discNs;
    System.out.println((vinyl?"vinyl":"cd")+","+side+","+scene+","+rep+","+i+","+
        (newFirst?b:a)+","+(newFirst?a:b)+","+(newFirst?bDisc:aDisc)+","+(newFirst?aDisc:bDisc));
   }
  }
 }
 @Override public void close(){
  current.close();reference.close();material.close();face.close();print.close();surface.close();cache.close();
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  if(args.length>0){
   int rounds=Integer.parseInt(args[0]);
   System.out.println("disc,side,scene,round,step,referenceNs,currentNs,referenceDiscNs,currentDiscNs");
   for(float w:new float[]{470,678.48f,950})try(var t=new CaseTransitionTest(w,VinylColor.PURPLE)){t.profile(rounds);}
   return;
  }
  int checked=0;
  for(float w:new float[]{181,318.25f,480.25f}){
   try(var t=new CaseTransitionTest(w,w==318.25f?VinylColor.BLACK:VinylColor.PURPLE)){checked+=t.compare();}
  }
  System.out.println("PASS case transitions, "+checked+" frame comparisons including live sheet borders and vinyl clip lifetime");
 }
}
