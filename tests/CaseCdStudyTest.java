package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.ImageBitmap;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import org.jetbrains.skia.Bitmap;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Real worker pixels and actual case transforms at the RC52 Windows sample size. */
public final class CaseCdStudyTest extends CasePackagingTest {
 private final RootRenderer.Finishes finishes=new RootRenderer.Finishes();
 private static final float[] SWING={.038f,.099f,.28f,.295f,.313f,.331f,.382f,.400f,.451f,.469f,
    .481f,.52f,.62f,1,.62f,.451f,.4f,.382f,.31f,.20f,.04f};

 CaseCdStudyTest()throws Exception{super(630.96f);}
 private static final class Print implements RootRenderer.Disc {
  final GeneratedCdRaster cache;
  final GeneratedCdRaster.Key key;
  int drawn,hidden,resolved;
  Print(GeneratedCdRaster cache,GeneratedCdRaster.Key key){this.cache=cache;this.key=key;}
  public boolean draw(DrawScope s,float x,float y,float d){resolved++;return false;}
  public boolean roundedCd(){return key.round();}
  public boolean drawCoverCd(DrawScope s,float x,float y,float d){
   if(!cache.draw(key,s,x,y,d))return false;
   drawn++;return true;
  }
  public ImageBitmap coverCdHub(){throw new AssertionError("extra fixed hub");}
  public void coveredMount(){hidden++;}
 }
 private static int flag(CaseTrial mode){
  return switch(mode){
   case J->FrameTrace.CD_SQUARE;
   case K->FrameTrace.CD_CLIP;
   case L->FrameTrace.CD_BAKED;
   default->throw new AssertionError();
  };
 }
 private void waitFor(Print p)throws Exception{
  // Offline fixture only. Production never waits for the worker.
  p.cache.prepare(p.key);
  for(int i=0;i<1000&&!p.cache.ready(p.key);i++)Thread.sleep(10);
  check(p.cache.ready(p.key),"cache preparation");
 }
 private int[] pixels(int size){
  try(var snap=surface.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(snap)){
   int[] out=new int[size*size];
   for(int y=0,n=0;y<size;y++)for(int x=0;x<size;x++)out[n++]=b.getColor(x,y);
   return out;
  }
 }
 private int[] sample(CaseTrial mode,Print print,boolean raw,boolean expectedHit)throws Exception{
  int size=print.key.size(),before=print.drawn;
  var c=surface.getCanvas();int depth=c.getSaveCount();float r=size*.5f;
  c.clear(0);
  if(raw)check(print.cache.draw(print.key,scope,r,r,size),"missing source");
  else{
   int outcome=RootRenderer.paintTrialCd(scope,cover,print,ComposeHostBindings::path,1,r,r,r,0,finishes,layer,mode);
   check(outcome==(FrameTrace.DISC|(expectedHit?flag(mode):FrameTrace.CD_FALLBACK)),"route "+mode+" "+outcome);
   check(print.drawn-before==(expectedHit?1:0),"single draw "+mode);
  }
  check(c.getSaveCount()==depth,"print balance");
  return pixels(size);
 }
 private void verifyShape(Print flat,Print round)throws Exception{
  check(flat.key.size()==551&&!flat.key.equals(round.key),"size and mask key");
  waitFor(flat);waitFor(round);
  int n=flat.key.size();
  int[] j=sample(CaseTrial.J,flat,false,true),k=sample(CaseTrial.K,flat,false,true),l=sample(CaseTrial.L,round,false,true);
  check(Arrays.equals(j,sample(CaseTrial.J,flat,true,true)),"J must draw the square bitmap alone");
  check(Arrays.equals(l,sample(CaseTrial.L,round,true,true)),"L must draw the masked bitmap alone");
  int corner=0,inside=0,partial=0,changed=0;
  for(int y=0,i=0;y<n;y++)for(int x=0;x<n;x++,i++){
   double d=Math.hypot(x+.5-.5*n,y+.5-.5*n)/(.5*n);
   if(d>1.02){
    check(j[i]>>>24==255&&k[i]==0&&l[i]==0,"opaque square and transparent corners");
    corner++;
   }
   if(d<.94){check(j[i]==k[i]&&j[i]==l[i],"interior content changed");inside++;}
   if(d>.94&&(l[i]>>>24)>0&&(l[i]>>>24)<255)partial++;
   if(l[i]!=k[i])changed++;
  }
  check(corner>50000&&inside>200000&&partial>200,"mask extent and antialiasing");
  check(changed==0,"K/L should match at native size, got "+changed+" changed pixels");
  check((j[(n/2)*n+n/4]>>>24)==255,"missing cover art");
  sample(CaseTrial.L,flat,false,false);sample(CaseTrial.K,round,false,false);
  System.out.println("PASS 551px J/raw square, K/live, L/raw round, corners="+corner
      +" interior="+inside+" AA="+partial+" K/L changed="+changed+" wrong keys rejected");
 }
 private int[] poses(Packaging pack,CaseTrial mode,Print print)throws Exception{
  int[] result=new int[SWING.length];
  int drawn=print.drawn,hidden=print.hidden,resolved=print.resolved;
  try(var stock=new JewelCaseMaterial(pack,true);var renderer=new JewelCaseRenderer(stock,true,true)){
   renderer.useTrial(mode);prepare(renderer);
   var canvas=surface.getCanvas();int depth=canvas.getSaveCount();
   for(int i=0;i<SWING.length;i++){
    var view=JewelCaseHinge.assemble(JewelCaseOrbit.HOME,SWING[i],0);
    canvas.clear(background);
    renderer.drawSpread(scope,cover,print,layer,layout,1,0,view,box,area,null,false,0,
      Style.CD,VinylColor.BLUE,ReelColor.SILVER,album,item,-1,false,false,false,0,11,null);
    int bits=renderer.trialFlags();
    boolean skip=(bits&FrameTrace.HIDDEN_DISC)!=0;
    check((bits&FrameTrace.TRAY)!=0,"lost tray");
    check((bits&FrameTrace.CD_FLAGS)==(skip?0:flag(mode)),"wrong CD pass "+mode+" at "+i);
    check(((bits&FrameTrace.DISC)==0)==skip,"visibility "+mode);
    check(canvas.getSaveCount()==depth,"unbalanced hinge");
    result[i]=bits&~FrameTrace.CD_FLAGS;
   }
   int hits=print.drawn-drawn,miss=print.hidden-hidden;
   check(hits>0&&miss>0&&hits+miss==SWING.length&&hits==print.resolved-resolved,"one mount outcome per pose");
   int cuts=(int)Arrays.stream(result).filter(x->(x&FrameTrace.SUBTRACTED)!=0).count();
   check(cuts>0,"lost tray difference");
   System.out.println("PASS "+pack+" "+mode+" hinge visits="+hits+" hidden="+miss+" tray cuts="+cuts);
   for(float t:new float[]{.25f,.42f,.78f,1f}){
    canvas.clear(background);
    renderer.draw(scope,cover,print,layer,side,1,0,t,31,Style.CD,VinylColor.BLUE,ReelColor.SILVER,
      album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
    int path=renderer.trialFlags();
    check((path&flag(mode))!=0&&canvas.getSaveCount()==depth,"flat or entry "+mode+" at "+t);
   }
   var loose=JewelCaseDisc.flight(1f);canvas.clear(background);
   renderer.drawSpread(scope,cover,print,layer,layout,1,0,JewelCaseDisc.tray(JewelCaseOrbit.HOME,1f),
      box,area,loose,false,41,Style.CD,VinylColor.BLUE,ReelColor.SILVER,album,item,-1,false,false,false,0,11,null);
   check((renderer.trialFlags()&flag(mode))!=0&&canvas.getSaveCount()==depth,"loose "+mode);
  }
  return result;
 }
 private void run()throws Exception{
  try(var square=new GeneratedCdRaster(System.out::println);var masked=new GeneratedCdRaster(System.out::println)){
   float diameter=JewelCaseRenderer.discDiameter(side);
   var j=new Print(square,GeneratedCdRaster.Key.of(art,null,1,diameter,null));
   var l=new Print(masked,GeneratedCdRaster.Key.of(art,null,1,diameter,null,true));
   verifyShape(j,l);
   for(var pack:Packaging.values()){
    var reference=poses(pack,CaseTrial.J,j);
    check(Arrays.equals(reference,poses(pack,CaseTrial.K,j)),"K changed hinge visibility");
    check(Arrays.equals(reference,poses(pack,CaseTrial.L,l)),"L changed hinge visibility");
   }
   masked.release(art);
   check(!masked.ready(l.key),"round release");
   sample(CaseTrial.L,l,false,false);
   masked.prepare(l.key);masked.prepare(j.key);
   var switched=new Print(masked,j.key);waitFor(switched);
   check(!masked.ready(l.key),"stale round raster");
   sample(CaseTrial.J,switched,false,true);
   System.out.println("PASS released cache, fallback, replacement, entry, flat, loose, reverse and two case types");
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var fixture=new CaseCdStudyTest()){fixture.run();}
 }
}
