package io.github.tigerjx95.spwcdprobe;

import java.util.function.Consumer;

/** One bounded record per band. Keep both the pose that was submitted and
 * the one that finally reached Canvas. Times are CPU wall time. A worker
 * observation is neither a duration nor proof that a driver is at fault. */
final class CasePhaseTrace {
 private static final String[] BANDS={"HINGE_START","HINGE_MID","HINGE_OTHER","ALIGN","LIFT","MOVE","FREE","LID","TURN","OTHER"};
 private final Band[] peaks=new Band[BANDS.length];
 private int previousPixels,pixels,previousBudget,budget;
 private boolean wall,previousWall;
 private int strips,layers;
 // Each sampled frame contributes at most once to each counter.
 static final int COVERED=1,SPINE_PRINT=2,TITLE_PRINT=4,SHADOW_CUT=8;
 static final class Swing {
  private int hidden,spines,titles,masks;
  void record(int flags){
   if((flags&COVERED)!=0)hidden++;
   if((flags&SPINE_PRINT)!=0)spines++;
   if((flags&TITLE_PRINT)!=0)titles++;
   if((flags&SHADOW_CUT)!=0)masks++;
  }
  String summary(){
   return " spineHidden="+hidden+" spineReuse="+spines+" titleReuse="+titles+" shadeCut="+masks;
  }
 }
 final Swing swing=new Swing();
 private String fade="NONE",previousFade="NONE";
 void spine(boolean strip){
  if(strip)strips++;else layers++;
  fade=strip?"STRIP":"LAYER";
 }
 String spineSummary(){return " spineStrips="+strips+" spineLayers="+layers;}
 private static final class Band{
  int count,from,to,pixels,nextPixels,budget,nextBudget,clipFrom,clipTo;
  long gap,prev,paint,intervalStart,callback;
  String stage,fromTray,toTray,fromFade,toFade;
  boolean backing,wall,nextWall;
  CaseRenderSample.Observation early,late;
 }
 CasePhaseTrace(){
  for(int i=0;i<peaks.length;i++)peaks[i]=new Band();
 }
 private int previousFlags,currentFlags;
 void trayFlags(int flags){currentFlags=flags;}
 void path(int area,int capacity,boolean rim){
  pixels=area;budget=capacity;wall=rim;
 }
 private static int band(String stage,float lift,float next){
  return switch(stage){
   case "HINGE" -> {
    float mid=(lift+next)*.5f;
    yield mid<=.12f?0:mid>=.38f&&mid<=.55f?1:2;
   }
   case "ALIGN" -> 3;
   case "LIFT" -> 4;
   case "MOVE" -> 5;
   case "FREE" -> 6;
   case "LID" -> 7;
   case "TURN" -> 8;
   default -> 9;
  };
 }
 void record(String stage,long start,long gap,long prev,long paint,long callback,
     float lift,float nextLift,float disc,float nextDisc,float travel,float nextTravel,
     String fromTray,String toTray,boolean backing,CaseFrameRequest wake){
  if(gap>=34_000_000L){
   int id=band(stage,lift,nextLift);
   Band p=peaks[id];
   p.count++;
   if(gap>p.gap){
    p.stage=stage;p.gap=gap;p.prev=prev;p.paint=paint;p.callback=callback;
    p.from=Math.round(1000*(id<3?lift:id<7?disc:travel));
    p.to=Math.round(1000*(id<3?nextLift:id<7?nextDisc:nextTravel));
    p.fromTray=fromTray;p.toTray=toTray;p.backing=backing;
    p.clipFrom=previousFlags;p.clipTo=currentFlags;
    p.pixels=previousPixels;p.nextPixels=pixels;p.budget=previousBudget;p.nextBudget=budget;
    p.wall=previousWall;p.nextWall=wall;
    p.fromFade=previousFade;p.toFade=fade;
    p.intervalStart=start;p.early=wake.firstObservation();p.late=wake.lastObservation();
   }
  }
  previousFlags=currentFlags;currentFlags=0;
  previousPixels=pixels;previousBudget=budget;previousWall=wall;
  pixels=budget=0;wall=false;
  previousFade=fade;fade="NONE";
 }
 private static String render(CaseRenderSample.Observation sample,long start,String prefix){
  return sample==null?"":" "+prefix+"Phase="+sample.phase()+" "+prefix+"AtUs="+(sample.start()-start)/1000
       +" "+prefix+"CostUs="+(sample.finish()-sample.start())/1000;
 }
 void emit(String action,String context,Consumer<String> write){
  for(int i=0;i<peaks.length;i++){
   Band p=peaks[i];
   if(p.count==0)continue;
   write.accept("CASE_PHASE action="+action+" band="+BANDS[i]+" gapStage="+p.stage+" slowCount="+p.count
      +" maxGapUs="+p.gap/1000+" fromPm="+p.from+" toPm="+p.to
      +" beforeGapUs="+p.prev/1000+" afterGapUs="+p.paint/1000
      +" gapHostCallbackUs="+(p.callback==0?-1:p.callback/1000)
      +" gapTrayFrom="+p.fromTray+" gapTrayTo="+p.toTray+" cached="+p.backing
      +((p.clipFrom|p.clipTo)==0?"":" clipFrom="+FrameTrace.clipState(p.clipFrom)+" clipTo="+FrameTrace.clipState(p.clipTo))
      +(((p.clipFrom|p.clipTo)&FrameTrace.CD_FLAGS)==0?"":" cdFrom="+FrameTrace.cdState(p.clipFrom)+" cdTo="+FrameTrace.cdState(p.clipTo))
      +(p.budget+p.nextBudget==0?"":" maskPx="+p.pixels+" maskCap="+p.budget+" nextPx="+p.nextPixels+" nextCap="+p.nextBudget)
      +(i<4||i>6?"":" rim="+p.wall+" nextRim="+p.nextWall)
      +("ENTER".equals(action)&&"LID".equals(p.stage)?" spineFrom="+p.fromFade+" spineTo="+p.toFade:"")
      +render(p.early,p.intervalStart,"render")+render(p.late,p.intervalStart,"late")+context);
  }
 }
}
