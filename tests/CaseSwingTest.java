package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.PictureRecorder;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Replay both directions with the Direct3D optimizations selected, using a
 * CPU Skia surface. This does not measure the Windows presentation clock. */
public final class CaseSwingTest extends CasePackagingTest {
 private static final int BOTH=CasePhaseTrace.SPINE_PRINT|CasePhaseTrace.TITLE_PRINT;
 private final MediaItem song;
 private final JewelCaseBooklet.Album page;
 private final RootRenderer.Source uncertain=(target,w,h)->art.drawCover(target,w,h);
 private CaseSwingTest(String name)throws Exception{
  super(384.25f);
  song=new MediaItem("Track","Band",name,"Band","/album/1.flac","1",2026,"",1,192000,false,true);
  page=JewelCaseBooklet.group(song,List.of(song),true);
 }
 private void warm(JewelCaseRenderer r){
  r.prepareOpening(side,box,page,song,-1,0,11,Runnable::run);
 }
 private int render(JewelCaseRenderer r,float p,RootRenderer.Source source,boolean viewer)throws Exception{
  var target=surface.getCanvas();
  target.clear(background);
  try(var rec=new PictureRecorder()){
   var c=rec.beginRecording(0,0,surface.getWidth(),surface.getHeight(),null);
   int depth=c.getSaveCount();
   scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(c));
   if(viewer){
    var view=JewelCaseHinge.assemble(HOME,p,0);
    check(view.swinging()==(p>0&&p<1),"moving hinge only");
    r.drawSpread(scope,source,disc,layer,layout,1,0,view,box,area,null,true,0,
        Style.CD,VinylColor.BLUE,ReelColor.DEFAULT,page,song,-1,false,false,false,0,11,null);
   }else{
    var close=p<0?Closing.at(-p,side,box,side*.5f):null;
    r.draw(scope,source,disc,layer,side,1,side*.02f,close==null?p:close.progress(),0,
        Style.CD,VinylColor.BLUE,ReelColor.DEFAULT,page,song,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,
        false,false,0,11,close,null,null,null,close==null?null:new CasePhaseTrace());
   }
   check(depth==c.getSaveCount(),"unbalanced hinge");
   try(var recorded=rec.finishRecordingAsPicture()){
    recorded.playback(target,null);
    return recorded.getApproximateOpCount();
   }
  }finally{scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(target));}
 }
 private byte[] frameBytes(){
  try(var snap=surface.makeImageSnapshot();var bmp=Bitmap.Companion.makeFromImage(snap)){
   byte[] pixels=bmp.readPixels(bmp.getImageInfo(),bmp.getRowBytes(),0,0);
   check(pixels!=null,"readback");
   return pixels;
  }
 }
 private void pair(Packaging kind)throws Exception{
  try(var stock=new JewelCaseMaterial(kind,true);var live=new JewelCaseRenderer(stock,true,true);
      var warm=new JewelCaseRenderer(stock,true,true);var legacy=new JewelCaseRenderer(stock,true,false)){
   warm(warm);warm(legacy);
   render(warm,.324f,cover,false);
   check("READY".equals(warm.openingStatus()),"opening draft");
   if(kind==Packaging.JEWEL)check(warm.swingPath()==CasePhaseTrace.COVERED,"occluded spine");
   render(warm,.324f,uncertain,false);
   check(warm.swingPath()==0,"do not cull through unknown opacity");
   Object spine=value(warm,"swingSpine"),title=value(warm,"swingTitle");
   check(spine!=null&&title!=null,"fitting ink missing");
   render(legacy,.60f,cover,false);
   check(value(legacy,"swingSpine")==null&&value(legacy,"swingTitle")==null,"ordinary backend allocated ink");
   int direct=0,prepared=0;
   for(float t:new float[]{.51f,.62f,.88f,1,-.23f,-.309f,-.343f,-.46f,-.343f,-.309f,-.23f,1,.88f,.62f,.51f}){
    direct+=render(live,t,cover,false);
    byte[] a=frameBytes();
    prepared+=render(warm,t,cover,false);
    byte[] b=frameBytes();
    int flags=warm.swingPath();
    if(t==1||t==-.46f)check(Arrays.equals(a,b),"settled or closed frame "+t);
    if(t==-.309f||t==.62f)check((flags&BOTH)==BOTH,"reuse across reversal "+t);
    // Type antialiasing may change while moving. Require every channel
    // to agree outside the projected title and the narrow spine band.
    var close=t<0?Closing.at(-t,side,box,side*.5f):null;
    float p=close==null?t:close.progress();
    float scale=close==null?1:close.scaleX();
    float pivot=side*(1+(JewelCaseRenderer.hinge(p)-1)*scale);
    int w=surface.getWidth();
    for(int k=0;k<a.length;k++)if(a[k]!=b[k]){
     float x=k/4%w+.5f,y=k/4/w+.5f;
     if(y>side*.21f&&(x<pivot-2||x>pivot+side*scale*.073f+3))
      throw new AssertionError("ink escaped at "+x+","+y+" pose "+t+" for "+kind);
    }
   }
   check(prepared<direct,"moving text did not reduce commands");
   var trace=new CasePhaseTrace();
   for(float t:new float[]{0,.03f,.321f,.441f,.502f,.74f,.92f,1,.92f,.74f,.502f,.441f,.321f,.03f,0}){
    render(warm,t,cover,true);
    warm.tracePath(trace);
    check((warm.swingPath()&CasePhaseTrace.SHADOW_CUT)!=0,"missing moving silhouette");
    if(t==1||t==0)check((warm.swingPath()&BOTH)==0,"parked viewer used moving type");
    if(t==.74f)check((warm.swingPath()&BOTH)==BOTH,"open tray and projected booklet");
    check(warm.stripPixels()>0&&warm.stripPixels()<=warm.stripCapacity(),"unbounded mask");
   }
   check(trace.swing.summary().contains("shadeCut=15"),"counter attribution");
   check(spine==value(warm,"swingSpine")&&title==value(warm,"swingTitle"),"ink was regenerated");
   // A different album must never borrow the previous title.
   warm.draw(scope,cover,disc,layer,side,1,0,.62f,0,Style.CD,VinylColor.BLUE,ReelColor.DEFAULT,
       album,item,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,null,null,null);
   check((warm.swingPath()&BOTH)==0,"old album lettering");
   System.out.println("PASS "+kind+" prepared ink, latch reversal, settled pixels, 15 viewer poses, counters and album isolation");
  }
 }
 private void overflow(Packaging kind)throws Exception{
  try(var stock=new JewelCaseMaterial(kind,true);var r=new JewelCaseRenderer(stock,true,true)){
   warm(r);render(r,.60f,cover,false);
   check((r.swingPath()&BOTH)==0&&value(r,"swingTitle")==null&&value(r,"swingSpine")==null,
       "long type must retain the live marquee");
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var kind:Packaging.values()){
   try(var test=new CaseSwingTest("如果云知道")){test.pair(kind);}
   try(var test=new CaseSwingTest("Winter collection 2026 ".repeat(5))){test.overflow(kind);}
  }
  System.out.println("PASS long scrolling titles retain live rendering on both materials");
 }
}
