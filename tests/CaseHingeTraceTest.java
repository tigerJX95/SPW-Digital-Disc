package io.github.tigerjx95.spwcdprobe;

import java.util.ArrayList;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.CaseHingeTrace.*;

public final class CaseHingeTraceTest {
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private static void geometry(){
  // Snapshot the home pose only in this test. Production observes the chosen
  // pose and actual renderer, including arbitrary drags and wheel zoom.
  for(int size:new int[]{256,320,414,480,591,631}){
   var proj=new JewelCaseHinge.Projection();var cut=new JewelCaseHinge.TrayOcclusion();
   int lastGlass=-1,lastTray=-1,lastFront=-1,firstInside=-1,lastHidden=-1;
   for(int i=0;i<=10000;i++){
    var v=proj.at(HOME,i/10000f);
    for(int j=0;j<v.panels().size();j++){
     var p=v.panels().get(j);
     if(v.lid(j)){
      if(p.face()==Face.FRONT){
       lastFront=i;
       if(p.normal().z()>.65)lastGlass=i;
       int width=span(p,size);
       check(width>=0&&width<2*size*1000,"bad projected width");
       if(i==5071)check(width>0&&width<1000,"subpixel front");
      }
      if(p.face()==Face.BACK&&firstInside<0)firstInside=i;
     }else if(p.face()==Face.FRONT&&cut.project(v,j,630.96f,size)){
      if(cut.hasCut)lastTray=i;
      if(cut.coversDisc(p,630.96f,size))lastHidden=i;
     }
    }
   }
   check(lastFront==5071&&firstInside==5082,"an edge-only pose separates front and insert");
   check(lastGlass==3838&&lastTray>=4794&&lastTray<=4809,"independent cover and tray cutoffs");
   check(lastHidden>=2895&&lastHidden<=2946,"the mounted disc is already exposed near 31%");
  }
  var front=new Panel(Face.FRONT,new Point(0,0,0),new Point(.8,.6,0),new Point(-.6,.8,0));
  check(span(front,435.5f)==435500,"rotated screen basis");
  for(var pose:java.util.List.of(HOME,HOME.rotate(.31,-.4),HOME.rotate(.1,.8))){
   var v=JewelCaseHinge.assemble(pose,.5077f,0);
   for(int i=v.lidStart();i<v.lidEnd();i++){
    var p=v.panels().get(i);
    if(p.face()!=Face.FRONT&&p.face()!=Face.BACK)continue;
    check(pose!=HOME&&span(p,414)>50000,"a rotated case must not be forced edge-on");
   }
  }
 }
 static void draw(CaseHingeTrace t,long us,int bp,int flags){
  var v=JewelCaseHinge.assemble(HOME,bp/10000f,0);
  t.paint(1000000L+us*1000,529000,65405000,v,414,flags,true,CasePhaseTrace.SHADOW_CUT,"FACE",true,true);
 }
 public static void main(String[] args){
  geometry();
  var trace=new CaseHingeTrace(1000000,CaseTrial.A);
  draw(trace,460914,4840,FRONT|LIGHT);
  draw(trace,470914,4898,FRONT|LIGHT);
  draw(trace,536425,5077,0);
  draw(trace,546650,5267,INSIDE|INNER_CACHE);
  draw(trace,556750,5435,INSIDE|INNER_CACHE);
  draw(trace,590750,5623,INSIDE|INNER_CACHE);
  var lines=new ArrayList<String>();trace.emit(false," lidId=4",lines::add);
  check(lines.size()==3,"two switches and one stable slow pair");
  String first=lines.getFirst();
  check(first.contains("reason=BOTH")&&first.contains("faceFrom=FRONT")&&first.contains("rimFrom=MESH")
      &&first.contains("faceTo=EDGE spanMilliPxTo=-1 rimTo=NA")&&first.contains("prevGapUs=10000 nextGapUs=10225")
      &&first.contains("peakStartUs=470914 peakEndUs=536425")&&first.endsWith("lidId=4"),first);
  check(lines.get(1).contains("reason=SWITCH")&&lines.get(1).contains("faceTo=INSIDE")
      &&lines.get(1).contains("innerCacheTo=true")&&lines.get(1).contains("prevGapUs=65511"),"fast pair after gap");
  check(lines.getLast().contains("reason=SLOW")&&lines.getLast().contains("maxGapUs=34000")
      &&lines.getLast().contains("nextGapUs=-1"),"inclusive threshold, no made-up next draw");
  trace=new CaseHingeTrace(1000000,CaseTrial.B);
  draw(trace,50,3800,FRONT|GLASS_CUT);
  draw(trace,20,3850,FRONT);
  draw(trace,30,3000,FRONT);
  lines.clear();trace.emit(false,"",lines::add);check(lines.isEmpty(),"no reversed or negative pairs");
  for(int i=1;i<=LIMIT+3;i++)draw(trace,30+40000L*i,3000+i,FRONT);
  lines.clear();trace.emit(true,"",lines::add);
  check(lines.size()==LIMIT&&lines.stream().allMatch(s->s.contains("status=INTERRUPTED trial=B")
      &&s.contains("omitted=3")&&s.length()<1250),"cap and interruptions");
  System.out.println("PASS RC59 home geometry at six sizes, honest edge-only poses, adjacent slow/fast pairs and bounded traces");
 }
}
