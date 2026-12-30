package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.DirectContext;
import org.jetbrains.skia.ImageInfo;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Real Skiko surface, renderer, cover pixels, transition and Compose print.
 * The host page positions and clock are synthetic. No claim of Windows presentation. */
public final class ClosedCoverRasterTest extends CasePackagingTest {
 private static final boolean LARGE=Boolean.getBoolean("test.large");
 private static final int W=LARGE?1644:512,H=LARGE?1024:400;
 private final ArrayList<String> events=new ArrayList<>();
 private final HandoffPrintTest.Counted graphics=new HandoffPrintTest.Counted();
 private final HandoffPrint print=new HandoffPrint(graphics,events::add);
 private final ReflectionRenderer reflection=new ReflectionRenderer();
 private final ClosedCoverPass trial=new ClosedCoverPass(events::add);
 private final Bitmap pixels=new Bitmap();
 // An independent layer simulates a host that records the whole sibling
 // Canvas and can replay it without invoking any child draw callback.
 private final HandoffPrint outer=Boolean.getBoolean("test.parentLayer")
     ?new HandoffPrint(new androidx.compose.ui.graphics.SkiaGraphicsContext(),events::add):null;
 private int replays;
 private final Surface target;
 private final boolean baseline;
 private final DiscImage other;
 private DiscImage image;
 private int left,right,frames,closed,opening,returning,mirrors,takes,completed;
 private int layers,bypasses,records,hits;
 private final DiscTransition motion=new DiscTransition();
 ClosedCoverRasterTest(DirectContext gl,boolean baseline)throws Exception{
  super(LARGE?630.96f:216);
  this.baseline=baseline;
  target=gl==null?Surface.Companion.makeRasterN32Premul(W,H):
     Surface.Companion.makeRenderTarget(gl,false,ImageInfo.Companion.makeN32Premul(W,H));
  scope.getDrawParams().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(target.getCanvas()));
  check(pixels.allocN32Pixels(W,H,false),"readback allocation");
  var alt=new BufferedImage(320,320,BufferedImage.TYPE_INT_ARGB_PRE);
  for(int y=0;y<320;y++)for(int x=0;x<320;x++)alt.setRGB(x,y,x<160?0xff46c158:0xffae2b82);
  other=DiscImage.fromPixels(DiscArtwork.pixels(alt),320,320);
  motion.setStyle(DiscMotionStyle.JEWEL_CASE);
 }
 private void read(){
  check(target.readPixels(pixels,0,0),"surface readback");
 }
 private static void near(int actual,int expected,int tol,String what){
  for(int s=0;s<24;s+=8)if(Math.abs(((actual>>>s)&255)-((expected>>>s)&255))>tol)
   throw new AssertionError(what+" expected="+Integer.toHexString(expected)+" got="+Integer.toHexString(actual));
 }
 private void mirror(int x,int y,int src,float opacity){
  int expected=0;
  for(int i=0;i<24;i+=8)expected|=Math.round(((background>>>i)&255)*(1-opacity)+((src>>>i)&255)*opacity)<<i;
  near(pixels.getColor(x,y),expected,3,"mirror absent, wrong source or double composition");
 }
 private void draw(JewelCaseRenderer renderer,boolean leaving)throws Exception{
  var pose=motion.pose();
  float p=pose.exposed(),shrink=DiscTransition.coverReturnFraction(pose.scale());
  float scale=1-(LARGE?1f-464f/side:.32f)*shrink;
  float cx=LARGE?822-412*shrink:256-126*shrink,cy=LARGE?460+14*shrink:145+6*shrink;
  var cv=target.getCanvas();
  boolean flat=ClosedCoverPass.eligible(true,false,false,true,0,p);
  ClosedCoverPass pass=flat&&!baseline&&trial.active()?trial:null;
  var band=ReflectionRenderer.returning(side,side,48,4,leaving?shrink:0);
  int depth=cv.getSaveCount();
  cv.clear(background);
  PrintCommands frame=scope->{
    var canvas=scope.getDrawContext().getCanvas();
    var recording=SkiaBackedCanvas_skikoKt.getNativeCanvas(canvas);
    int saved=recording.getSaveCount();
    if(pass!=null)pass.begin(false);
    if(!flat)print.retire();
    RootRenderer.Source source=new RootRenderer.Source(){
     public boolean opaqueCover(){return true;}
     public void draw(androidx.compose.ui.graphics.drawscope.DrawScope dst,float w,float h)throws Exception{
      PrintCommands draw=s->image.drawCover(s,w,h);
      if(pass!=null){pass.paint(print,dst,image,null,w,h,draw);return;}
      if(!flat||!print.paint(dst,image,null,Math.round(w),Math.round(h),draw))draw.draw(dst);
     }
    };
    canvas.save();
    try{
     canvas.translate(cx,cy);canvas.scale(scale,scale);canvas.translate(-side,-side*.5f);
     if(pass==null)renderer.draw(scope,source,disc,layer,side,1,12/scale,p,0,Style.CD,VinylColor.BLUE,ReelColor.SILVER,
         album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
     else renderer.draw(scope,source,disc,layer,side,1,12/scale,p,0,Style.CD,VinylColor.BLUE,ReelColor.SILVER,
         album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null,null,null,pass);
     check(recording.getSaveCount()==saved+1,"front leaked into mirror");
     if(p<.14f){
      var fade=new ReflectionRenderer.Band(band.edge(),band.gap(),band.height(),band.opacity()*(1-p/.14f));
      reflection.draw(scope,2*side,fade,side*1.5f+4,side*.5f-3,()->{
       canvas.save();
       try{
        canvas.translate(side*.5f,0);
        RootRenderer.paintCaseCover(scope,source,ComposeHostBindings::path,side,1,layer,12/scale);
        if(pass!=null)pass.mirrored();
       }finally{canvas.restore();}
      });
     }
    }finally{canvas.restore();}
    check(recording.getSaveCount()==saved,"unbalanced pass");
  };
  if(outer==null)frame.draw(scope);
  else{
   var key=new Object();
   check(outer.paint(scope,key,null,W,H,frame),"outer recording failed "+events);
   if(flat){
    read();near(pixels.getColor(Math.round(cx)-23,Math.round(cy)),left,1,"first presentation");
    cv.clear(background);
    check(outer.paint(scope,key,null,W,H,unused->{throw new AssertionError("parent rerecorded");}),"parent replay");
    replays++;
   }
  }
  check(cv.getSaveCount()==depth,"outer layer unbalanced");
  read();frames++;
  if(!flat){
   if(p<.0001f)check(pixels.getColor(Math.round(cx)-20,Math.round(cy))!=background,"missing hinge start");
   return;
  }
  if(pass!=null){
   pass.finish(motion.phase(),leaving?2:0,image,image,"OWNED",false,true,leaving,leaving&&shrink==1f);
   String last=events.get(events.size()-1);
   boolean a=ClosedCoverPass.BUILD==ClosedCoverPass.Policy.ISOLATE;
   check(last.startsWith("CASE_COVER")&&last.contains("layer="+a+" "),"isolation "+last);
   check(a?(last.contains(" main=RECORD ")||last.contains(" main=HIT ")):last.contains(" main=BYPASS "),"main path "+last);
   check(last.contains(" mirror=HIT ")||(!a&&last.contains(" mirror=RECORD ")),"mirror path "+last);
   if(last.contains("layer=true"))layers++;
   if(last.contains("main=BYPASS"))bypasses++;
   if(last.contains("=RECORD "))records++;else hits++;
  }
  int x=Math.round(cx),y=Math.round(cy);
  near(pixels.getColor(x-23,y),left,1,"left sleeve");
  near(pixels.getColor(x+23,y),right,1,"right sleeve");
  near(pixels.getColor(x-Math.round(scale*side*.5f)+1,y-Math.round(scale*side*.5f)+1),background,1,"round corner");
  int my=Math.round(cy+scale*(band.top()-side*.5f+10));
  float alpha=band.opacity()*(1-((my+.5f-cy)/scale+side*.5f-band.top())/band.height());
  mirror(x-23,my,left,alpha);mirror(x+23,my,right,alpha);
  near(pixels.getColor(x,my+Math.round(scale*band.height())),background,1,"mirror overflow");
  mirrors++;closed++;
  if(leaving)returning++;else opening++;
 }
 private void cycle(JewelCaseRenderer renderer,Packaging box,int i,boolean direct)throws Exception{
  trial.reset(i+1,box);trial.select(direct?"DIRECT3D":"OPENGL");events.clear();
  boolean alt=(i&1)==1;
  image=alt?other:art;left=alt?0xff46c158:0xffdb7545;right=alt?0xffae2b82:0xff37578a;
  long now=1_000_000_000L+i*3_000_000_000L,step=16_666_667L;
  boolean reverse=i%5==2||i%5==4;
  motion.enter();trial.owner(true,image);
  for(int n=0;n<(alt?2:4);n++){draw(renderer,false);now+=step;}
  motion.ready(now);draw(renderer,false);
  int n=0;
  while(motion.phase()!=DiscTransition.Phase.OPEN){
   now+=step;motion.tickEntryFrame(now,true,now);draw(renderer,false);
   if(reverse&&motion.pose().exposed()>=(i%5==2?.19f:.64f))break;
   check(++n<120,"opening stalled");
  }
  if(reverse)check(motion.phase()==DiscTransition.Phase.OPENING,"missing reversal");
  int before=completed;motion.close(now,()->completed++,true,true);
  n=0;
  while(!motion.finished()){
   now+=step;motion.tickRollingReturnFrame(now,true,true,false,now);
   draw(renderer,true);check(++n<140,"closing stalled");
  }
  for(int k=0;k<5;k++)draw(renderer,true);
  check(completed==before+1,"navigation count");
  trial.release(2);trial.nativeDrawn();print.retire();
  check(graphics.live==0&&events.stream().noneMatch(v->v.contains("FALLBACK")),"print release or fallback");
  takes++;
 }
 private void checkFailure(JewelCaseRenderer renderer)throws Exception{
  trial.select("OPENGL");trial.begin(false);
  int depth=target.getCanvas().getSaveCount();
  boolean threw=false;
  try{
   renderer.draw(scope,(s,w,h)->{throw new IllegalArgumentException("injected");},disc,layer,side,1,12,0,0,
       Style.CD,VinylColor.BLUE,ReelColor.SILVER,album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
       false,false,0,11,null,null,null,null,null,trial);
  }catch(IllegalArgumentException expected){threw="injected".equals(expected.getMessage());}
  check(threw&&target.getCanvas().getSaveCount()==depth,"throw leaked layer");
 }
 private void sequence(Packaging box,int count,boolean direct)throws Exception{
  try(var mat=new JewelCaseMaterial(box);var renderer=new JewelCaseRenderer(mat,true,direct)){
   prepare(renderer);
   for(int i=0;i<count;i++)cycle(renderer,box,i,direct);
   check(takes==count&&completed==count&&closed==mirrors&&opening>=count*3&&returning>=count*6,"incomplete cycles");
   if(outer!=null)check(replays==closed,"missing playback");
   if(!baseline&&!direct){
    check(records==2*count&&hits==closed-records,"lost record/hit "+records+" / "+hits);
    check(layers+bypasses==closed&&layers*bypasses==0,"combined or missing treatment");
    checkFailure(renderer);
   }
   System.out.println("PASS "+(baseline?"RC38":ClosedCoverPass.BUILD)+" "+box+" route="+(direct?"DIRECT3D (simulated)":"OPENGL")+
    " cycles="+count+" reversals="+(count/5*2)+" frames="+frames+" flat="+closed+" mirrors="+mirrors+
    " side="+side+" parentReplays="+replays+" opening="+opening+" return="+returning+" isolated="+layers+" bypass="+bypasses+" records="+records+" hits="+hits);
  }
 }
 @Override public void close(){
  if(outer!=null)outer.onForgotten();
  print.onForgotten();other.close();pixels.close();target.close();super.close();
 }
 private static void execute(DirectContext gl)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  boolean baseline=Boolean.getBoolean("test.rc38");
  for(var box:Packaging.values()){
   try(var test=new ClosedCoverRasterTest(gl,baseline)){test.sequence(box,LARGE?5:10,false);}
   if(gl==null)try(var test=new ClosedCoverRasterTest(null,baseline)){test.sequence(box,5,true);}
  }
 }
 public static void runGL(DirectContext gl)throws Exception{execute(gl);}
 public static void main(String...args)throws Exception{execute(null);}
}
