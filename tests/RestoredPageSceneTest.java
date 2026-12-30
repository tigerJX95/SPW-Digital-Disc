package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.CanvasKt;
import androidx.compose.foundation.layout.*;
import androidx.compose.runtime.*;
import androidx.compose.ui.*;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import com.moriafly.salt.ui.BottomSheetState;
import com.xuncorp.voxzen.ui.component.PlayerSheetState;
import java.util.Arrays;
import kotlin.Unit;
import org.jetbrains.skia.*;

/** Real Compose layers, pointer probes and both production case renderers. */
@SuppressWarnings("deprecation")
public final class RestoredPageSceneTest extends BookletInputTest {
 private static final int BODY=0xffe22248,CONTROL=0xff23cd61,HOST=0xff205399;
 private static final int W=800,H=600;
 private final BottomSheetState panel=SheetFixture.set(SheetFixture.create(),534,14);
 private final PlayerSheetState sheet=new PlayerSheetState(panel);
 private final MutableState<Boolean> settled=SnapshotStateKt.mutableStateOf(false,SnapshotStateKt.structuralEqualityPolicy());
 private final MutableState<Boolean> restore=SnapshotStateKt.mutableStateOf(true,SnapshotStateKt.structuralEqualityPolicy());
 private int bodyHits,controlHits,contentCount,frames,remembered;
 private void probe(Composer c,SelfDrawLayout plan,int argb,float density){
  var input=CanvasWidget.modifier(plan,density,()->{
   if(argb==BODY)bodyHits++;
   if(argb==CONTROL)controlHits++;
   return Unit.INSTANCE;
  });
  CanvasKt.Canvas(input,s->{
   var canvas=SkiaBackedCanvas_skikoKt.getNativeCanvas(s.getDrawContext().getCanvas());
   try(var paint=new Paint()){
    paint.setColor(argb);
    canvas.drawRect(Rect.Companion.makeWH(plan.width(),plan.height()),paint);
   }
   return Unit.INSTANCE;
  },c,0);
 }
 private static int x(float p,float x){return Math.round(W*.5f+(x-W*.5f)*p);}
 private static int y(float p,float y,float span){return Math.round((1-p)*span+y*p);}
 private byte[] sample(SelfDrawLayout plan,float p,float span){
  time+=17;
  try(var image=scene.render(time*1000000);var b=Bitmap.Companion.makeFromImage(image)){
   check(b.getColor(12,12)==HOST,"native sibling moved");
   int minX=W,maxX=-1,minY=H,maxY=-1;
   for(int iy=0;iy<H;iy++)for(int ix=0;ix<W;ix++){
    int paint=b.getColor(ix,iy);
    if(paint==BODY){
     minX=Math.min(ix,minX);minY=Math.min(iy,minY);
     maxX=Math.max(ix,maxX);maxY=Math.max(iy,maxY);
    }
    if(paint==BODY||paint==CONTROL)check(iy>=(1-p)*span-1,"foreground above sheet");
   }
   if(p==0)check(maxX<0,"full image leaked before expansion");
   else {
    int left=Math.round(plan.left()),top=Math.round(plan.top());
    check(Math.abs(minX-x(p,left))<=2&&Math.abs(minY-y(p,top,span))<=2&&
          Math.abs(maxX+1-x(p,left+plan.width()))<=2&&Math.abs(maxY+1-y(p,top+plan.height(),span))<=2,
       "incorrect first-frame bounds at "+p+" read="+minX+","+minY+".."+maxX+","+maxY);
    check(b.getColor(x(p,400),y(p,30,span))==CONTROL,"detached button at "+p);
   }
   frames++;
   return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
  }
 }
 private void exercise(boolean boxed,float density)throws Exception{
  var plan=boxed?SelfDrawLayout.fitJewelCase(W,H,density):SelfDrawLayout.fit(W,H,density,true,80);
  var control=new SelfDrawLayout(380,10,40,40,40,true);
  var host=new SelfDrawLayout(0,0,24,24,24,false);
  scene=new ImageComposeScene(W,H,DensityKt.Density(density,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   var travel=settled.getValue()?null:SheetStateBinding.current().travel(sheet);
   BoxKt.Box(SizeKt.fillMaxSize(Modifier.Companion,1f),Alignment.Companion.getTopStart(),false,(box,cc,f)->{
    probe(cc,host,HOST,density);
    RestoredPageTravel.content(restore.getValue(),travel,box,cc,(group,inner,childFlags)->{
     contentCount++;
     inner.startReplaceGroup(601);
     if(inner.rememberedValue()==Composer.Companion.getEmpty())inner.updateRememberedValue(++remembered);
     inner.endReplaceGroup();
     probe(inner,plan,BODY,density);probe(inner,control,CONTROL,density);
     return Unit.INSTANCE;
    });
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
  try{
   paint();paint();
   int before=contentCount;
   for(float p:new float[]{0,.125f,.3f,.8f,.42f,.5f}){
    SheetFixture.at(panel,p);sample(plan,p,520);
   }
   check(contentCount==before,"offset recomposed the page "+before+" -> "+contentCount);
   click(400,30);check(controlHits==0&&bodyHits==0,"stale control target");
   click(400,y(.5f,30,520));check(controlHits==1&&bodyHits==0,"transformed control click");
   click(400,y(.5f,plan.top()+plan.side()/2,520));check(bodyHits==1,"transformed body click");
   SheetFixture.set(panel,480,12);
   SheetFixture.at(panel,.75f);sample(plan,.75f,468);
   SheetFixture.at(panel,1);var last=sample(plan,1,468);
   settled.setValue(true);var still=sample(plan,1,468);
   check(remembered==1&&Arrays.equals(last,still),"settling reset the page or changed its pixels");
   click(400,30);check(controlHits==2,"settled click");
   restore.setValue(false);settled.setValue(false);
   SheetFixture.at(panel,.25f);
   check(Arrays.equals(still,sample(plan,1,468)),"other entries inherited restoration");
  }finally{scene.close();}
 }
 private void openCase(DiscSettings.Packaging packaging)throws Exception{
  var plan=SelfDrawLayout.fitJewelCase(W,H,1);
  try(var fixture=new CasePackagingTest(plan.side());var material=new JewelCaseMaterial(packaging);
      var renderer=new JewelCaseRenderer(material)){
   fixture.angle=57.5f;fixture.flat=true;fixture.prepare(renderer);
   scene=new ImageComposeScene(W,H,DensityKt.Density(1,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
    var travel=settled.getValue()?null:SheetStateBinding.current().travel(sheet);
    BoxKt.Box(SizeKt.fillMaxSize(Modifier.Companion,1f),Alignment.Companion.getTopStart(),false,(box,cc,f)->{
     RestoredPageTravel.content(true,travel,box,cc,(group,inner,childFlags)->{
      CanvasKt.Canvas(CanvasWidget.surface(plan,1,l->Unit.INSTANCE),scope->{
       try{
        renderer.draw(scope,fixture.cover,fixture.disc,fixture.layer,plan.side(),1,0,1,fixture.angle,
           DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
           fixture.album,fixture.item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
           false,false,0,11,null,null,null);
       }catch(Exception failure){throw new AssertionError(failure);}
       return Unit.INSTANCE;
      },inner,0);
      return Unit.INSTANCE;
     });
     return Unit.INSTANCE;
    },c,0,0);
    return Unit.INSTANCE;
   });
   try{
    byte[] end=null;
    for(float p:new float[]{0,.12f,.3f,.75f,.25f,.95f,1,1}){
     SheetFixture.at(panel,p);
     if(end!=null)settled.setValue(true);
     time+=17;
     try(var image=scene.render(time*1000000);var bmp=Bitmap.Companion.makeFromImage(image)){
      int left=0,right=0;
      for(int iy=0;iy<H;iy++)for(int ix=0;ix<W;ix++){
       if((bmp.getColor(ix,iy)>>>24)<32)continue;
       check(iy>=(1-p)*520-1,"visible case ahead of player sheet "+packaging+" at "+p);
       if(ix<W/2)left++;else right++;
      }
      if(p==0)check(left+right==0,"visible case on collapsed bar");
      else check(Math.min(left,right)>.3f*plan.side()*plan.side()*p*p,"missing side "+packaging+" at "+p);
      if(p==1){
       var pixels=bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
       check(pixels!=null&&(end==null||Arrays.equals(pixels,end)),"settled case shifted "+packaging);
       end=pixels;
      }
     }
    }
   }finally{scene.close();}
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int frames=0;
  for(float density:new float[]{1f,1.25f})for(boolean box:new boolean[]{true,false}){
   var test=new RestoredPageSceneTest();
   test.exercise(box,density);frames+=test.frames;
  }
  for(var kind:DiscSettings.Packaging.values())new RestoredPageSceneTest().openCase(kind);
  System.out.println("PASS 16 actual jewel and gatefold frames with a synthetic album, no early overdraw and identical settled images");
  System.out.println("PASS "+frames+" sheet geometry samples, sibling hit tests, reversal, anchor resize and exact settled pixels");
 }
}
