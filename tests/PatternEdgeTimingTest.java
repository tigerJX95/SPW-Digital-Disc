package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Synthetic callback and Canvas times. Only the existing wall clock advances. */
public final class PatternEdgeTimingTest {
 private static final long US=1000;
 private static void paint(JewelCaseOrbit.Timing t,long us,String tray,int lift,boolean strip){
  t.tray(tray);
  if(strip)t.paintedEdge("AMBER",true);
  t.paint(us*US,310*US,"HINGE",1,lift*.001f);
 }
 private static void face(JewelCaseOrbit.Timing t,long us,int lift,boolean swing){
  t.paintedFace("AMBER",swing?DiscSurfaceRaster.PatternPass.SWING:DiscSurfaceRaster.PatternPass.FULL);
  paint(t,us,"FACE",lift,false);
 }
 private static void faceIntervals(){
  var t=new JewelCaseOrbit.Timing("OPEN",US);
  paint(t,10001,"EDGE",356,true);
  t.hostCallback(19501*US);
  face(t,20452,376,true);
  t.hostCallback(514526*US);
  face(t,516836,395,true);
  face(t,526836,895,true);
  check(!t.restoredFace(),"still swinging");
  face(t,538836,1000,false);
  var line=t.faceSummary(false);
  check(line.contains("faceDraws=4 painted=AMBER swingDraws=3 firstPm=376 enterUs=10451 nextUs=496384"),line);
  check(line.endsWith("peakUs=496384 hostUs=495025 fromPm=376 toPm=395 restoreUs=12000"),line);
  check(t.restoredFace(),"first restored guard");
  face(t,1038836,1000,false);
  check(!t.restoredFace()&&t.faceSummary(false).contains("peakUs=500000")&&t.faceSummary(false).endsWith("restoreUs=12000"),"one endpoint only");
  var c=new JewelCaseOrbit.Timing("CLOSE",US,1,1);
  face(c,10001,1000,false);
  face(c,20001,880,true);
  check(!c.restoredFace()&&c.faceSummary(true).contains("end=INTERRUPTED faceDraws=2"),"reverse");
  var broken=new JewelCaseOrbit.Timing("OPEN",US);
  face(broken,10001,450,true);paint(broken,20001,"HIDDEN",470,false);
  face(broken,520001,1000,false);
  check(!broken.restoredFace()&&broken.faceSummary(false).contains("nextUs=-1 peakUs=-1"),"never bridge an obscured frame");
  var tail=new JewelCaseOrbit.FaceTail();
  tail.arm(4,538836*US);
  check(tail.take(4,1038836*US,true)==500000&&!tail.pending(),"passive observation after opening");
  check(tail.take(4,1048836*US,true)==-1,"cannot repeat");
  tail.arm(4,US);check(tail.take(5,12001*US,true)==-1,"another action");
  tail.arm(4,US);check(tail.take(4,12001*US,false)==-1,"another view");
  tail.arm(4,US);check(tail.take(4,3000001*US,true)==-1,"idle exclusion");
  tail.arm(4,US);tail.clear();check(!tail.pending(),"interrupted");
  System.out.println("PASS first face pair, independent peak and callback, restored guard and one subsequent draw, interruption and idle");
 }
 public static void main(String[] args){
  faceIntervals();
  var t=new JewelCaseOrbit.Timing("OPEN",US);
  paint(t,800001,"HIDDEN",276,false);
  t.hostCallback(809001*US);
  paint(t,810001,"EDGE",294,true);
  t.hostCallback(1294103*US);
  paint(t,1296107,"EDGE",312,true);
  t.hostCallback(1304103*US);
  paint(t,1306107,"EDGE",330,true);
  paint(t,1322107,"FACE",388,false);
  paint(t,1452107,"FACE",406,false);
  paint(t,1652107,"FACE",424,false);
  check(t.faceSummary(false)==null,"do not count unpatterned faces");
  var line=t.edgeSummary(false);
  check(line.contains("action=OPEN end=DONE edgeDraws=3 painted=AMBER patternDraws=3 stripDraws=3"),line);
  check(line.contains("firstPm=294 enterUs=10000 insideUs=486106 hostUs=485102 fromPm=294 toPm=312"),line);
  check(line.endsWith("leaveUs=16000 nextUs=130000"),line);
  check(t.completed(false).contains("maxGapUs=800000"),"preserve the larger unrelated peak");
  var close=new JewelCaseOrbit.Timing("CLOSE",US,1,1);
  paint(close,10001,"FACE",410,false);
  close.paintedEdge("INK",false);
  paint(close,21001,"EDGE",370,false);
  paint(close,30001,"HIDDEN",282,false);
  var reverse=close.edgeSummary(true);
  check(reverse.contains("action=CLOSE end=INTERRUPTED edgeDraws=1 painted=INK patternDraws=1 stripDraws=0"),reverse);
  check(reverse.endsWith("enterUs=11000 insideUs=-1 hostUs=-1 leaveUs=9000 nextUs=-1"),reverse);
  var fast=new JewelCaseOrbit.Timing("OPEN",US);
  paint(fast,10001,"EDGE",315,false);
  paint(fast,18001,"EDGE",330,false);
  var plain=fast.edgeSummary(false);
  check(plain.contains("painted=NONE patternDraws=0 stripDraws=0")&&plain.contains("enterUs=-1 insideUs=8000"),plain);
  check(fast.completed(false).startsWith("ORBIT_OK"),"ordinary timing still emitted");
  var exit=new JewelCaseOrbit.Timing("EXIT",US);
  paint(exit,32001,"EDGE",300,true);
  check(exit.edgeSummary(false)==null&&new JewelCaseOrbit.Timing("OPEN",US).edgeSummary(false)==null,"unrelated actions");
  System.out.println("PASS isolated edge gap, independent host cadence, exit and following frame, interrupted close and unpatterned paths");
 }
}
