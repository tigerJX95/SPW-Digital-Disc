package io.github.tigerjx95.spwcdprobe;
import androidx.compose.ui.graphics.SkiaBackedCanvas_skikoKt;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import java.util.*;
import org.jetbrains.skia.PictureRecorder;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;

/** Count commands in recorded Skia pictures using the same inputs on both builds.
 * The test selects the Direct3D code paths, but playback uses a CPU surface.
 * These are command counts, never time, FPS or GPU submission counts. */
public final class CaseSwingProbe {
 static void measure(float side,String name,Packaging kind)throws Exception{
  try(var sample=new VinylPatternRasterTest(side);var stock=new JewelCaseMaterial(kind,true);
      var r=new JewelCaseRenderer(stock,true,true)){
   var c=sample.surface.getCanvas();
   var m=new MediaItem("Track","Band",name,"Band","/album/1.flac","1",2026,"",1,192000,false,true);
   var a=JewelCaseBooklet.group(m,List.of(m),true);
   var f=VinylPatternRasterTest.class.getDeclaredField("patterned");f.setAccessible(true);f.set(sample,true);
   sample.load(VinylPattern.Shape.AMBER,VinylColor.AMBER.rgb());
   r.prepareOpening(side,sample.box,a,m,-1,0,11,Runnable::run);
   r.prepareTray(side,Runnable::run);r.prepareTray(side,Runnable::run);
   for(String scene:new String[]{"OPEN","TO_VIEW","TURN","VIEW_LID","FLAT"}){
    var phases=new CasePhaseTrace();
    int n=scene.equals("TURN")?10:scene.equals("FLAT")?1:32;
    long ops=0;
    // Include the three positions observed around the longest live gaps.
    for(int i=0;i<n;i++){
     float t=n==1?1f:(i+.125f)/n;
     if(scene.equals("OPEN")&&i==10)t=.324f;
     if(scene.equals("TO_VIEW")&&i==15)t=.309f/LATCH_POINT;
     if(scene.equals("VIEW_LID")&&i==14)t=.441f;
     try(var rec=new PictureRecorder()){
      var cc=rec.beginRecording(0,0,sample.surface.getWidth(),sample.surface.getHeight(),null);
      int saves=cc.getSaveCount();
      sample.scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(cc));
      if(scene.equals("VIEW_LID")){
       var view=JewelCaseHinge.assemble(HOME,t,0);
       r.drawSpread(sample.scope,sample.cover,sample.generated,sample.layer,sample.layout,1,0,view,sample.box,sample.area,null,false,36,
        Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,a,m,-1,false,false,false,0,11,null);
      }else if(scene.equals("TURN")){
       r.drawOrbit(sample.scope,sample.cover,side*2,side,1,viewAt(LATCH_POINT+t*(1-LATCH_POINT),HOME,1),sample.box,side*.5f,a.title(),false);
      }else{
       var close=scene.equals("TO_VIEW")?Closing.at(t*LATCH_POINT,side,sample.box,side*.5f):null;
       r.draw(sample.scope,sample.cover,sample.generated,sample.layer,side,1,side*.02f,close==null?t:close.progress(),36,
        Style.COLORED_VINYL,VinylColor.AMBER,ReelColor.DEFAULT,a,m,-1,false,JewelCaseRenderer.SheetControls.BOOKLET,false,false,0,11,close,null,null,null,close==null?null:phases);
      }
      check(cc.getSaveCount()==saves,"depth");
      try(var pic=rec.finishRecordingAsPicture()){
       ops+=pic.getApproximateOpCount();
       c.clear(sample.background);
       pic.playback(c,null);
      }finally{sample.scope.getDrawContext().setCanvas(SkiaBackedCanvas_skikoKt.asComposeCanvas(c));}
     }
    }
    System.out.printf(Locale.ROOT,"%s,%s,%.5f,%d,%d%n",kind,scene,side,n,ops);
   }
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  System.out.println("package,scene,side,frames,skia_ops");
  for(float side:new float[]{480.25f,678.48004f}){
   for(var p:Packaging.values())measure(side,args.length==0?"如果云知道":args[0],p);
  }
 }
}
