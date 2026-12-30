package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Picture;
import org.jetbrains.skia.PictureRecorder;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;

/** Replay the entry fade after its local image has been released. All tests
 * use raster Skia, including when the D3D-specific material set is selected. */
public final class CaseSpineFadeTest {
 static final float SIDE=678.48004f;
 static final String[] TITLES={"Sea","Élan — 路过冬天 2026","唱片盒——开合演示",
     "A long album name / fading while the title is clipped at the viewport edge 01234567890123456789",
     "🌦️ & Morning","海上生明月，天涯共此时","II – Œuvre 羽 • à 🎶","……","MUSIC IN 2026"};
 static Picture record(JewelCaseRenderer r,String title,float travel,CasePhaseTrace trial,int transform)throws Exception{
  var draw=method(JewelCaseRenderer.class,"spineTitle",Canvas.class,float.class,String.class,float.class,CasePhaseTrace.class);
  var close=Closing.at(travel,SIDE,537.8439f,SIDE*.5f);
  float alpha=ease((close.progress()-.25f)/.29f);
  try(var rec=new PictureRecorder()){
   var c=rec.beginRecording(0,0,160,850,null);
   c.translate(3.27f,80.58f);c.scale(close.scaleX(),close.scaleY());
   if(transform==1)c.rotate(1);
   if(transform==2)c.scale(4,3);
   int count=c.getSaveCount();
   draw.invoke(r,c,SIDE,title,alpha,trial);
   check(count==c.getSaveCount(),"title changed the canvas stack");
   return rec.finishRecordingAsPicture();
  }
 }
 static byte[] replay(Surface s,Picture pic){
  var c=s.getCanvas();
  c.clear(0xffd6cbaa);
  c.save();
  try{c.translate(4,5);pic.playback(c,null);}finally{c.restore();}
  try(var img=s.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(img)){
   return b.readPixels(b.getImageInfo(),b.getRowBytes(),0,0);
  }
 }
 static void compare()throws Exception{
  int pairs=0,strips=0;
  try(var stock=new JewelCaseMaterial(JEWEL,true);var control=new JewelCaseRenderer(stock,true,true);
      var trial=new JewelCaseRenderer(stock,true,true);var sheet=Surface.Companion.makeRasterN32Premul(174,864)){
   check(trial.profiled&&control.profiled,"use the same clear material");
   for(String title:TITLES){
    for(float t:new float[]{.27f,.30f,.303f,.307f,.313f,.32f,.340f,.354f,.363f,.38f,.40f,.428f,.439f,.32f,.307f,.27f}){
     var path=new CasePhaseTrace();
     try(var a=record(control,title,t,null,0);var b=record(trial,title,t,path,0)){
      boolean fading=t>.30f&&t<=.428f;
      check(path.spineSummary().equals(" spineStrips="+(fading?1:0)+" spineLayers=0"),"entry gate "+t);
      if(fading){
       check(b.getApproximateOpCount()<a.getApproximateOpCount(),"no reduction at "+t);
       strips++;
      }
      check(Arrays.equals(replay(sheet,a),replay(sheet,b)),"fade pixels "+title+" "+t);
      pairs++;
     }
    }
   }
  }
  System.out.println("PASS "+pairs+" spine pixel pairs, "+strips+" translucent draws, reverse poses and deferred playback");
 }
 static void fallback()throws Exception{
  for(var kind:new DiscSettings.Packaging[]{JEWEL,GATEFOLD})
   for(boolean d3d:new boolean[]{false,true})try(var stock=new JewelCaseMaterial(kind,true);
       var r=new JewelCaseRenderer(stock,true,d3d);var s=Surface.Companion.makeRasterN32Premul(174,864)){
    for(int n=0;n<3;n++){
     if(kind==JEWEL&&d3d&&n==0)continue;
     var path=new CasePhaseTrace();
     try(var a=record(r,"Sea",.313f,null,n);var b=record(r,"Sea",.313f,path,n)){
      check(path.spineSummary().equals(" spineStrips=0 spineLayers=1"),"layer fallback "+kind+" "+n);
      check(Arrays.equals(replay(s,a),replay(s,b)),"fallback pixels");
     }
    }
   }
  var clock=new Timing("ENTER",1_000_000L);
  clock.phases.spine(true);clock.paint(5_000_000L,180000,"LID",.307f);
  clock.phases.spine(true);clock.paint(138_690_000L,240000,"LID",.340f);
  clock.paint(151_690_000L,250000,"LID",.361f);
  var out=new ArrayList<String>();clock.emitPhases(" packaging=JEWEL pattern=MARBLE",out::add);
  check(out.size()==1&&out.getFirst().contains("spineFrom=STRIP spineTo=STRIP")
      &&out.getFirst().contains("fromPm=307 toPm=340")&&out.getFirst().length()<512,"peak paths");
  check(clock.phases.spineSummary().equals(" spineStrips=2 spineLayers=0"),"action counts");
  System.out.println("PASS gatefold, unprofiled, rotated and oversize fallback, gap endpoints and action counts");
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  compare();fallback();
 }
}
