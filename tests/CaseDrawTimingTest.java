package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Simulated host times, no sleeps or native window required. */
public class CaseDrawTimingTest {
 private static final long M=1_000_000L;
 static BookletScans.View<AutoCloseable> pos(float zoom,float x){
  return new BookletScans.View<>(()->{},1280,1280,0,0,1,"1 / 1",
      new BookletViewport(zoom,x,0),()->{});
 }
 static void draw(CaseDrawTiming t,int ms,int cost,float x){
  t.begin(ms*M,950,pos(4,x));
  t.end((ms+cost)*M,true);
 }
 static CaseDrawTiming rapid(){
  var t=new CaseDrawTiming();
  draw(t,1,5,0);
  check(t.pan(10*M)&&!t.pan(11*M)&&!t.pan(12*M),"one invalidation per burst");
  t.begin(16*M,950,pos(4,.1f));
  check(!t.quick(true,1.25f,1.25f),"first move stays filtered");
  t.end(48*M,true);
  check(t.pan(50*M),"rendered request consumed");
  t.begin(55*M,950,pos(4,.2f));
  return t;
 }
 static void stalledViewer(){
  for(String action:new String[]{"ENTER","EXIT","OPEN"}){
   boolean exit=action.equals("EXIT");
   long start=100*M, gap=(exit?129672:action.equals("ENTER")?141742:113824)*1000L;
   long age=(exit?81814:action.equals("ENTER")?108036:103775)*1000L;
   var t=new JewelCaseOrbit.Timing(action,start-M);
   t.paint(start,240_000,"LID");
   check(!t.tryWake(start+42*M),"no motion posted");
   long queued=start+gap-age;
   t.updated(queued);
   check(!t.tryWake(queued+15*M),"normal first request must get its own turn");
   long wake=queued+17*M;
   while(wake<start+42*M)wake+=17*M;
   check(t.tryWake(wake),"missed stalled pose: "+action);
   t.wake.result(!exit);
   check(!t.tryWake(start+gap-M),"duplicate frame request");
   t.paint(start+gap,310_000,"LID");
   String line=t.completed(false);
   check(line.contains("gapPendingUs="+age/1000)&&line.contains("gapWakeUs="+(wake-start)/1000+" gapWakePosted="+!exit),line);
   check(line.contains("maxGapUs="+gap/1000),"reported stall must remain visible");
   t.updated(start+gap+M);
   if(start+gap+42*M-wake<120*M)check(!t.tryWake(start+gap+42*M),"rate limit");
   check(t.tryWake(start+gap+151*M),"resume after cooldown");
   check(!t.tryWake(start+gap+400*M),"only once before paint");
   t.paint(start+gap+410*M,310_000,"HINGE");
   t.paint(start+gap+980*M,310_000,"HINGE");
   check(t.completed(false).contains("gapWakeUs=-1 gapWakePosted=false"),"stale result");
  }
  for(int hz:new int[]{30,60,90,100,120,144,165}){
   long now=100*M;
   var t=new JewelCaseOrbit.Timing("ENTER",now);
   for(int i=0;i<100;i++){
    t.updated(now+1000);now+=1_000_000_000L/hz;
    check(!t.tryWake(now),"extra wake on regular "+hz);
    t.paint(now,300_000,"LID");
   }
  }
  var root=new javax.swing.JPanel();root.setSize(800,600);
  var container=new javax.swing.JPanel();root.add(container);
  var first=new javax.swing.JLabel();first.setSize(800,600);container.add(first);
  var other=new javax.swing.JLabel();other.setSize(90,90);root.add(other);
  var type=javax.swing.JLabel.class;
  check(CaseFrameRequest.find(root,type)==first,"skip small overlay");
  other.setSize(800,600);
  check(CaseFrameRequest.find(root,type)==null,"ambiguous surface");
  container.setVisible(false);
  check(CaseFrameRequest.find(root,type)==other,"skip invisible subtree");
  for(int i=0;i<100;i++)root.add(new javax.swing.JLabel());
  check(CaseFrameRequest.find(root,type)==null&&!CaseFrameRequest.post(null),"bounded fallback");
  System.out.println("PASS one optional frame request per stalled pose, late/unavailable windows, 700 regular frames");
 }
 // Replay measured callback gaps. All times are synthetic. No assumptions
 // about when a GPU will actually present the requested picture.
 static void guardedWake(){
  long start=10_000*M;
  long[][] samples={{72616,37002,51839},{222468,185957,53005},{95890,55707,56427},
      {58198,31679,43267},{61734,37219,58398}};
  for(long[] sample:samples){
   var t=new JewelCaseOrbit.Timing("TAKE",start-M);
   t.tray("EDGE");t.paint(start,222000,"HINGE",1,.251f);
   long delay=(sample[0]-sample[1])*1000,now=start+delay;
   long bridge=delay>=34*M?34*M:22*M;
   check(!t.tryWake(now,bridge),"must have a pending pose");
   t.updated(now);
   boolean early=t.tryWake(now,bridge);
   if(!early){
    // Only the original request time is known for the later timer tick.
    // Reuse it, without inventing a cadence between observed timestamps.
    check(delay<30*M,"missed eligible pending pose");
    now=start+sample[2]*1000;
    check(t.tryWake(now,bridge),"regular fallback");
   }
   check(delay>=35*M?early&&now-start<sample[2]*1000:now-start<=sample[2]*1000,"later request");
   t.wake.result(true);
   t.wake.dispatched(now-M,now,now+5*M);
   t.wake.dispatched(now,now+M,now+M+130_000);
   check(!t.tryWake(now+M,bridge),"duplicate post");
   t.tray("EDGE");t.paint(start+sample[0]*1000,244000,"HINGE",1,.28f);
   String log=t.completed(false);
   check(log.contains("gapTrayFrom=EDGE gapTrayTo=EDGE edgeDraws=2 firstEdgeUs=1000")
       &&log.contains("gapEdtUs=130")&&log.contains("gapWakeUs="+((now-start)/1000)+" gapWakePosted=true")
       &&log.contains("gapWakeToDrawUs="+(sample[0]-(now-start)/1000)),log);
   long ack=start+sample[0]*1000;
   t.updated(ack+M);
   if(ack+40*M<now+120*M)check(!t.tryWake(ack+40*M,bridge),"cooldown");
   long next=Math.max(now+121*M,ack+40*M);
   check(t.tryWake(next,bridge),"rearm");
   t.wake.dispatched(now,now,next+M);
   t.wake.result(false);
   t.paint(next+250*M,240000,"LIFT");
   check(t.completed(false).contains("gapEdtUs=-1 gapWakeToDrawUs=-1"),"stale queue marker");
  }
  for(int hz:new int[]{30,60,90,100,120,144,165}){
   long now=start;
   var t=new JewelCaseOrbit.Timing("TAKE",start);
   for(int n=1;n<=100;n++){
    long delta=1_000_000_000L/hz;
    t.updated(now+1000);
    check(!t.tryWake(now+delta,t.bridgeDelay()),"normal clock "+hz);
    t.step(delta,n*delta);now+=delta;t.paint(now,250_000,"LIFT");
   }
  }
  System.out.println("PASS replay of five Rev13 gaps, no requests on 700 regular frames, stale marker, cooldown and phase pairing");
 }
 static void terminalWait(){
  long start=120*M,fin=start+22_145_000L;
  for(String action:new String[]{"TAKE","RESEAT"}){
   var t=new JewelCaseOrbit.Timing(action,start-M);
   t.paint(start,161000,"FREE",1,1,.987f,false);
   t.discUpdated(fin);
   t.finalPose(fin,true);
   check(t.awaitingDiscPaint()&&!t.retryFinal(fin+16*M),"timer owns final pose");
   check(t.retryFinal(fin+35*M)&&!t.retryFinal(fin+54*M),"only one retry");
   check(!t.retryFinal(fin+96*M)&&!t.awaitingDiscPaint(),"do not spin forever");
   t.paint(start+260171000L,121000,"FREE",1,1,1,false);
   String trace=t.completed(false);
   check(trace.contains("endDrawUs=238026 endTimer=true endRetry=true")&&trace.contains("maxGapUs=260171"),trace);
   t=new JewelCaseOrbit.Timing(action,start-M);t.finalPose(fin,true);
   t.paint(fin+M,100000,"FREE");
   check(!t.awaitingDiscPaint()&&!t.retryFinal(fin+50*M),"acknowledged pose must release clock");
   t=new JewelCaseOrbit.Timing(action,start-M);t.finalPose(fin,true);t.finalCallback(fin+M);
   check(!t.awaitingDiscPaint()&&!t.retryFinal(fin+50*M),"limit extra callback");
   t=new JewelCaseOrbit.Timing(action,start-M);t.finalPose(fin,false);
   check(!t.awaitingDiscPaint(),"normal host completion");
  }
  System.out.println("PASS 260.171 ms tail replay, normal paint, acknowledgement, host callback and expiry");
 }
 static void phases()throws Exception{
  String d3d="org.jetbrains.skiko.renderer.Direct3DRenderer";
  String[][] cases={{"waitForComposition","COMPOSITION_WAIT"},{"flush","FLUSH"},{"drawFrame","DRAW"},
      {"waitForNextFrame","FRAME_WAIT"},{"swap","SWAP"},{"initSurface","SURFACE"},{"drawAndSwap","RENDER"}};
  for(var pair:cases){
   var fake=new StackTraceElement("example.Other",pair[0],"other",1);
   var row=new StackTraceElement(d3d,pair[0],"frame",2);
   var outer=new StackTraceElement(d3d,"drawAndSwap","frame",3);
   check(pair[1].equals(CaseRenderSample.classify(new StackTraceElement[]{fake,row,outer})),"phase "+pair[0]);
   check(CaseRenderSample.classify(new StackTraceElement[]{fake})==null,"ignore other threads");
  }
  var r=new CaseFrameRequest();
  check(r.due(140*M,100*M,135*M,34*M),"late host");
  r.result(true);
  check(!r.shouldSample(165*M,100*M),"unsupported API");
  var field=r.getClass().getDeclaredField("api");field.setAccessible(true);field.set(r,"DIRECT3D");
  check(!r.shouldSample(149*M,100*M)&&r.shouldSample(151*M,100*M),"window");
  r.painted(100*M,181*M,true);
  check(!r.shouldSample(187*M,100*M),"painted");
  var stale=new CaseRenderSample(Thread.currentThread().getThreadGroup(),System.nanoTime()-100*M);
  stale.run();check(stale.stop(System.nanoTime())==null,"worker arrived too late");
  var cancelled=new CaseRenderSample(Thread.currentThread().getThreadGroup(),System.nanoTime());
  cancelled.stop(System.nanoTime());cancelled.run();check(cancelled.stop(System.nanoTime())==null,"cancelled");
  var live=new CaseRenderSample(Thread.currentThread().getThreadGroup(),System.nanoTime());
  live.run();check(live.stop(0)==null,"sample after paint");
  System.out.println("PASS seven renderer phases, unrecognized backend, delayed and cancelled samples");
 }
 public static void main(String[] args)throws Exception{
  terminalWait();phases();
  guardedWake();
  stalledViewer();
  var t=rapid();
  check(!t.quick(false,1.25f,1.25f)&&!t.quick(true,.7f,.7f)&&!t.quick(true,2,2)
      &&!t.quick(true,Float.NaN,1.25f),"transparent, upscaled or heavily reduced scan must keep filtering");
  check(t.quick(true,1.25f,1.25f),"sustained motion after a slow frame");
  t.end(71*M,true);
  check(!t.needsRefine(97*M)&&t.needsRefine(98*M)&&!t.needsRefine(99*M),"one refine on pause");
  t.begin(101*M,950,pos(4,.2f));
  check(!t.quick(true,1.25f,1.25f)&&!t.needsRefine(400*M),"full-quality repaint clears retry");
  t.end(139*M,true);
  check(t.take().contains("stage=ZOOM")&&t.take()==null,"summary consumed once");
  t=rapid();
  t.quick(true,1,1);t.end(96*M,true);
  String s=t.take();
  check(s.contains("stage=PAN")&&s.contains("waitUs=5000")&&s.contains("quick=true"),"drag diagnostics");
  t.pan(106*M);t.begin(112*M,950,pos(4,.201f));
  check(!t.quick(true,1,1),"precision move");
  t.end(170*M,true);check(t.take()==null,"bounded logging");
  t.pan(171*M);t.begin(185*M,950,pos(3,.3f));
  check(!t.quick(true,1,1),"wheel changes stay filtered");
  t.reset();
  draw(t,3000,4,.35f);check(t.take()==null,"idle time cannot be a long frame");
  t.spin(3070*M);t.spin(3090*M);draw(t,3160,3,.35f);
  check(t.take().contains("waitUs=90000"),"measure oldest outstanding request");
  t=rapid();t.reset();
  check(!t.quick(true,1,1)&&!t.needsRefine(500*M),"transition cancels preview");
  t=new CaseDrawTiming();draw(t,1,3,0);t.pan(10*M);draw(t,13,3,.1f);
  t.pan(21*M);t.begin(24*M,950,pos(4,.2f));
  check(!t.quick(true,1,1),"fast renderer keeps full quality");
  check(t.pan(25*M)&&!t.pan(26*M)&&t.pan(59*M),"retry a missed invalidation");
  var orbit=new JewelCaseOrbit.Timing("ENTER",M);
  orbit.paint(6*M,M,"LID");orbit.paint(22*M,2*M,"TURN");
  check(orbit.completed(false).startsWith("ORBIT_OK action=ENTER")&&orbit.slow()==null
      &&orbit.completed(true).startsWith("ORBIT_FIRST_ENTER"),"count fast entries once");
  orbit.paint(110*M,3*M,"TURN");
  check(orbit.completed(false).startsWith("ORBIT_SLOW")&&orbit.completed(false).contains("beforeGapUs=2000 afterGapUs=3000"),"costs surround the same gap");
  check(new JewelCaseOrbit.Timing("EXIT",M).completed(false).startsWith("ORBIT_OK")&&
      new JewelCaseOrbit.Timing("OPEN",M).completed(false)==null,"only complete round trips and slow actions");
  // A long host frame may straddle two shorter draws. Do not attribute the
  // action-wide maximum to the longest gap when its callback arrived earlier.
  var mixed=new JewelCaseOrbit.Timing("ENTER",M);
  mixed.hostCallback(2*M);
  mixed.step(M,1200*M);mixed.timer(3*M);mixed.paint(4*M,M,"LID",.04f);
  mixed.hostCallback(42*M);
  mixed.step(10*M,1320*M);mixed.timer(48*M);mixed.paint(49*M,M,"LID",.30f);
  mixed.timer(62*M);mixed.step(13*M,0);
  mixed.updated(62*M);
  mixed.timer(82*M);mixed.step(20*M,0);mixed.updated(82*M);
  mixed.hostCallback(83*M);mixed.step(M,1330*M);
  mixed.timer(100*M);mixed.hostCallback(101*M);mixed.step(M,1346*M);mixed.paint(107*M,M,"LID",.37f);
  mixed.timer(132*M);mixed.step(25*M,1418*M);mixed.paint(139*M,M,"TURN",.65f);
  String line=mixed.completed(true);
  check(line.contains("maxHostGapUs=120000 maxTimerGapUs=45000")
      &&line.contains("gapHostIntervalUs=16000 gapTimerIntervalUs=20000")
      &&line.contains("gapHostCallbackUs=41000 gapPendingUs=45000")
      &&line.contains("maxGapUs=58000")&&line.contains("gapTimerTicks=3 gapHostFrames=2"),
      "store only deltas that ended between the two paints: "+line);
  mixed.paint(215*M,M,"TURN",.80f);
  check(mixed.slow().contains("gapHostIntervalUs=-1 gapTimerIntervalUs=-1 gapHostCallbackUs=-1 gapPendingUs=-1"),
      "a new longest gap without callbacks must not inherit an old interval");
  var fast=new JewelCaseOrbit.Timing("EXIT",M);
  fast.step(M,811*M);fast.paint(2*M,1,"LID");
  fast.step(12*M,823*M);fast.paint(14*M,1,"LID");
  check(fast.completed(false).startsWith("ORBIT_OK")
      &&fast.completed(false).contains("gapHostIntervalUs=12000 gapTimerIntervalUs=-1"),
      "comparable fast exit without a timer sample");
  // Recreate the observed test.22 gap with synthetic timer offsets and
  // disjoint clock origins. Several ticks can precede a single draw.
  var replay=new JewelCaseOrbit.Timing("ENTER",M,.369f);
  long host=40_000*M,start=5*M;
  replay.step(4*M,host);
  replay.paint(start,675_000L,"LID",.369f);
  float travel=.369f;
  for(int i=1;i<=8;i++){
   replay.timer(start+i*14*M);
   if(i>=3){
    replay.bridge();
    travel=JewelCaseOrbit.advance(replay.step(i==3?42*M:14*M,0),travel,1);
   }
  }
  travel=JewelCaseOrbit.advance(replay.step(6_450_000L,host+118_473_000L),travel,1);
  replay.paint(start+118_450_000L,273_000L,"LID",travel);
  String report=replay.completed(true);
  check(report.startsWith("ORBIT_SLOW action=ENTER")&&report.contains("firstEntry=true")
      &&report.contains("maxGapUs=118450 gapStage=LID")
      &&report.contains("gapTimerTicks=8 gapHostFrames=1")
      &&report.contains("travelFrom=369 travelTo=437")
      &&report.contains("beforeGapUs=675 afterGapUs=273 gapHostIntervalUs=118473 gapTimerIntervalUs=18000"),
      "long paint interval, limited travel and independently timed callbacks");
  // Use the test.23 paint gap and host stamp interval. Timer offsets and
  // callback arrival are synthetic. The timer's queued step survives recovery.
  var late=new JewelCaseOrbit.Timing("ENTER",M,.369f);
  late.hostCallback(start);late.step(4*M,host);
  late.paint(start,414_000,"LID",.369f);
  travel=.369f;
  long prior=start;
  for(int ms:new int[]{11,27,43,59,75,91,107}){
   long tick=start+ms*M;
   late.timer(tick);
   if(ms<34)continue;
   late.bridge();
   float next=JewelCaseOrbit.advance(late.step(tick-prior,0),travel,1);
   if(next!=travel)late.updated(tick);
   travel=next;prior=tick;
  }
  long arrival=start+110*M;
  late.hostCallback(arrival);
  travel=JewelCaseOrbit.advance(late.step(arrival-prior,host+112_039_000L),travel,1);
  late.paint(start+111_319_000L,268_000,"LID",travel);
  report=late.completed(true);
  check(report.contains("gapTimerTicks=7 gapHostFrames=1 travelFrom=369 travelTo=437")
      &&report.contains("gapHostIntervalUs=112039 gapTimerIntervalUs=16000 gapHostCallbackUs=110000 gapPendingUs=68319"),
      "application time, host stamp, and pending pose must be measured independently: "+report);
  // Paper entry. The synthetic timer sequence preserves the paired intervals
  // and queued age from test.26 without assuming shared host and local epochs.
  var paper=new JewelCaseOrbit.Timing("ENTER",M,.306f);
  paper.hostCallback(start);paper.step(4*M,host);paper.paint(start,416_000,"LID",.306f);
  prior=start;travel=.306f;
  for(int us:new int[]{3_120,19_030,34_936,51_000,67_000,83_000,100_269,116_000}){
   long tick=start+us*1000L;
   paper.timer(tick);
   if(us<34_936)continue;
   paper.bridge();
   float next=JewelCaseOrbit.advance(paper.step(tick-prior,0),travel,1);
   if(next!=travel)paper.updated(tick);
   travel=next;prior=tick;
  }
  arrival=start+123_002_000L;
  paper.hostCallback(arrival);
  travel=JewelCaseOrbit.advance(paper.step(arrival-prior,host+122_997_000L),travel,1);
  paper.paint(start+123_230_000L,631_000,"LID",travel);
  report=paper.completed(true);
  check(report.contains("maxGapUs=123230 gapStage=LID")
      &&report.contains("gapTimerTicks=8 gapHostFrames=1 travelFrom=306 travelTo=374")
      &&report.contains("beforeGapUs=416 afterGapUs=631 gapHostIntervalUs=122997 gapTimerIntervalUs=17269")
      &&report.contains("gapHostCallbackUs=123002 gapPendingUs=88294"),report);
  for(String action:new String[]{"OPEN","CLOSE","RESET"}){
   var clock=new JewelCaseOrbit.Timing(action,M,1,.85f);
   clock.updated(3*M);clock.paint(12*M,410_000,"HINGE",1,.83f);
   String sample=clock.completed(false);
   check(sample.startsWith("ORBIT_OK action="+action+" ")&&sample.contains("gapPendingUs=9000 liftFrom=850 liftTo=830"),sample);
  }
  for(long stall:new long[]{40_836_000,44_741_000,89_647_000}){
   var clock=new JewelCaseOrbit.Timing("CLOSE",M,1,1);
   long wall=M;
   for(int i=0;i<6;i++){
    wall+=10*M;
    check(clock.step(10*M,wall)==10*M,"no ordinary frame changed");
    clock.paint(wall,410_000,"HINGE",1);
   }
   long paid=clock.step(stall,0);
   check(paid==10*M&&clock.step(M,wall+stall+M)==0,"one recovery step across both clocks");
   clock.paint(wall+=stall+M,340_000,"HINGE",1);
   check(clock.completed(false).startsWith("ORBIT_SLOW"),"stall remains visible in log");
   check(clock.step(33*M,wall+33*M)==33*M,"do not throttle sustained 30fps");
  }
  for(String action:new String[]{"ENTER","EXIT","OPEN","CLOSE","TAKE","RESEAT"}){
   for(int hz:new int[]{30,60,90,100,120,144,165}){
    var clock=new JewelCaseOrbit.Timing(action,M);
    long dt=Math.round(1e9/hz),at=M;
    for(int i=0;i<8;i++){
     check(clock.step(dt,at+=dt)==dt,"regular clock "+hz);
     clock.paint(at,220_000,"HINGE");
    }
    long delay=clock.bridgeDelay();
    check(delay>dt&&delay==Math.min(34*M,dt+dt/2),"adaptive bridge "+action+" "+hz+" "+delay);
    if(hz==30)continue;
    long tick=clock.step(32*M,0);
    check(tick==dt,"bound timer advance before host resumes");
    check(clock.step(M,at+33*M)==0,"no double advance before the same paint");
    clock.paint(at+33*M,220_000,"HINGE");
    check(clock.step(dt,at+33*M+dt)==dt,"resume at normal cadence");
   }
  }
  for(String action:new String[]{"TAKE","RESEAT"}){
   boolean out=action.equals("TAKE");
   var sample=new JewelCaseOrbit.Timing(action,M,1,1,out?.30f:.81f);
   check(sample.completed(false)==null&&sample.interrupted()==null,"no drawn frames");
   sample.paint(8*M,310_000L,"LIFT",1,1,out?.40f:.70f,false);
   sample.paint(31*M,270_000L,"MOVE",1,1,out?.43f:.67f,true);
   sample.paint(41*M,260_000L,"MOVE",1,1,out?.45f:.65f,true);
   String pickupLog=sample.completed(false);
   check(pickupLog.startsWith("ORBIT_OK action="+action+" ")&&pickupLog.contains("maxGapUs=23000 gapStage=MOVE")
       &&pickupLog.contains(out?"discFrom=400 discTo=430":"discFrom=700 discTo=670")
       &&pickupLog.contains("gaps20ms=1 cachedFrames=2 cachedAtGap=true"),pickupLog);
   check(sample.interrupted().startsWith("ORBIT_INTERRUPTED action="+action+" "),"distinct interrupted action");
   sample.paint(81*M,290_000L,"MOVE",1,1,out?.47f:.63f,false);
   pickupLog=sample.completed(false);
   check(pickupLog.startsWith("ORBIT_SLOW action="+action+" ")&&pickupLog.contains("cachedAtGap=false"),pickupLog);
   var phases=new JewelCaseOrbit.Timing(action,M);
   phases.paint(14*M,200_000L,"ALIGN",1,1,.2f,false);
   phases.paint(35*M,230_000L,"LIFT",1,1,.3f,false);
   phases.paint(45*M,210_000L,"LIFT",1,1,.35f,true);
   phases.paint(57*M,220_000L,"MOVE",1,1,.6f,true);
   phases.paint(66*M,240_000L,"FREE",1,1,.9f,false);
   String fields="liftFrames=2 liftCachedFrames=1 alignGapUs=13000 liftGapUs=21000 moveGapUs=12000 freeGapUs=9000";
   check(phases.completed(false).contains(fields)&&phases.interrupted().contains(fields),"transfer stage metrics");
   check(!fast.completed(false).contains("liftCachedFrames"),"no disc counters on viewer exit");
   var transfer=new JewelCaseOrbit.Timing(action,M);
   check(transfer.bridgeDelay()==34*M,"no cadence assumed at pickup");
   for(int i=1;i<=6;i++){
    check(transfer.step(10*M,i*10*M)==10*M,"no delay for regular disc motion");
    transfer.discUpdated(i*10*M);transfer.paint(i*10*M,300_000,"MOVE");
   }
   check(transfer.bridgeDelay()==15*M,"bridge a missing fast frame earlier");
   long first=transfer.step(16*M,76*M);
   transfer.discUpdated(76*M);
   long second=transfer.step(16*M,92*M);
   check(first==16*M&&second==0,"two callbacks cannot queue a 32 ms disc step");
   check(transfer.step(16*M,0)==0,"no extra travel while waiting for the same paint");
   transfer.paint(110*M,230_000,"MOVE");
   check(transfer.step(10*M,118*M)==10*M,"no catch-up on resume");
   var regular=new JewelCaseOrbit.Timing(action,M);
   for(int i=1;i<=12;i++){
    check(regular.step(33*M,i*33*M)==33*M,"30 Hz disc motion remains unchanged");
    regular.discUpdated(i*33*M);regular.paint(i*33*M,400_000L,"MOVE");
   }
  }
  System.out.println("PASS pickup, reseating, interrupted actions, normal rates and pending disc positions");
  System.out.println("PASS pressure, movement, invalidation coalescing, refinement and paired diagnostics");
 }
}
