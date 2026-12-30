package io.github.tigerjx95.spwcdprobe;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static io.github.tigerjx95.spwcdprobe.CaseGpuMeter.*;

/** No Windows provider, native graphics context or on-screen clock required. */
public final class CaseEarlyTraceTest {
 private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 private static void drawn(CaseEarlySwing s,long t,float lift,long gap){
  s.paint(t*1000,600_000,gap*1000,JewelCaseHinge.assemble(JewelCaseOrbit.HOME,lift,0),true,true,5476,false,false);
 }
 private static void replay(){
  var s=new CaseEarlySwing();
  drawn(s,0,.015f,0);drawn(s,10000,.028f,10000);
  drawn(s,20200,.046f,10200);drawn(s,123919,.063f,103252);
  drawn(s,134000,.079f,10000);drawn(s,144000,.10f,10000);
  drawn(s,344000,.42f,200000); // must not replace the early peak
  String r=s.summary(false);
  check(r.contains("status=OK visits=3 intervals=4 fromPm=46 toPm=63 maxGapUs=103719")
      &&r.contains("gapHostCallbackUs=103252 lidSpineFrom=true lidSpineTo=true")
      &&r.contains("cdFrom=NONE cdTo=NONE")&&s.summary(true).contains("INTERRUPTED"),r);
  s=new CaseEarlySwing();drawn(s,0,.061f,0);drawn(s,145713,.079f,145181);
  check(s.summary(false).contains("lidSpineFrom=true lidSpineTo=false"),s.summary(false));
  s=new CaseEarlySwing();drawn(s,1000,.02f,0);drawn(s,8000,.11f,7000);
  check(s.summary(false).contains("status=CROSSED visits=0 intervals=1"),s.summary(false));
  s=new CaseEarlySwing();drawn(s,1000,.5f,0);drawn(s,4000,.7f,3000);
  check(s.summary(false).contains("NO_PAIR"),"partial open");
  s=new CaseEarlySwing();drawn(s,0,.04f,0);drawn(s,9977,.08f,9900);
  check(s.summary(false).contains("maxGapUs=9977"),"fast interval missing");
  // RC55 rounded a pose just below 4% to 40 per mille. The narrow
  // band missed the 106643 us gap. It must be captured in the wide band.
  s=new CaseEarlySwing(1_000_000L);
  drawn(s,2000,.022f,0);drawn(s,108643,.0398f,107190);
  drawn(s,121536,.064f,13232);drawn(s,131748,.082f,10130);drawn(s,152000,.125f,20252);
  drawn(s,223000,.278f,71000);drawn(s,234000,.295f,11000);drawn(s,244000,.312f,10000);
  drawn(s,344027,.33f,99940);drawn(s,355000,.365f,10973);drawn(s,370000,.393f,15000);
  drawn(s,640000,.9f,270000);
  check(s.summary(false).contains("maxGapUs=12893"),"legacy 4-8 regression");
  String early=s.earlySummary(false),mid=s.midSummary(false);
  check(early.contains("window=EARLY")&&early.contains("fromPm=22 toPm=40 maxGapUs=106643")
    &&early.contains("fromBp=220 toBp=398 peakStartUs=1000 peakEndUs=107643"),early);
  check(mid.contains("window=MID")&&mid.contains("fromPm=312 toPm=330 maxGapUs=100027")
    &&mid.contains("peakStartUs=243000 peakEndUs=343027")&&s.midSummary(true).contains("INTERRUPTED"),mid);
  s=new CaseEarlySwing();
  drawn(s,0,.26f,0);drawn(s,120000,.4f,120000);
  check(s.midSummary(false).contains("CROSSED")&&s.earlySummary(false).contains("NO_PAIR"),"skipped windows");
  drawn(s,180000,.60f,60000);
  check(s.halfSummary(false).contains("status=CROSSED"),"skipped half");
  s=new CaseEarlySwing(1_000_000L);
  drawn(s,421000,.437f,0);drawn(s,435000,.472f,14000);
  drawn(s,450471,.505f,15471);drawn(s,518432,.5327f,67961);
  drawn(s,531000,.563f,12568);drawn(s,700000,.7f,169000);
  String half=s.halfSummary(false);
  check(half.contains("window=HALF action=OPEN status=OK visits=3 intervals=4")
    &&half.contains("maxGapUs=67961")&&half.contains("fromBp=5050 toBp=5327 peakStartUs=449471 peakEndUs=517432")
    &&s.halfSummary(true).contains("INTERRUPTED")&&s.midSummary(false).contains("NO_PAIR"),half);
 }
 private static void viewerReplay(){
  final long base=3_000_000_000L;
  var enter=new CaseEarlySwing(base,true);
  for(int[] p:new int[][]{{151000,2600},{165000,2860},{178000,3370},{321449,3770},{336000,4130},{352000,4450},{580000,9500}})
   enter.travel(base+p[0]*1000L,380_000L,143_181_000L,p[1]/10000f);
  var s=enter.enterSummary(false);
  check(s.contains("window=ENTER_LID action=ENTER status=OK")&&s.contains("maxGapUs=143449")&&s.contains("axis=TRAVEL")
    &&s.contains("fromBp=3370 toBp=3770 peakStartUs=178000 peakEndUs=321449")&&!s.contains("cdFrom"),s);
  check(enter.enterSummary(true).contains("INTERRUPTED"),"interrupted travel");
  enter=new CaseEarlySwing(base,true);
  enter.travel(base+20,222,1,.22f);enter.travel(base+5550,444,2,.51f);
  check(enter.enterSummary(false).contains("status=CROSSED"),"skipped entry");
  // Recreate both separate waits plus the shorter third interval. A
  // sample with an old origin or a completion after the draw is invalid.
  var timeline=new CaseWaitProbe.Timeline(base);
  var lines=new java.util.ArrayList<String>();
  long first=base+28_981_000;
  var probe=new CaseWaitProbe(first,false);
  probe.pose(.0499f);
  probe.observe(first,first+41_367_000,first+41_439_000,"WAITING","FLUSH");
  probe.painted(base+139_013_000,timeline,.0678f);
  // The actual intermediate paints were fast.
  for(int i=1;i<=8;i++)probe.painted(base+139_013_000+19_000_000L*i,timeline,.0678f+i*.026f);
  long middle=base+298_148_000;
  probe.painted(middle,timeline,.308f);
  probe.observe(first,middle+41_000_000,middle+42_000_000,"RUNNABLE","DRAW");
  probe.observe(middle,middle+44_000_000,middle+44_100_000,"WAITING","SWAP");
  probe.painted(middle+94_625_000,timeline,.3258f);
  long half=middle+94_625_000+6*21_000_000;
  for(int i=1;i<=6;i++)probe.painted(middle+94_625_000+i*21_000_000L,timeline,.3258f+i*.027f);
  probe.observe(half,half+69_000_000,half+70_000_000,"WAITING","DRAW");
  probe.painted(half+69_139_000,timeline,.505f);
  check(probe.finish(4,"OPEN").contains("gapUs=110032"),"legacy longest gap");
  timeline.emit("OPEN",false," lidId=4 pluginRun=test",lines::add);
  check(lines.size()==3&&lines.getFirst().contains("window=EARLY")&&lines.getFirst().contains("earlyRender=FLUSH")
   &&lines.get(1).contains("window=MID")&&lines.get(1).contains("earlyRender=SWAP")
   &&lines.get(1).contains("fromBp=3080 toBp=3258 maxGapUs=94625 peakStartUs=298148 peakEndUs=392773")
   &&lines.get(2).contains("window=HALF")&&lines.get(2).contains("earlyRender=NONE")
   &&lines.stream().noneMatch(l->l.contains("DRAW")||l.length()>512),lines.toString());
  lines.clear();
  probe=new CaseWaitProbe(base,false);probe.pose(.337f);
  timeline=new CaseWaitProbe.Timeline(base);
  probe.observe(base,base+40_402_000,base+40_502_000,"WAITING","FLUSH");
  probe.observe(base,base+115_321_000,base+115_420_000,"WAITING","FLUSH");
  long tick=base+143_449_000;
  probe.painted(tick,timeline,.377f);
  for(int i=0;i<15;i++)probe.painted(tick+=34_000_000+i*1_000_000,timeline,.55f);
  timeline.emit("ENTER",true," lidId=3 pluginRun=test",lines::add);
  check(lines.size()==8&&lines.getFirst().contains("window=ENTER_LID status=INTERRUPTED")
    &&lines.getFirst().contains("earlyRender=FLUSH")&&lines.getFirst().contains("lateRender=FLUSH")
    &&lines.getFirst().contains("omitted=8")&&lines.get(1).contains("maxGapUs=42000")
    &&lines.getLast().contains("maxGapUs=48000"),"bounded waits "+lines);
  System.out.println("PASS RC57 143449 us viewer travel, 110032/94625/69139 us separate hinge waits, late observations excluded, cap and interruptions");
 }
 private static void warm(){
  long start=1_000_000_000L;
  var p=CaseWaitProbe.warm(start,false);
  p.observe(start,start+39_000_000,start+39_500_000,"RUNNABLE","DRAW");
  p.observe(start,start+41_000_000,start+41_050_000,"WAITING","FLUSH");
  p.observe(start,start+117_000_000,start+117_230_000,"RUNNABLE","SWAP");
  p.observe(start,start+125_000_000,start+125_010_000,"RUNNABLE","DRAW");
  String s=p.finishWarm(start+279_931_000,start+133_000,start+5_100_000,"FOLLOW");
  check(s.contains("state=FOLLOW submitUs=133 observedUs=279931 nextDrawUs=279931 releaseAtUs=5100")
      &&s.contains("earlyRender=FLUSH earlyEdt=WAITING earlyAtUs=41000")
      &&s.contains("lateRender=SWAP lateEdt=RUNNABLE lateAtUs=117000")&&!s.contains("DRAW"),s);
  check(p.finishWarm(start+300_000_000,start+150_000,0,"FOLLOW")==null,"double finish");
  p=CaseWaitProbe.warm(start,false);
  p.observe(start,start+40_100_000,start+41_500_000,"RUNNABLE","DRAW");
  s=p.finishWarm(start+41_000_000,start+500_000,0,"INPUT");
  check(!s.contains("nextDrawUs")&&s.contains("releaseAtUs=NA earlyRender=NONE lateRender=NONE"),s);
  p=CaseWaitProbe.warm(start,false);p.cancel();
  check(p.finishWarm(start+20,start+12,0,"RESET")==null,"stale ticket");
  p=CaseWaitProbe.recording(start,new java.lang.ref.WeakReference<>(Thread.currentThread()),false);
  p.observe(start,start+41_000_000,start+41_200_000,"WAITING","NO_D3D_FRAME","RUNNABLE");
  p.observe(start,start+115_200_000,start+115_300_000,"RUNNABLE","FLUSH","BLOCKED");
  s=p.finishRecording(start+115_250_000);
  check(s.contains("earlyWorker=RUNNABLE")&&s.contains("lateRender=NONE")&&!s.contains("BLOCKED"),s);
  System.out.println("PASS RC58 warm submission, queued release, two same-ticket observations, partial and cancelled waits");
 }
 private static Point point(long at,long busy,long second,long ticks){
  return new Point(at,at,35000,new Values(new long[]{busy,second},new long[]{ticks,ticks}),"OK");
 }
 private static void counter(){
  String name="pid_123_luid_0x00000000_0x00dbaa19_phys_0_eng_3_engtype_3D";
  check(WinGpuCounters.matches(name,123)&&!WinGpuCounters.matches(name,12)
    &&!WinGpuCounters.matches(name+"#1",123)&&!WinGpuCounters.matches(name.replace("3D","Copy"),123)
    &&!WinGpuCounters.matches("pid_123_*)\\other_3D",123),"current PID and type only");
  Point a=point(1000000,500000,30000,10000000);
  Point b=point(101000000,700000,430000,11000000);
  String r=result(a,b);
  check(r.contains("status=OK gpuBusyUs=40000 counterUs=100000 engines=2"),r);
  check(result(a,point(101000000,500000,30000,11000000)).contains("gpuBusyUs=0 "),"valid idle engine");
  check(result(null,b).contains("gpuBusyUs=NA"),"no readings");
  for(Point bad:new Point[]{point(1000000,500000,30000,10000000),point(101000000,490000,430000,11000000),
      point(101000000,700000,430000,10000000),point(101000000,700000,430000,16000000),
      point(101000000,1600000,470000,11000000),new Point(1000,101000000,0,b.values(),"OK"),
      new Point(101000000,101000000,11000000,b.values(),"OK"),
      new Point(101000000,101000000,0,new Values(new long[]{1},new long[]{1}),"OK")}){
   check(result(a,bad).contains("gpuBusyUs=NA"),"invalid sample reported as a duration");
  }
 }
 private static void worker()throws Exception{
  var ready=new CountDownLatch(1);var done=new CountDownLatch(1);var reports=new LinkedBlockingQueue<String>();
  var calls=new AtomicInteger();Thread caller=Thread.currentThread();
  try(var meter=new CaseGpuMeter(reports::add,()->new Counter(){
    public void open(){check(Thread.currentThread()!=caller,"synchronous PDH open");}
    public Values read(){
     check(Thread.currentThread()!=caller,"render-thread counter read");
     calls.incrementAndGet();ready.countDown();
     long ticks=System.nanoTime()/100;
     return new Values(new long[]{ticks/3},new long[]{ticks});
    }
    public void close(){check(Thread.currentThread()!=caller,"synchronous PDH close");done.countDown();}
   },"run","IDLE")){
    check(ready.await(5,TimeUnit.SECONDS),"counter not primed");
    check(meter.start("CLOSE",0,"run","A",System.nanoTime())==null,"sampling close");
    var entry=meter.start("ENTER",1,"run","A",System.nanoTime());
    entry.hinge(.12f,System.nanoTime()); // different axis
    for(float pos:new float[]{.1f,.25f,.325f,.337f,.377f,.442f,.8f})entry.travel(pos,System.nanoTime());
    entry.finish(System.nanoTime(),false);
    check(meter.start("ENTER",2,"run","A",System.nanoTime())==null,"entry budget");
    for(int i=0;i<4;i++){
     var capture=meter.start("OPEN",3+i,"run","A",System.nanoTime());
     if(i!=2){
      capture.hinge(.022f,System.nanoTime());capture.hinge(.0398f,System.nanoTime());
      capture.hinge(.064f,System.nanoTime());capture.hinge(.08f,System.nanoTime());
      capture.hinge(.127f,System.nanoTime());capture.hinge(.279f,System.nanoTime());
      capture.hinge(.295f,System.nanoTime());capture.hinge(.33f,System.nanoTime());
      capture.hinge(.388f,System.nanoTime());
     }
     if(i==2)capture.hinge(.25f,System.nanoTime()); // guard without a target frame
     capture.hinge(.41f,System.nanoTime());capture.hinge(.437f,System.nanoTime());
     if(i!=2){
      for(float f:new float[]{.472f,.505f,.5327f})capture.hinge(f,System.nanoTime());
     }
     if(i!=1)capture.hinge(.563f,System.nanoTime());
     capture.hinge(.493f,System.nanoTime()); // never revive a missed window
     capture.finish(System.nanoTime(),i==1);
     capture.finish(System.nanoTime(),false);
    }
    check(meter.start("OPEN",9,"run","A",System.nanoTime())==null,"extra samples");
    check(done.await(5,TimeUnit.SECONDS)&&calls.get()<=33,"unbounded sampling");
    String init=reports.remove();
    check(init.contains("CASE_GPU_INIT pluginRun=run page=IDLE source=PDH status=OK")&&init.contains("initUs="),init);
    check(reports.size()==15&&reports.stream().allMatch(line->line.contains("gpuFrameUs=NA")&&line.length()<=512)
       &&reports.stream().filter(line->line.contains("INTERRUPTED")).count()==1
       &&reports.stream().filter(line->line.contains("NO_WINDOW")).count()==3
       &&reports.stream().filter(line->line.contains("window=ENTER_LID fromPm=250 toPm=442")).count()==1
       &&reports.stream().filter(line->line.contains("window=EARLY fromPm=0 toPm=127")).count()==2
       &&reports.stream().filter(line->line.contains("window=HALF fromPm=437 toPm=563 fromBp=4370 toBp=5630")).count()==2
       &&reports.stream().filter(line->line.contains("window=MID fromPm=279 toPm=388")).count()==2,reports.toString());
   }
  reports.clear();
  try(var meter=new CaseGpuMeter(reports::add,()->{throw new UnsatisfiedLinkError("sensitive-path");},"run","SECONDARY")){
   var c=meter.start("OPEN",3,"run","A",System.nanoTime());
   c.finish(System.nanoTime(),false);
   String init=reports.poll(5,TimeUnit.SECONDS);
   check(init!=null&&init.contains("page=SECONDARY")&&init.contains("API_UNAVAILABLE")&&!init.contains("sensitive-path"),"unavailable prime");
   String line=reports.poll(5,TimeUnit.SECONDS);
   check(line!=null&&line.contains("gpuBusyUs=NA")&&!line.contains("sensitive-path"),"missing native dependency");
  }
 }
 public static void main(String[] args)throws Exception{
  replay();viewerReplay();warm();counter();worker();
  System.out.println("PASS RC58 0-12, 4-8, 28-38 and 46-56 bands, RC55 hinge gap, spine culling, short, skipped and interrupted passes, own process 3D delta, clock checks, sparse worker and unavailable counter");
 }
}
