package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.CanvasKt;
import androidx.compose.runtime.*;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.graphics.*;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import androidx.compose.ui.graphics.layer.GraphicsLayer;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import java.util.ArrayList;
import javax.swing.SwingUtilities;
import kotlin.Unit;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Compare the real closed front and its reflection to direct RC28 drawing.
 * Also exercise the composition owner, replacement, record failure and release. */
@SuppressWarnings("deprecation")
public final class HandoffPrintTest extends CasePackagingTest {
 static final class Counted implements GraphicsContext {
  final SkiaGraphicsContext host=new SkiaGraphicsContext();
  int live,created;
  public GraphicsLayer createGraphicsLayer(){
   check(live==0,"only one live sleeve per owner");live++;created++;return host.createGraphicsLayer();
  }
  public void releaseGraphicsLayer(GraphicsLayer node){
   check(--live==0,"layer released twice");host.releaseGraphicsLayer(node);
  }
 }
 final Counted graphics=new Counted();
 final ArrayList<String> log=new ArrayList<>();
 final HandoffPrint print=new HandoffPrint(graphics,log::add);
 final ReflectionRenderer reflection=new ReflectionRenderer();
 final MutableState<Integer> step=SnapshotStateKt.mutableStateOf(0,SnapshotStateKt.structuralEqualityPolicy());
 final MutableState<Boolean> visible=SnapshotStateKt.mutableStateOf(true,SnapshotStateKt.structuralEqualityPolicy());
 HandoffPrint owner;
 int records,frames;
 HandoffPrintTest()throws Exception{super(320);}
 private byte[] draw(Surface target,JewelCaseRenderer renderer,boolean cache,int tick)throws Exception{
  var cv=target.getCanvas();int depth=cv.getSaveCount();
  var canvas=SkiaBackedCanvas_skikoKt.asComposeCanvas(cv);
  scope.getDrawParams().setCanvas(canvas);
  RootRenderer.Source src=(s,w,h)->{
   if(!cache)art.drawCover(s,w,h);
   else check(print.paint(s,art,null,Math.round(w),Math.round(h),dest->{
    records++;art.drawCover(dest,w,h);
   }),"recording failed "+log);
  };
  float shrink=tick/15f,scale=1-.32f*shrink;
  int x=Math.round(410-205*shrink),y=200;
  cv.clear(background);canvas.save();
  try{
   canvas.translate(x,y);canvas.scale(scale,scale);canvas.translate(-side,-side*.5f);
   renderer.draw(scope,src,disc,layer,side,1,12/scale,0,0,DiscSettings.Style.COLORED_VINYL,
       DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,album,item,-1,false,
       JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
   var band=ReflectionRenderer.returning(side,side,40,4,shrink);
   reflection.draw(scope,2*side,band,side+165,side*.5f-3,()->{
    canvas.save();
    try{
     canvas.translate(side*.5f,0);
     RootRenderer.paintCaseCover(scope,src,ComposeHostBindings::path,side,1,layer,12/scale);
    }finally{canvas.restore();}
   });
  }finally{canvas.restore();}
  check(depth==cv.getSaveCount(),"unbalanced restore");
  try(var snap=target.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   check(bmp.getColor(x-24,y)==0xffdb7545&&bmp.getColor(x+24,y)==0xff37578a,"sleeve missing");
   check(bmp.getColor(x-24,Math.round(y+scale*(side*.5f+14)))!=background,"missing mirror");
   return bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
  }
 }
 private void paired()throws Exception{
  try(var target=Surface.Companion.makeRasterN32Premul(820,540)){
   for(var pack:DiscSettings.Packaging.values())try(var material=new JewelCaseMaterial(pack);
       var renderer=new JewelCaseRenderer(material,true,true)){
    int before=records;
    for(int i=0;i<=15;i++){
     byte[] a=draw(target,renderer,false,i),b=draw(target,renderer,true,i);
     for(int j=0;j<a.length;j++)if(Math.abs((a[j]&255)-(b[j]&255))>2)
      throw new AssertionError(pack+" pose "+i+" pixel "+j/4+" differs "+(a[j]&255)+" vs "+(b[j]&255));
     frames++;
    }
    check(records==before+1&&graphics.live==1,"front and reflection must share the same recording");
    print.retire();print.retire();check(graphics.live==0,"release once");
   }
   scope.getDrawParams().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(target.getCanvas()));
   Object other=new Object();
   PrintCommands paint=s->{records++;art.drawCover(s,150,150);};
   int n=records;
   check(print.paint(scope,art,null,150,150,paint)&&print.paint(scope,art,null,150,150,paint),"reuse");
   check(print.paint(scope,other,null,150,150,paint),"same size, new print");
   check(print.paint(scope,other,1,150,150,paint)&&print.paint(scope,other,1,149,150,paint),"crop or size change");
   check(records==n+4,"record keys");
   check(!print.paint(scope,art,null,0,100,paint),"invalid size");
   check(!print.paint(scope,art,null,150,150,s->{throw new IllegalStateException("fault");}),"fail closed");
   check(!print.paint(scope,art,null,150,150,paint)&&log.size()==1&&graphics.live==0,"failed recording never reused");
   print.onAbandoned();print.onForgotten();
   check(graphics.live==0,"disposal");
  }
  System.out.println("PASS "+frames+" paired closed-case return poses, mirror, replacement, crop, fallback and release");
 }
 private Unit content(Composer c,Integer flags){
  c.startReplaceGroup(0x43442911);
  if(visible.getValue()){
   var remembered=CoverComposition.rememberHandoffPrint(this,log::add,c,0);
   owner=remembered;
   try{
    var plan=new SelfDrawLayout(0,0,160,320,160,true);
    CanvasKt.Canvas(CanvasWidget.surface(plan,1,gl->{gl.setTranslationX(step.getValue()*3);return Unit.INSTANCE;}),s->{
     boolean swapped=step.getValue()>=5;
     check(remembered.paint(s,swapped?face:art,null,160,160,t->{
      records++;
      if(swapped)art.drawTrimmedCover(t,160,160,new CoverWhiteBorders.Bounds(160,0,160,160));
      else art.drawCover(t,160,160);
     }),"host print");
     return Unit.INSTANCE;
    },c,0);
   }catch(Exception e){throw new AssertionError(e);}
  }
  c.endReplaceGroup();
  return Unit.INSTANCE;
 }
 void compose(){
  var scene=new ImageComposeScene(360,180,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),this::content);
  int before=records;
  try{
   for(int i=0;i<=11;i++){
    step.setValue(i);visible.setValue(i!=9);
    var previous=owner;
    try(var image=scene.render((1000L+16*i)*1_000_000L);var bmp=Bitmap.Companion.makeFromImage(image)){
     int color=bmp.getColor(25+3*i,60);
     check(color==(i==9?0:i<5?0xffdb7545:0xff37578a),"current print at "+i+" color="+Integer.toHexString(color));
     if(i==9)check(!previous.paint(scope,art,null,160,160,t->{}),"retired owner");
     if(i==10)check(previous!=owner,"new owner on remount");
    }
   }
   check(records==before+3,"one recording per image and owner "+(records-before));
  }finally{scene.close();}
  check(!owner.paint(scope,art,null,160,160,t->{}),"closed scene");
  System.out.println("PASS 12 host Compose renders across track replacement, removal and re-entry");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var test=new HandoffPrintTest()){
   test.paired();
   SwingUtilities.invokeAndWait(test::compose);
  }
 }
}
