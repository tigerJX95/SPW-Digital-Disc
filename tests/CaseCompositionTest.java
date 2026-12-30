package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;
import java.util.ArrayList;
import javax.swing.SwingUtilities;

public final class CaseCompositionTest {
 private static final long MS=1_000_000;
 public static final class Preference {
  public static final Preference INSTANCE=new Preference();
  private int reads;
  private boolean fail,enabled;
  public boolean getDynamicFlowingLight(){
   reads++;
   if(fail)throw new IllegalStateException("sensitive host detail");
   return enabled;
  }
 }
 static void flow()throws Exception{
  var pref=Preference.INSTANCE;
  var binding=CaseFlowLight.bind(Preference.class);
  check("UNKNOWN".equals(binding.setting())&&pref.reads==0,"no worker read");
  check(CaseFlowLight.bind(Object.class)==CaseFlowLight.NONE,"optional binding");
  SwingUtilities.invokeAndWait(()->{
   check("OFF".equals(binding.setting()),"off");
   pref.enabled=true;
   check("ON".equals(binding.setting()),"read once on the next action");
   pref.fail=true;
   check("UNKNOWN".equals(binding.setting())&&pref.reads==3,"error isolation");
  });
  System.out.println("PASS read-only flow ON, OFF, UNKNOWN and no off-EDT read");
 }
 static void retries(){
  for(boolean ok:new boolean[]{true,false}){
   var t=new JewelCaseOrbit.Timing("TAKE",MS);
   t.discUpdated(37*MS);
   check(t.needsRedraw(37*MS)&&t.tryWake(37*MS,34*MS),"first node request");
   t.wake.result(ok);
   int sent=1;
   for(int at=53;at<=225;at+=16){
    if(t.needsRedraw(at*MS))sent++;
    check(!t.tryWake(at*MS,34*MS),"no second Skia request");
   }
   check(sent==(ok?2:4),"same pose watchdog and failed wake "+sent);
   check(t.context().contains("drawMerged="+(ok?2:0)),"counter");
   t.paint(227*MS,900_000,"FREE");
   check(!t.wake.awaitingPaint()&&t.needsRedraw(228*MS),"fresh draw");
  }
  var t=new JewelCaseOrbit.Timing("OPEN",MS);
  t.updated(38*MS);
  check(t.needsRedraw(38*MS)&&t.tryWake(38*MS,34*MS),"bridge");
  t.wake.result(true);t.updated(64*MS);
  check(t.needsRedraw(73*MS),"new pose not merged");
  t.nodeUnavailable();
  check(t.needsRedraw(108*MS),"retry missing Compose node");
  System.out.println("PASS 226 ms same-pose replay, 4 to 2 retries, original fallback, watchdog and fresh poses");
 }
 static void observations()throws Exception{
  var r=new CaseFrameRequest();
  check(r.due(39*MS,MS,36*MS,34*MS),"late");
  r.result(true);
  var api=CaseFrameRequest.class.getDeclaredField("api");
  api.setAccessible(true);api.set(r,"DIRECT3D");
  r.due(63*MS,MS,36*MS,34*MS);
  check(!r.shouldSampleTail(128*MS,MS)&&r.shouldSampleTail(134*MS,MS),"no closely spaced probes");
  r.due(134*MS,MS,36*MS,34*MS);
  check(!r.shouldSampleTail(205*MS,MS),"only once");
  r.painted(MS,227*MS,true);
  check(!r.shouldSampleTail(300*MS,MS)&&r.lastObservation()==null,"discard out-of-window probes");
  System.out.println("PASS early and late observation gates");
 }
 static void bands(){
  var t=new JewelCaseOrbit.Timing("TAKE",MS,1,.017f,0);
  t.flow("OFF");
  t.tray("HIDDEN");t.phases.path(6200,24000,false);
  t.paint(84*MS,1_000_000,"HINGE",1,.078f,0,false);
  t.tray("HIDDEN");t.phases.path(6400,24000,false);
  t.paint(125*MS,500_000,"HINGE",1,.1f,0,false);
  t.tray("FACE");
  t.paint(138*MS,200_000,"HINGE",1,.436f,0,false);
  t.tray("FACE");
  t.paint(198*MS,200_000,"HINGE",1,.476f,0,false);
  t.tray("LOOSE");t.phases.path(0,0,true);
  t.paint(210*MS,230_000,"FREE",1,1,.886f,false);
  t.tray("LOOSE");t.phases.path(0,0,true);
  t.paint(437*MS,210_000,"FREE",1,1,.908f,false);
  var lines=new ArrayList<String>();
  t.emitPhases(" packaging=GATEFOLD pattern=MARBLE",lines::add);
  check(lines.size()==3&&lines.get(0).contains("slowCount=2 maxGapUs=83000 fromPm=17 toPm=78"),"separate start");
  check(lines.get(0).contains("nextPx=6200 nextCap=24000")&&lines.get(1).contains("band=HINGE_MID"),"mask and mid");
  check(lines.get(2).contains("fromPm=886 toPm=908")&&lines.get(2).contains("rim=true nextRim=true"),"loose path");
  for(String s:lines)check(s.contains("flow=OFF")&&s.length()<512,"bounded event");
  String line=t.completed(false)+t.context()+" packaging=GATEFOLD pattern=MARBLE";
  check(line.length()<1536&&line.contains("maxGapUs=227000 gapStage=FREE"),"denominator preserved");
  System.out.println("PASS separate early hinge, mid hinge and free-disc peaks, bounded summaries");
 }
 static void releasedDisc(){
  // The closed-case route resets to the front view after parking the case.
  // These samples straddle two stalls. None switches the rim or case pass.
  for(float position:new float[]{.886f,.893f,.908f,.915f}){
   var f=JewelCaseDisc.flight(position);
   var mesh=JewelCaseDisc.mesh(f.pose(),.008*f.lift());
   check(f.caseAlpha()==0&&mesh.arcLength()==0&&!mesh.edgeOnly()&&!mesh.back(),"default late geometry");
   check(Math.round(91*f.lift()*(1-f.move()))>0&&Math.round(70*f.move())>0,"both shadows live");
  }
  System.out.println("PASS 88.6 to 91.5 percent, no case/rim pass switch on the parked front view");
 }
 public static void main(String[] args)throws Exception{flow();retries();observations();bands();releasedDisc();}
}
