package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging;

/** Compare the actual live-renderer factory at identical animation poses. */
public final class CaseTrialRasterTest extends CasePackagingTest {
 CaseTrialRasterTest(int width)throws Exception{super(width);}
 // Match the cold-start reference: generated CD, no local CD.png. Force a
 // real swing in both directions, including the near-closed hidden mount.
 void defaultCd(JewelCaseRenderer r,CaseTrial trial)throws Exception{
  int[] calls={0},hidden={0};
  int cuts=0,bypass=0,blocks=0;
  RootRenderer.Disc generated=new RootRenderer.Disc(){
   public boolean draw(androidx.compose.ui.graphics.drawscope.DrawScope target,float x,float y,float size){
    calls[0]++;
    return false;
   }
   public void coveredMount(){hidden[0]++;}
  };
  var canvas=surface.getCanvas();
  for(float t:new float[]{.02f,.04f,.3f,.32f,.42f,.55f,.77f,1f,.66f,.33f,.04f,.5f,1f}){
   var view=JewelCaseHinge.assemble(JewelCaseOrbit.HOME,t,0);
   int depth=canvas.getSaveCount(),before=calls[0],skipped=hidden[0];
   canvas.clear(background);
   r.drawSpread(scope,cover,generated,layer,layout,1,0,view,box,area,null,false,0,
       DiscSettings.Style.CD,DiscSettings.VinylColor.BLUE,DiscSettings.ReelColor.SILVER,
       album,item,-1,false,false,false,0,11,null);
   check(depth==canvas.getSaveCount(),"unbalanced default CD "+trial);
   check(((r.trialFlags()&FrameTrace.DISC)!=0)==(calls[0]>before),"mount counter "+trial+" "+t);
   int flags=r.trialFlags();
   check(((flags&FrameTrace.TRAY)!=0)==trial.realTray(),"unexpected tray "+trial);
   check(((flags&FrameTrace.HIDDEN_DISC)!=0)==(hidden[0]>skipped),"hidden counter "+trial);
   if((flags&FrameTrace.SUBTRACTED)!=0)cuts++;
   if((flags&FrameTrace.BYPASSED)!=0)bypass++;
   if((flags&FrameTrace.BLOCK_DISC)!=0)blocks++;
   if(trial.fitted()){
    check((hidden[0]-skipped)+(calls[0]-before)+((flags&FrameTrace.BLOCK_DISC)!=0?1:0)==1,"one disc action "+trial+" "+t);
    if(t<=.04f)check(skipped!=hidden[0],"discard covered mount "+trial);
    if(t==1f)check(skipped==hidden[0]&&(flags&(FrameTrace.BYPASSED|FrameTrace.SUBTRACTED))==0,"open view "+trial);
   }
  }
  check((calls[0]>0)==trial.realDisc(),"generated CD access "+trial);
  check((blocks>0)==(trial==CaseTrial.G),"marker "+trial);
  check((cuts>0)==(trial.fitted()&&!trial.skipTrayClip()),"cut "+trial);
  check((bypass>0)==trial.skipTrayClip(),"bypass "+trial);
  System.out.println("PASS "+r.packaging+" "+trial+" generated CD visits="+calls[0]+" hidden="+hidden[0]
      +" marker="+blocks+" cuts="+cuts+" bypass="+bypass);
 }
 void rear(JewelCaseRenderer r,CaseTrial trial)throws Exception{
  var back=new java.awt.image.BufferedImage(48,48,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
  for(int y=0;y<48;y++)for(int x=0;x<48;x++)back.setRGB(x,y,x<24?0xffee3344:0xff145baa);
  var blank=frame(r,6,0);
  r.setRearArtwork(JewelCaseRenderer.RearPixels.prepare(back));
  check(Arrays.equals(blank,frame(r,6,0))!=trial.prints(),"rear source "+trial);
  check(((r.trialFlags()&FrameTrace.PRINTED)!=0)==trial.prints(),"rear count "+trial);
  r.setRearArtwork(null);
  check(Arrays.equals(blank,frame(r,6,0)),"stale rear "+trial);
 }
 // Synchronize offline reference captures only. Comparing a live fallback
 // with a finished background tests alpha rounding instead of A/B parity.
 private static void readyTransfer(JewelCaseRenderer renderer)throws Exception{
  var transfer=value(renderer,"transfer");
  check(transfer!=null,"missing background during pickup");
  var result=(java.util.concurrent.CompletableFuture<?>)value(value(transfer,"job"),"result");
  check(result.get(10,java.util.concurrent.TimeUnit.SECONDS)!=null,"missing completed background");
 }
 @SuppressWarnings("unchecked")
 int compare(Packaging pack)throws Exception{
  var player=new JewelCaseDiscTest.Player();
  var plugin=(CdPageProbePlugin)value(player.frame,"this$0");
  var factory=method(plugin.getClass(),"newCaseRenderer",Packaging.class,boolean.class);
  var stock=new JewelCaseMaterial(pack,true);
  ((Map<Packaging,JewelCaseMaterial>)value(plugin,"caseMaterials")).put(pack,stock);
  var renderers=new java.util.ArrayList<JewelCaseRenderer>();
  try{
   for(var mode:CaseTrial.values()){
    SecondaryWarmupTest.set(plugin,"caseTrial",mode);
    var r=(JewelCaseRenderer)factory.invoke(plugin,pack,true);
    renderers.add(r);prepare(r);
   }
   var a=renderers.get(0);var b=renderers.get(1);var c=renderers.get(2);
   var d=renderers.get(3);var e=renderers.get(4);var f=renderers.get(5);
   var g=renderers.get(6);var h=renderers.get(7);var i=renderers.get(8);
   int n=0,changed=0,front=0,inner=0,disc=0;
   var bypassScenes=new HashSet<Integer>();
   for(int scene=0;scene<=6;scene++){
    var motion=new HashSet<Integer>();
    for(float t:new float[]{0,.028f,.311f,.42f,.492f,.52f,.74f,1}){
     var full=frame(a,scene,t);var noWarm=frame(b,scene,t);var simple=frame(c,scene,t);
     var solid=frame(d,scene,t);var print=frame(e,scene,t);var tray=frame(f,scene,t);
     var trayOnly=frame(g,scene,t);var discOnly=frame(h,scene,t);var noCut=frame(i,scene,t);
     String at=pack+" "+scene+" "+t;
     int expected=f.trialFlags();
     // This fixture supplies a custom disc. The ordinary CD experiment
     // must not replace it, including during pickup and reverse travel.
     for(var mode:List.of(CaseTrial.J,CaseTrial.K,CaseTrial.L)){
      var study=renderers.get(mode.ordinal());
      check(Arrays.equals(tray,frame(study,scene,t)),"custom CD changed "+mode+" "+at);
      check((study.trialFlags()&~FrameTrace.CD_OTHER)==expected,"nontrial route "+mode+" "+at);
      if((expected&FrameTrace.DISC)!=0)check((study.trialFlags()&FrameTrace.CD_OTHER)!=0,"unmarked custom disc "+at);
     }
     int gFlags=(expected&~FrameTrace.DISC)|((expected&FrameTrace.DISC)==0?0:FrameTrace.BLOCK_DISC);
     check(g.trialFlags()==gFlags,"G route "+at+" "+g.trialFlags()+" expected "+gFlags);
     check(h.trialFlags()==(expected&~FrameTrace.TRAY),"H route "+at);
     int iFlags=expected;
     if((expected&FrameTrace.SUBTRACTED)!=0){
      iFlags=(expected&~FrameTrace.SUBTRACTED)|FrameTrace.BYPASSED;
      bypassScenes.add(scene);
     }
     check(i.trialFlags()==iFlags,"I route "+at);
     check(Arrays.equals(tray,noCut),"I changed visible pixels "+at);
     if((expected&FrameTrace.TRAY)==0)check(Arrays.equals(tray,discOnly),"H changed a tray-free draw "+at);
     if(scene==3||scene==6)check(Arrays.equals(tray,trayOnly),"closed G "+at);
     if(scene==2){
      check(!Arrays.equals(trayOnly,tray)&&!Arrays.equals(trayOnly,print)&&!Arrays.equals(discOnly,tray)
          &&!Arrays.equals(discOnly,print),"missing isolated layers "+at);
      int width=surface.getWidth();
      int marker=(int)(.5f*side)*width+(int)(side*1.535f);
      int base=(int)(.15f*side)*width+(int)(side*1.12f);
      check(trayOnly[marker]==0xffe3ab65&&discOnly[marker]==tray[marker],"disc replacement "+at);
      check(trayOnly[base]==tray[base]&&discOnly[base]==CaseBlocks.TRAY,"tray replacement "+at);
     }
     if(scene==5&&t==1)check(Arrays.equals(trayOnly,print)&&Arrays.equals(discOnly,tray),"loose split "+at);

     if(scene==5&&t==.311f){
      readyTransfer(a);readyTransfer(b);
      for(var sample:List.of(c,d,e,f,g,h,i))check(value(sample,"transfer")==null,"unexpected background "+at);
     }
     if(scene==5&&t==.42f)check(a.transferDrawn()&&b.transferDrawn(),"paired background replay "+at);
     check(a.trialFlags()==0&&b.trialFlags()==0&&c.trialFlags()==0,"no cross-routing "+at);
     check(Arrays.equals(full,noWarm)&&!a.blockDrawn()&&!b.blockDrawn(),"A/B pixels "+scene+" "+t);
     if(scene==0&&t==0){
      for(var r:renderers)check(r.trialFlags()==0&&!r.blockDrawn(),"native handoff "+at);
      for(var image:List.of(simple,solid,print,tray,trayOnly,discOnly,noCut))check(Arrays.equals(image,full),"native endpoint "+at);
     }else{
      check(!Arrays.equals(simple,full)&&c.blockDrawn(),"C substitution "+scene+" "+t);
      var colors=new HashSet<Integer>();
      for(int pixel:simple){check((pixel>>>24)==255,"non-opaque pixel");colors.add(pixel);}
      check(colors.size()>=2&&colors.size()<=8,"unexpected material or empty C "+colors.size());
      motion.add(Arrays.hashCode(simple));
      check(d.trialFlags()==FrameTrace.PROJECTED,"D texture leak "+at);
      check((e.trialFlags()&FrameTrace.PROJECTED)!=0&&(e.trialFlags()&(FrameTrace.TRAY|FrameTrace.DISC))==0,"E tray leak "+at);
      check((f.trialFlags()&FrameTrace.PROJECTED)!=0,"F projection "+at);
      colors.clear();
      for(int pixel:solid){check((pixel>>>24)==255,"D alpha "+at);colors.add(pixel);}
      if(scene!=5)check(colors.size()>=2&&colors.size()<=8,"unexpected D paint "+at+" count="+colors.size());
      if(scene==4&&!Arrays.equals(simple,solid))changed++;
      if(scene==3){
       check(Arrays.equals(print,tray)&&f.trialFlags()==e.trialFlags(),"closed E/F "+at);
       if((e.trialFlags()&FrameTrace.PRINTED)!=0&&!Arrays.equals(solid,print))front++;
      }
      if(scene==2){
       check(!Arrays.equals(print,solid)&&e.trialFlags()==(FrameTrace.PROJECTED|FrameTrace.PRINTED),"booklet missing "+at);
       check(!Arrays.equals(tray,print)&&f.trialFlags()==(FrameTrace.PROJECTED|FrameTrace.PRINTED|FrameTrace.TRAY|FrameTrace.DISC),"mount missing "+at+" "+f.trialFlags());
       inner++;
      }
      if(scene==5&&t==1){
       check(Arrays.equals(solid,print)&&!Arrays.equals(tray,print),"loose "+at);
       check(f.trialFlags()==(FrameTrace.DISC|FrameTrace.PROJECTED),"F loose count "+at);
       disc++;
      }
     }
     n++;
    }
    if(scene!=6)check(motion.size()>=3,"static substitute "+scene);
   }
   check(Arrays.equals(frame(a,0,0),frame(c,0,0))&&!c.blockDrawn(),"restore original closed endpoint");
   check(front>0&&changed>4&&inner==8&&disc==1,"coverage "+pack);
   check(bypassScenes.contains(4),"no 360 degree bypass "+pack+" "+bypassScenes);
   if(pack==Packaging.JEWEL)check(bypassScenes.containsAll(List.of(0,1)),"missing page/entry bypass "+bypassScenes);
   System.out.println("PASS "+pack+" F/I identical visible pixels, bypass scenes "+bypassScenes);
   for(var mode:List.of(CaseTrial.D,CaseTrial.E,CaseTrial.F,CaseTrial.G,CaseTrial.H,CaseTrial.I,CaseTrial.J,CaseTrial.K,CaseTrial.L)){
    var renderer=renderers.get(mode.ordinal());
    defaultCd(renderer,mode);rear(renderer,mode);
   }
   for(var r:renderers)check(Arrays.equals(frame(a,0,0),frame(r,0,0))&&r.trialFlags()==0,"clear projection "+pack);
   return n;
  }finally{for(var r:renderers)r.close();plugin.stop();}
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  int n=0;
  try(var scene=new CaseTrialRasterTest(320)){
   for(var pack:Packaging.values())n+=scene.compare(pack);
  }
  System.out.println("PASS "+n+" poses per mode, A=B, C blocks, D solid projection, E prints, F tray and loose disc, G/H isolated materials, I visibility and clip bypass, J/K/L custom disc preserved, balanced, closed handoff");
 }
}
