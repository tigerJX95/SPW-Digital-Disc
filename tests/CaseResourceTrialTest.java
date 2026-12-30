package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.Surface;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.TransitionWarmup.Page.*;

/** Production factory, actual Frame.clearCase and plugin shutdown. The
 * synthetic sample mask and the live renderer have different lifetimes. */
public final class CaseResourceTrialTest {
 private static Image strip(JewelCaseRenderer r,String name)throws Exception{
  return (Image)value(value(r,name),"image");
 }
 private static final String[] FIELDS={"lidLight","frontLight","backLight"};
 @SuppressWarnings("unchecked")
 static void life(boolean share,boolean local)throws Exception{
  System.setProperty("spw.digitaldisc.shareCaseLight",Boolean.toString(share));
  var player=new JewelCaseDiscTest.Player();
  var plugin=(CdPageProbePlugin)value(player.frame,"this$0");
  var factory=method(plugin.getClass(),"newCaseRenderer",Packaging.class,boolean.class);
  var session=(TransitionWarmup)value(plugin,"firstUse");
  var route=new TransitionWarmup.Key(JEWEL,false,local);
  var stock=new JewelCaseMaterial(JEWEL,true);
  ((Map<Packaging,JewelCaseMaterial>)value(plugin,"caseMaterials")).put(JEWEL,stock);
  var images=Collections.newSetFromMap(new IdentityHashMap<Image,Boolean>());
  try(var surface=Surface.Companion.makeRasterN32Premul(210,122);var test=new CaseLightRasterTest(320)){
   long t=1_000_000L;
   session.idle(route,t,()->true,Runnable::run,ENTERING);
   int count=local?14:11;
   check(TransitionSamples.countFor(route)==count,"per-route pose count");
   for(int i=0;i<count;i++){
    check(!session.complete(route),"route marked complete before submission "+(i+1));
    if(i==1&&!local)check(session.lastStep().equals("CLOSED"),"first viewer sample");
    long ticket=session.idle(route,t+=300_000_000L,()->true,Runnable::run,VIEWER);
    check(ticket!=0&&session.submit(ticket,route,t+1,surface.getCanvas()),"viewer entry");
    check(session.progress(route).contains("warm="+(i+1)+"/"+count+" "),"logical coverage "+i);
   }
   check(session.complete(route)&&"SUBMITTED".equals(session.recording(route)),"complete route");
   for(int i=1;i<=12;i++){
    var r=(JewelCaseRenderer)factory.invoke(plugin,JEWEL,true);
    SecondaryWarmupTest.set(player.frame,"jewelCase",r);
    String mode=share?(i==1?"NEW":"REUSED"):"PRIVATE";
    check(r.liveState().contains("renderer="+i+" light="+mode+" lightOwner="+(share?1:i)+" seenFront=false seenSwing=false"),"independent live state "+r.liveState());
    for(var field:FIELDS){
     var image=strip(r,field);
     check(!image.isClosed()&&image.getWidth()==1024&&image.getHeight()==1,"healthy strip");
     check(images.add(image)==(!share||i==1),"immutable texture identity");
    }
    test.render(r,HOME,.025f,false);
    check(r.liveState().contains("seenFront=true seenSwing=true"),"actual first draw");
    player.action("clearCase");
    check(value(player.frame,"jewelCase")==null&&session.complete(route),"live removal preserves window history");
    for(var img:images)check(img.isClosed()!=share,"incorrect release boundary");
   }
   check(images.size()==(share?3:36),"image count");
  }finally{plugin.stop();}
  check(!session.complete(route),"window history retired");
  for(var img:images)check(img.isClosed(),"shutdown leak");
  check(value(stock,"sharedLights")==null,"material still owns images");
  System.out.println("PASS 12 clear/recreate cycles local="+local+" share="+share+" unique strip objects="+images.size()+" all released");
 }
 static void isolation()throws Exception{
  try(var a=new JewelCaseMaterial(JEWEL,true);var b=new JewelCaseMaterial(JEWEL,true);
      var paper=new JewelCaseMaterial(GATEFOLD,true);
      var one=new JewelCaseRenderer(a,true,true,1,true);var two=new JewelCaseRenderer(a,true,true,2,true);
      var other=new JewelCaseRenderer(b,true,true,3,true);
      var unrelated=new JewelCaseRenderer(a,true,false,4,true);
      var control=new JewelCaseRenderer(a,true,true,5,false);
      var draft=new JewelCaseRenderer(a,true,true);
      var gatefold=new JewelCaseRenderer(paper,true,true,6,true)){
   for(var name:FIELDS){
    check(strip(one,name)==strip(two,name),"same stock");
    for(var r:new JewelCaseRenderer[]{other,unrelated,control,draft})
     check(strip(one,name)!=strip(r,name),"cross-route alias");
    check(value(gatefold,name)==null,"paper shader");
   }
   check(value(paper,"sharedLights")==null,"paper allocated shared strip");
   check(value(one,"paint")!=value(two,"paint")&&value(one,"molding")!=value(two,"molding"),"mutable or untested state shared");
  }
  try(var a=new JewelCaseMaterial(JEWEL,true)){
   var invalid=a.lights(()->new JewelCaseRenderer.Reflections(null,null,null,1));
   check(!invalid.complete()&&value(a,"sharedLights")==null,"failed bake cached");
   try(var r=new JewelCaseRenderer(a,true,true,2,true)){
    check(r.liveState().contains("light=NEW lightOwner=2"),"retry after failure");
   }
  }
  System.out.println("PASS concurrent views, material and backend isolation, fallback retry, private and paper control");
 }
 static int compare(float side)throws Exception{
  int n=0;
  try(var x=new CaseLightRasterTest(side);var y=new CaseLightRasterTest(side);
      var stock=new JewelCaseMaterial(JEWEL,true);
      var control=new JewelCaseRenderer(stock,true,true,1,false)){
   try(var prepare=new JewelCaseRenderer(stock,true,true,2,true)){x.render(prepare,HOME,0,true);}
   try(var reuse=new JewelCaseRenderer(stock,true,true,3,true)){
    check(reuse.liveState().contains("light=REUSED"),"expected reuse");
    x.prepare(control);y.prepare(reuse);
    x.paint(control,2,0);y.paint(reuse,2,0);
    for(float t:new float[]{.301f,.313f,.318f,.320f,.321f,.333f,.336f,.338f,.341f,.400f,.413f}){
     check(Arrays.equals(x.frame(control,1,t/LATCH_POINT),y.frame(reuse,1,t/LATCH_POINT)),"fold at "+t);
     n++;
    }
    for(var pose:new Pose[]{HOME,LATCHED.rotate(.2,2.81),LATCHED.rotate(.15,-1.18)})
     for(float lift:new float[]{0,.019f,.025f,.026f,.037f,.043f,.305f,.415f,.433f,1})
      for(boolean drag:new boolean[]{false,true}){
       check(Arrays.equals(x.render(control,pose,lift,drag),y.render(reuse,pose,lift,drag)),"hinge "+lift+" drag "+drag);
       n++;
      }
   }
  }
  return n;
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  String key="spw.digitaldisc.shareCaseLight",prev=System.getProperty(key);
  try{
   for(boolean share:new boolean[]{false,true})for(boolean local:new boolean[]{false,true})life(share,local);
  }finally{if(prev==null)System.clearProperty(key);else System.setProperty(key,prev);}
  isolation();
  int n=compare(320)+compare(630.96f);
  System.out.println("PASS "+n+" pixel-identical reflection comparisons including transition boundaries, early hinge and rotation");
 }
}
