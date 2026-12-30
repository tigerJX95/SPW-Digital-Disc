package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import java.util.ArrayList;
import java.util.List;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.TransitionWarmup.Page.*;

/** Required even on build machines without the native Skiko library. */
public final class SecondaryWarmupTest {
 static final long MS=1_000_000L;
 static void set(Object frame,String field,Object v)throws Exception{
  var f=frame.getClass().getDeclaredField(field);f.setAccessible(true);f.set(frame,v);
 }
 static TransitionWarmup.Page page(JewelCaseDiscTest.Player p,long now)throws Exception{
  return (TransitionWarmup.Page)method(p.type,"warmPage",long.class).invoke(p.frame,now);
 }
 @SuppressWarnings("unchecked")
 static void route(DiscSettings.Packaging box,boolean bar,DiscSpeed speed)throws Exception{
  var p=new JewelCaseDiscTest.Player();
  Object f=p.frame;
  var motion=(DiscTransition)value(f,"motion");
  set(f,"casePackaging",box);set(f,"secondary",true);set(f,"suppressionApplied",true);
  ((MutableState<Boolean>)value(f,"ready")).setValue(true);
  motion.setSpeed(speed);
  if(bar)motion.enterFromPlaybackBar();else motion.enter();
  long now=1000*MS;
  check(page(p,now)==(box==JEWEL?ENTERING:null),"start on entry without a hover");
  motion.ready(now);
  for(int i=0;i<200&&motion.entryAnimating();i++){
   check(page(p,now)==(box==JEWEL?ENTERING:null),"no replay in opening");
   now+=10*MS;motion.tickEntryFrame(now,true,now);
  }
  check(motion.phase()==DiscTransition.Phase.OPEN,"ready");
  check(page(p,now)==(box==JEWEL?SECONDARY:null),"secondary readiness");
  set(f,"windowHeld",true);check(page(p,now)==null,"hidden");
  set(f,"windowHeld",false);set(f,"suppressionApplied",false);check(page(p,now)==null,"no ownership");
  set(f,"suppressionApplied",true);
  p.show(true);
  check(p.time()!=0&&page(p,now)==null,"first click immediately starts the transition");
  p.settle();
  method(p.type,"observeIdlePose",long.class).invoke(f,now);
  check(page(p,now+500*MS)==VIEWER,"resume in closed viewer");
  var trace=method(p.type,"gestureStage",OrbitGestures.Stage.class);
  trace.invoke(f,OrbitGestures.Stage.PRESS);
  check(page(p,now+600*MS)==null,"do not replay while the user is holding the mouse");
  trace.invoke(f,OrbitGestures.Stage.RELEASE);
  check(page(p,now+700*MS)==VIEWER,"released press permits idle work");
  trace.invoke(f,OrbitGestures.Stage.PRESS);
  trace.invoke(f,OrbitGestures.Stage.CANCEL);
  check(page(p,now+800*MS)==VIEWER,"cancelled drag cannot block further warmup");
  p.action("toggleHinge");p.settle();p.action("toggleHinge");p.settle();
  method(p.type,"observeIdlePose",long.class).invoke(f,now);
  check(page(p,now+5000*MS)==(box==JEWEL?null:VIEWER),"no clear-case replay between consecutive opens");
  p.show(false);p.settle();p.show(true);p.settle();
  method(p.type,"observeIdlePose",long.class).invoke(f,now);
  check(page(p,now+1000*MS)==VIEWER,"new viewer visit");
  p.input(p.pose().drag(3,1,300));
  method(p.type,"observeIdlePose",long.class).invoke(f,now);
  check(page(p,now+1500*MS)==(box==JEWEL?null:VIEWER),"no replay between short drags");
  p.show(false);check(page(p,now)==null,"exit guard");p.settle();
  motion.close(now,()->{});
  check(page(p,now)==null,"no tickets on return");
 }
 // Guard the compiled entry hook as well as the scheduler. A test of the
 // scheduler alone would still pass if it was only reached by mouse movement.
 static void wiring()throws Exception{
  var calls=new ArrayList<String>();
  try(var code=CdPageProbePlugin.class.getResourceAsStream("CdPageProbePlugin$Frame.class")){
   new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int flags,String name,String desc,String sig,String[] errors){
     if(!List.of("syncVisibility","startBookletWarmup","showOrbit","requestOrbitFrames","stopViewerWarmup").contains(name))return null;
     return new MethodVisitor(Opcodes.ASM9){
      @Override public void visitMethodInsn(int opcode,String owner,String method,String type,boolean itf){
       calls.add(name+"."+method);
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  check(calls.contains("requestOrbitFrames.stopViewerWarmup")&&calls.contains("stopViewerWarmup.withdraw"),"withdraw on action");
  check(calls.contains("syncVisibility.enterMotion")&&calls.indexOf("syncVisibility.startBookletWarmup")>
        calls.indexOf("syncVisibility.enterMotion")&&calls.contains("startBookletWarmup.scheduleSample"),"preheat from secondary entry");
  check(calls.contains("showOrbit.withdraw")&&calls.indexOf("showOrbit.withdraw")<calls.indexOf("showOrbit.foldViewer"),
        "withdraw before viewer transition");
  calls.clear();
  try(var code=CdPageProbePlugin.class.getResourceAsStream("CdPageProbePlugin.class")){
   new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int flags,String name,String desc,String sig,String[] errors){
     return new MethodVisitor(Opcodes.ASM9){
      @Override public void visitMethodInsn(int op,String owner,String method,String sig,boolean itf){
       if(method.equals("prepareGpuDiagnostics")||owner.endsWith("/CaseGpuMeter")&&method.equals("create"))
        calls.add(name+"."+method);
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  check(calls.contains("observeSources.prepareGpuDiagnostics")&&calls.contains("prepareGpuDiagnostics.create")
       &&calls.stream().allMatch(c->c.equals("observeSources.prepareGpuDiagnostics")||c.equals("prepareGpuDiagnostics.create")),
       "GPU startup outside first paint "+calls);
 }
 static void hinge(float side,float size,float lift,JewelCaseOrbit.Face expected,boolean trimmed){
  var v=JewelCaseHinge.assemble(JewelCaseOrbit.HOME,lift,0);
  boolean found=false,base=false;
  var cut=new JewelCaseHinge.TrayOcclusion();
  for(int i=0;i<v.panels().size();i++){
   var panel=v.panels().get(i);
   if(v.lid(i)){found|=panel.face()==expected;continue;}
   if(panel.face()!=JewelCaseOrbit.Face.FRONT)continue;
   base=true;
   boolean clip=cut.project(v,i,side,size,false);
   check(clip==trimmed&&cut.hasCut==trimmed,"simulated tray coverage "+lift);
   if(clip)check(!cut.coversDisc(panel,side,size)&&cut.coversSpine(panel,side,size),"still hiding the spine");
  }
  check(base&&found&&v.swinging(),"missing tray or expected lid "+expected);
 }
 static void order(){
  for(var pair:new float[][]{{320,246.4f},{630.96f,350},{630.96f,470},{630.96f,590}}){
   hinge(pair[0],pair[1],.462f,JewelCaseOrbit.Face.FRONT,true);
   hinge(pair[0],pair[1],TransitionSamples.REVEAL_LIFT,JewelCaseOrbit.Face.FRONT,false);
   hinge(pair[0],pair[1],TransitionSamples.INSIDE_LIFT,JewelCaseOrbit.Face.BACK,false);
  }
  for(float point:new float[]{TransitionSamples.EARLY_BEFORE,TransitionSamples.EARLY_AFTER}){
   var view=JewelCaseHinge.assemble(JewelCaseOrbit.HOME,point,0);
   boolean lidSpine=view.panels().subList(view.lidStart(),view.lidEnd()).stream().anyMatch(p->p.face()==JewelCaseOrbit.Face.SPINE);
   check(lidSpine==(point==TransitionSamples.EARLY_BEFORE)&&point>=.04f&&point<=.08f,"early hinge boundary");
  }
  var key=new TransitionWarmup.Key(JEWEL,true);
  int n=TransitionSamples.countFor(key);
  check(n==14&&TransitionSamples.countFor(new TransitionWarmup.Key(GATEFOLD,true))==8,"per-package coverage");
  check(TransitionSamples.countFor(new TransitionWarmup.Key(null,true))==1,"rolling");
  for(int mask=0;mask<(1<<n)-1;mask++){
   int viewer=TransitionSamples.next(mask,key,VIEWER);
   check(viewer>=0&&viewer<n&&(mask&(1<<viewer))==0,"never repeat a viewer sample");
   int primary=TransitionSamples.next(mask,key,PRIMARY);
   check(primary>=0&&primary<n&&(mask&(1<<primary))==0,"never repeat a primary sample");
   for(var step:List.of(TransitionSamples.Step.ENTRY,TransitionSamples.Step.EARLY_050,TransitionSamples.Step.EARLY_075,
       TransitionSamples.Step.EDGE,TransitionSamples.Step.CLOSED,TransitionSamples.Step.LATCH)){
    if((mask&step.bit())==0){check(primary==step.ordinal(),"primary order");break;}
   }
   for(var step:List.of(TransitionSamples.Step.EARLY_050,TransitionSamples.Step.EARLY_075,TransitionSamples.Step.EDGE,
       TransitionSamples.Step.CLOSED,TransitionSamples.Step.REVEAL,TransitionSamples.Step.INSIDE,TransitionSamples.Step.FACE)){
    if((mask&step.bit())==0){check(viewer==step.ordinal(),"closed viewer order");break;}
   }
   int i=TransitionSamples.next(mask,key,SECONDARY);
   check(i>=0&&i<n&&(mask&(1<<i))==0,"never repeat a submitted pose");
   for(var step:List.of(TransitionSamples.Step.FRONT,TransitionSamples.Step.BAND,TransitionSamples.Step.TURN)){
    if((mask&step.bit())==0){check(i==step.ordinal(),"critical poses first");break;}
   }
  }
  var cd=new TransitionWarmup.Key(JEWEL,false);
  int plan=TransitionSamples.plan(cd);
  check(Integer.bitCount(plan)==11&&(plan&(TransitionSamples.Step.EDGE.bit()
      |TransitionSamples.Step.EARLY_050.bit()|TransitionSamples.Step.EARLY_075.bit()))==0,"generated CD plan");
  check(TransitionSamples.plan(cd.forReel())==16383&&TransitionSamples.plan(cd.withLocalDisc())==16383,
      "local and reel routes keep all samples");
  int checked=0;
  for(int mask=0;mask<plan;mask++)if((mask&~plan)==0){
   for(var page:List.of(PRIMARY,VIEWER,SECONDARY)){
    int pending=plan&~mask;
    int i=TransitionSamples.next(mask,cd,page);
    check((pending&(1<<i))!=0,"resume only a real pending CD sample");
   }
   checked++;
  }
  check(checked==2047,"all partial generated-CD masks");
  var latch=JewelCaseOrbit.Closing.at(TransitionSamples.LATCH_TRAVEL,320,246,160);
  var front=JewelCaseOrbit.Closing.at(TransitionSamples.FRONT_TRAVEL,320,246,160);
  var band=JewelCaseOrbit.Closing.at(TransitionSamples.BAND_TRAVEL,320,246,160);
  check(latch.progress()>.5f&&front.progress()<.5f&&band.progress()<front.progress(),"both sides of turnover");
  check(Math.cos(Math.PI*front.progress())<=.25&&Math.cos(Math.PI*band.progress())>.25
        &&320*Math.min(band.scaleX(),band.scaleY())>=192,"both front reflection paths");
  check(TransitionSamples.TURN_TRAVEL>JewelCaseOrbit.LATCH_POINT,"viewer turn");
 }
 static void deferred(){
  var tasks=new ArrayList<Runnable>();
  try(var warm=new TransitionWarmup(s->{})){
   var key=new TransitionWarmup.Key(JEWEL,false);
   var paper=new TransitionWarmup.Key(GATEFOLD,false);
   for(var page:List.of(ENTERING,SECONDARY))
    check(warm.idle(paper,MS,()->true,tasks::add,page)==0&&tasks.isEmpty(),"paper opt-out");
   for(int i=0;i<12;i++)
    check(warm.idle(key,(1+i*100)*MS,()->true,tasks::add,ENTERING)==0,"record only");
   check(tasks.size()==1,"only one worker for an entire entry");
   check(warm.idle(key,1600*MS,()->true,tasks::add,SECONDARY)==0,"unfinished recording cannot hold the caller");
   check(warm.progress(key).contains("warm=0/11"),"queued is not submitted");
  }
  tasks.getFirst().run(); // Cancelled jobs must not try to load Skiko.
 }
 static void comparePolicies()throws Exception{
  String replay="spw.digitaldisc.rc37Replay", light="spw.digitaldisc.shareCaseLight";
  String oldReplay=System.clearProperty(replay), oldLight=System.clearProperty(light);
  try{
   for(int mode=0;mode<4;mode++){
    if(mode==0){System.clearProperty(replay);System.clearProperty(light);}
    else{System.setProperty(replay,""+((mode&1)!=0));System.setProperty(light,""+((mode&2)!=0));}
    var player=new JewelCaseDiscTest.Player();
    var plugin=value(player.frame,"this$0");
    var w=(TransitionWarmup)value(plugin,"firstUse");
    check(w.canReplay(PRIMARY)&&w.canReplay(VIEWER)&&!w.canReplay(ENTERING),"unchanged pages");
    check(w.canReplay(SECONDARY)==((mode&1)!=0),"secondary policy");
    check(w.secondaryMode().equals((mode&1)==0?"RECORD_ONLY":"REPLAY"),"secondary diagnostic");
    check((boolean)value(plugin,"shareCaseLight")==((mode&2)!=0),"independent texture policy");
    var state=(String)method(player.type,"warmState").invoke(player.frame);
    check(state.contains("warmScope=WINDOW")&&state.contains("pageSubmits=0")&&state.contains("secondary="+w.secondaryMode()),"separate window/page markers");
   }
  }finally{
   if(oldReplay!=null)System.setProperty(replay,oldReplay);else System.clearProperty(replay);
   if(oldLight!=null)System.setProperty(light,oldLight);else System.clearProperty(light);
  }
  System.out.println("PASS default record only, independent RC37 replay and static light switches, window and page diagnostics");
 }
 public static void main(String...args)throws Exception{
  wiring();order();deferred();comparePolicies();
  for(var box:List.of(JEWEL,GATEFOLD))for(boolean bar:new boolean[]{true,false})
   for(var speed:DiscSpeed.values())route(box,bar,speed);
  System.out.println("PASS 12 entry paths, 16383 full-plan and 2047 generated-CD partial masks, hidden and return guards, deferred worker, immediate click");
 }
}
