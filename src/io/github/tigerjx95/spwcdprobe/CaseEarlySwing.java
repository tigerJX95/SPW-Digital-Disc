package io.github.tigerjx95.spwcdprobe;

/** Natural hinge intervals. Retain the RC55 4–8% band and separately
 * measure the three GPU study regions and the ENTER travel peak.
 * A viewer travel fraction and a hinge lift are never compared.
 * No snapshots, allocations, per-frame logging or graphics calls here. */
final class CaseEarlySwing {
 static final float EARLY_END=.12f,MID_BEGIN=.28f,MID_END=.38f;
 static final float HALF_BEGIN=.46f,HALF_END=.56f;
 static final float ENTER_BEGIN=.28f,ENTER_END=.44f;
 private static final int LID_SPINE=1,RIM=2,SHADE=4,CD_USED=8,CD_CACHED=16;
 private final long command;
 private final Band legacy,early,mid,half,entry;
 private long previousAt,previousCpu;
 private int previousFlags,previousMask;
 private float previousLift;
 private boolean havePrevious;
 CaseEarlySwing(){this(0);}
 CaseEarlySwing(long command){this(command,false);}
 CaseEarlySwing(long command,boolean entering){
  this.command=command;
  entry=entering?new Band(ENTER_BEGIN,ENTER_END):null;
  legacy=entering?null:new Band(.04f,.08f);
  early=entering?null:new Band(0f,EARLY_END);
  mid=entering?null:new Band(MID_BEGIN,MID_END);
  half=entering?null:new Band(HALF_BEGIN,HALF_END);
 }
 void travel(long now,long cpu,long callback,float travel){
  if(entry==null||!Float.isFinite(travel)||travel<0||travel>1)return;
  entry.observe(now,cpu,callback,travel,0,0);
  havePrevious=true;previousAt=now;previousCpu=cpu;previousLift=travel;
 }
 String enterSummary(boolean interrupted){return entry.summary("CASE_RANGE window=ENTER_LID",interrupted);}

 static boolean lidSpine(JewelCaseHinge.View view){
  for(int i=view.lidStart();i<view.lidEnd();i++)
   if(view.panels().get(i).face()==JewelCaseOrbit.Face.SPINE)return true;
  return false;
 }
 void paint(long now,long cpu,long callback,JewelCaseHinge.View view,boolean rim,boolean shade,int pixels,
            boolean attempted,boolean hit){
  float lift=view.lift();
  if(lift>=HALF_END&&(!havePrevious||previousLift>=HALF_END)){havePrevious=false;return;}
  int flags=(lidSpine(view)?LID_SPINE:0)|(rim?RIM:0)|(shade?SHADE:0)
      |(attempted?CD_USED:0)|(hit?CD_CACHED:0);
  legacy.observe(now,cpu,callback,lift,flags,pixels);
  early.observe(now,cpu,callback,lift,flags,pixels);
  mid.observe(now,cpu,callback,lift,flags,pixels);
  half.observe(now,cpu,callback,lift,flags,pixels);
  havePrevious=true;previousAt=now;previousCpu=cpu;previousLift=lift;
  previousMask=pixels;previousFlags=flags;
 }
 private static String cd(int bits){return (bits&CD_USED)==0?"NONE":(bits&CD_CACHED)!=0?"HIT":"DIRECT";}
 private static int pm(float value){return Math.round(value*1000);}
 String summary(boolean interrupted){return legacy.summary("CASE_EARLY",interrupted);}
 String earlySummary(boolean interrupted){return early.summary("CASE_RANGE window=EARLY",interrupted);}
 String midSummary(boolean interrupted){return mid.summary("CASE_RANGE window=MID",interrupted);}

 String halfSummary(boolean interrupted){return half.summary("CASE_RANGE window=HALF",interrupted);}

 private final class Band {
  final float low,high;
  long peak=-1,host,before,after,begin,end;
  int visits,pairs,fromFlags,toFlags,maskFrom,maskTo;
  float from,to;
  Band(float low,float high){this.low=low;this.high=high;}
  void observe(long now,long cpu,long callback,float lift,int flags,int pixels){
   if(lift>=low&&lift<high)visits++;
   if(!havePrevious||previousLift>=high||lift<low||lift<previousLift||now<=previousAt)return;
   pairs++;
   if(now-previousAt<=peak)return;
   peak=now-previousAt;before=previousCpu;after=cpu;host=callback;
   begin=previousAt;end=now;
   from=previousLift;to=lift;fromFlags=previousFlags;toFlags=flags;
   maskFrom=previousMask;maskTo=pixels;
  }
  String summary(String event,boolean interrupted){
   String head=event+(this==entry?" action=ENTER":" action=OPEN")+" status="+(interrupted?"INTERRUPTED":pairs==0?"NO_PAIR":visits==0?"CROSSED":"OK")
       +" visits="+visits+" intervals="+pairs;
   if(peak<0)return head;
   return head+" fromPm="+pm(from)+" toPm="+pm(to)+" maxGapUs="+peak/1000
      +" beforeGapUs="+before/1000+" afterGapUs="+after/1000+" gapHostCallbackUs="+(host<=0?-1:host/1000)
      +(this==entry?" axis=TRAVEL":" lidSpineFrom="+((fromFlags&LID_SPINE)!=0)+" lidSpineTo="+((toFlags&LID_SPINE)!=0)
      +" rimFrom="+((fromFlags&RIM)!=0)+" rimTo="+((toFlags&RIM)!=0)
      +" shadeFrom="+((fromFlags&SHADE)!=0)+" shadeTo="+((toFlags&SHADE)!=0)
      +" maskFrom="+maskFrom+" maskTo="+maskTo+" cdFrom="+cd(fromFlags)+" cdTo="+cd(toFlags))
      +" fromBp="+Math.round(from*10000)+" toBp="+Math.round(to*10000)
      +" peakStartUs="+(begin-command)/1000+" peakEndUs="+(end-command)/1000;
  }
 }
}
