package io.github.tigerjx95.spwcdprobe;

import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import androidx.compose.runtime.MutableState;
import static io.github.tigerjx95.spwcdprobe.DiscSettingsTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;
import static io.github.tigerjx95.spwcdprobe.SecondaryWarmupTest.set;

/** No GPU or live player required. Exercise host preferences, actual Frame and all three idle routes. */
public final class CaseTrialTest {
 static void settings()throws Exception{
  var tmp=Files.createTempDirectory("disc-public-preferences");
  try{
   var path=tmp.resolve("config.json");
   var config=helper(path);
   for(int rc=50;rc<=60;rc++)config.set("case_trial_rc"+rc,"C");
   config.set("case_hinge_set_rc59",true);
   config.set("case_hinge_set_enabled",true);
   config.set(DiscExposure.KEY,77f);
   config.set(DiscSettings.ROTATE_KEY,true);
   check(config.save(),"save preferences from an older RC");
   var player=new JewelCaseDiscTest.Player();
   var plugin=value(player.frame,"this$0");
   var renderer=plugin.getClass().getDeclaredField("caseTrial");
   check(java.lang.reflect.Modifier.isFinal(renderer.getModifiers())&&value(plugin,"caseTrial")==CaseTrial.A,
       "plugin always starts with full rendering");
   for(var method:plugin.getClass().getMethods())
    check(!method.getName().equals("showCaseTrial"),"retired settings button must not have a callback");
   var manager=new Manager(path,helper(path));
   var events=new java.util.ArrayList<DiscSettings.Values>();
   try(var settings=new DiscSettings(manager,events::add)){
    var initial=settings.entrySettings();
    check(initial.amount()==77&&initial.rotate(),"normal settings must survive an upgrade");
    int count=events.size();
    for(var choice:List.of("B","C","D","E","F","G","H","I","J","K","L","2.0","C · 极简色块动画","invalid","A")){
     manager.helper.set("case_trial_rc60",choice);
     manager.helper.set("case_hinge_set_rc59",false);
     manager.helper.set("case_hinge_set_enabled",false);
     manager.fire();flush();
     check(events.size()==count&&initial.equals(settings.entrySettings()),"no change for old group "+choice);
    }
    manager.helper.set("case_trial_rc60","L");
    manager.helper.set(DiscExposure.KEY,63f);
    check(manager.helper.save(),"save new normal setting alongside obsolete key");
    manager.fire();flush();
    check(events.size()==count+1&&events.getLast().amount()==63&&events.getLast().rotate(),
        "normal settings must still propagate");
    check(value(plugin,"caseTrial")==CaseTrial.A,"stored group must not affect a running plugin");
   }
   var restarted=new Manager(path,helper(path));
   try(var settings=new DiscSettings(restarted,v->{})){
    check(settings.entrySettings().amount()==63&&settings.entrySettings().rotate(),"reopen after changes");
    check("L".equals(restarted.helper.get("case_trial_rc60","")),"do not overwrite the rollback configuration");
   }
  }finally{
   try(var files=Files.walk(tmp)){
    for(var file:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(file);
   }
  }
 }
 @SuppressWarnings("unchecked")
 static void paths(CaseTrial mode,DiscSettings.Packaging box)throws Exception{
  var player=new JewelCaseDiscTest.Player();var f=player.frame;
  var plugin=value(f,"this$0");set(plugin,"caseTrial",mode);
  var config=(MutableState<DiscSettings.Values>)value(plugin,"displaySettings");
  var v=config.getValue();
  var motion=(DiscTransition)value(f,"motion");
  long now=1_000_000_000L;
  set(f,"casePackaging",box);set(f,"nativeLyrics",true);
  for(var style:List.of(DiscMotionStyle.ROLLING,DiscMotionStyle.JEWEL_CASE)){
   config.setValue(new DiscSettings.Values(100,v.front(),v.rotate(),v.appearance(),v.motionSpeed(),v.rotationSpeed(),v.lookupOrder(),
       v.trimCover(),v.albumStyles(),v.albumFramings(),style,box));
   boolean allow=style==DiscMotionStyle.ROLLING||mode==CaseTrial.A;
   check((SecondaryWarmupTest.page(player,now)==TransitionWarmup.Page.PRIMARY)==allow,"primary "+mode+style);
  }
  set(f,"secondary",true);set(f,"suppressionApplied",true);set(f,"nativeLyrics",false);
  ((MutableState<Boolean>)value(f,"ready")).setValue(true);
  motion.enter();motion.ready(now);
  boolean booklet=box==DiscSettings.Packaging.JEWEL&&mode==CaseTrial.A;
  check((SecondaryWarmupTest.page(player,now)==TransitionWarmup.Page.ENTERING)==booklet,"entry "+mode);
  for(int i=0;i<200&&motion.entryAnimating();i++){
   now+=10_000_000L;motion.tickEntryFrame(now,true,now);
  }
  check((SecondaryWarmupTest.page(player,now)==TransitionWarmup.Page.SECONDARY)==booklet,"booklet "+mode);
  player.show(true);player.settle();
  method(player.type,"observeIdlePose",long.class).invoke(f,now);
  check((SecondaryWarmupTest.page(player,now+500_000_000L)==TransitionWarmup.Page.VIEWER)==(mode==CaseTrial.A),"viewer "+mode);
  check(((String)method(player.type,"warmState").invoke(f)).contains("warm=OFF")==!mode.simulateCases(),"warm log");
  player.show(false);player.settle();
 }
 public static void main(String[] args)throws Exception{
  settings();
  for(var mode:CaseTrial.values()){
   for(var box:DiscSettings.Packaging.values())paths(mode,box);
   String name=mode.name();
   check(mode.cdStudy()=="JKL".contains(name),"CD trial "+mode);
   check(mode.projected()=="DEFGHIJKL".contains(name)&&mode.prints()=="EFGHIJKL".contains(name),"project "+mode);
   check(mode.realTray()=="FGIJKL".contains(name)&&mode.realDisc()=="FHIJKL".contains(name),"contents "+mode);
   check(mode.fitted()=="FGHIJKL".contains(name)&&mode.skipTrayClip()==(mode==CaseTrial.I),"cut policy "+mode);
   var f=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",11,2,10,100);
   int flags=(mode.projected()?FrameTrace.PROJECTED:0)|(mode.prints()?FrameTrace.PRINTED:0)
       |(mode.realTray()?FrameTrace.TRAY:0)|(mode.realDisc()?FrameTrace.DISC:0);
   f.trial(mode.name());f.casePass(mode.blocks(),false,flags);f.paint(10);f.casePass(false,true,0);f.paint(20);
   String line=f.summary("DONE");
   check(line.contains("trial="+mode+" fullPasses="+(mode.full()?1:0)+" blockPasses="+(mode.blocks()?1:0)+" coverPasses=1"),line);
   check(line.contains("projectionPasses="+(mode.projected()?1:0)+" printPasses="+(mode.prints()?1:0)
       +" trayPasses="+(mode.realTray()?1:0)+" discPasses="+(mode.realDisc()?1:0)),line);
  }
  var trace=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",1,1,0,100);
  trace.trial("F");
  int panel=FrameTrace.PROJECTED|FrameTrace.PRINTED;
  for(int t:new int[]{1,11,181,191}){
   int flags=t==191?panel:t>11?panel|FrameTrace.TRAY|FrameTrace.DISC:panel|FrameTrace.TRAY;
   trace.casePass(false,false,flags);trace.paint(t*1_000_000L);
  }
  String log=trace.summary("DONE");
  check(log.contains("drawPeakUs=170000")&&log.contains("peakFrom=SOLID_PRINT_TRAY peakTo=SOLID_PRINT_TRAY_DISC"),log);
  for(var mode:List.of(CaseTrial.F,CaseTrial.G,CaseTrial.H,CaseTrial.I)){
   var clip=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",2,2,0,100);
   clip.trial(mode.name());
   boolean skip=mode==CaseTrial.I;
   int base=panel|(mode.realTray()?FrameTrace.TRAY:0);
   int path=base|(skip?FrameTrace.BYPASSED:FrameTrace.SUBTRACTED);
   int disc=mode.realDisc()?FrameTrace.DISC:FrameTrace.BLOCK_DISC;
   clip.casePass(false,false,path|FrameTrace.HIDDEN_DISC);clip.paint(1_000_000L);
   clip.casePass(false,false,path|disc);clip.paint(14_000_000L);
   clip.casePass(false,false,base|disc);clip.paint(124_000_000L);
   clip.casePass(false,true,0);clip.paint(134_000_000L);
   var summary=clip.summary("DONE");
   check(summary.contains("trayClipPasses="+(skip?0:2)+" trayBypassPasses="+(skip?2:0)
       +" hiddenDiscPasses=1 blockDiscPasses="+(mode.realDisc()?0:2)
       +" peakClipFrom="+(skip?"BYPASS":"CUT")+" peakClipTo=NONE"),summary);
   var phase=new CasePhaseTrace();
   var wake=new CaseFrameRequest();
   phase.trayFlags(path);
   phase.record("HINGE",1L,10_000_000L,0,0,0,.4f,.45f,0,0,1,1,"FACE","FACE",false,wake);
   phase.trayFlags(base);
   phase.record("HINGE",10_000_001L,110_000_000L,0,0,0,.45f,.49f,0,0,1,1,"FACE","FACE",false,wake);
   var lines=new java.util.ArrayList<String>();
   phase.emit("OPEN","",lines::add);
   check(lines.size()==1&&lines.getFirst().contains("clipFrom="+(skip?"BYPASS":"CUT")+" clipTo=NONE"),"phase clip "+mode);
  }
  for(var mode:List.of(CaseTrial.J,CaseTrial.K,CaseTrial.L)){
   int flag=mode==CaseTrial.J?FrameTrace.CD_SQUARE:mode==CaseTrial.K?FrameTrace.CD_CLIP:FrameTrace.CD_BAKED;
   String face=mode==CaseTrial.J?"SQUARE":mode==CaseTrial.K?"LIVE_CLIP":"BAKED";
   var m=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",4,1,0,100);m.trial(mode.name());
   var phase=new CasePhaseTrace();var wake=new CaseFrameRequest();
   int base=panel|FrameTrace.TRAY|FrameTrace.SUBTRACTED;
   int[] passes={FrameTrace.HIDDEN_DISC,flag|FrameTrace.DISC,FrameTrace.CD_FALLBACK|FrameTrace.DISC,FrameTrace.CD_OTHER};
   long clock=1;
   for(int i=0;i<passes.length;i++){
    long delta=i==1?150_000_000L:10_000_000L;
    int bits=base|passes[i];m.casePass(false,false,bits);m.paint(clock+delta);
    phase.trayFlags(bits);phase.record("HINGE",clock,delta,0,0,0,.38f,.42f,0,0,1,1,"HIDDEN","FACE",false,wake);
    clock+=delta;
   }
   String summary=m.summary("DONE");
   check(summary.contains("squareCdPasses="+(mode==CaseTrial.J?1:0)+" liveClipCdPasses="+(mode==CaseTrial.K?1:0)
       +" bakedCdPasses="+(mode==CaseTrial.L?1:0)+" cdFallbackPasses=1 cdOtherPasses=1 peakCdFrom=HIDDEN peakCdTo="+face),summary);
   var output=new java.util.ArrayList<String>();phase.emit("OPEN","",output::add);
   check(output.size()==1&&output.get(0).contains("clipFrom=CUT clipTo=CUT cdFrom=HIDDEN cdTo="+face),output.toString());
  }
  var all=new FrameTrace("OPEN","JEWEL_CASE","JEWEL",4,1,0,100);
  all.trial("A");
  for(int t:new int[]{1,11,181,191}){
   all.casePass(false,false,0);
   all.cdRaster(t!=1,t==11||t==191);
   all.paint(t*1_000_000L);
  }
  String diagnostic=all.summary("DONE");
  check(diagnostic.contains("cdHitPasses=2 cdDirectPasses=1 peakRasterFrom=HIT peakRasterTo=DIRECT"),diagnostic);
  check(diagnostic.contains("fullPasses=4")&&diagnostic.contains("peakFrom=FULL peakTo=FULL"),diagnostic);
  System.out.println("PASS standard preferences, legacy RC50–60 ignored, live updates, restart, offline A–L, 2 cases, 3 idle routes, rolling and paint counts");
 }
}
