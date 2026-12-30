package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.input.pointer.PointerEvent;
import androidx.compose.ui.input.pointer.PointerInputChange;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseDiscTest.Player;

/** Visual continuity and CPU geometry costs. This does not measure presented FPS. */
public class JewelCasePerformanceTest {
 private static PointerInputChange pointer(float delta)throws Exception{
  var constructor=PointerInputChange.class.getDeclaredConstructor(long.class,long.class,long.class,boolean.class,
      float.class,long.class,long.class,boolean.class,boolean.class,int.class,long.class,float.class,long.class);
  constructor.setAccessible(true);
  return constructor.newInstance(1L,2L,0L,false,1f,1L,0L,false,false,2,RootRenderer.pack(0,delta),1f,0L);
 }
 private static boolean wheel(Player p,float delta)throws Exception{
  var change=pointer(delta);
  var handler=method(p.type,"wheelOrbit",float.class);
  var event=new PointerEvent(List.of(change));
  OrbitGestures.Wheel receiver=d->{
   try{return (boolean)handler.invoke(p.frame,d);}
   catch(Exception error){throw new AssertionError(error);}
  };
  OrbitGestures.dispatchWheel(event,receiver);
  var applied=p.pose();
  OrbitGestures.dispatchWheel(event,receiver);
  check(p.pose()==applied,"a consumed detent cannot fire twice");
  return change.isConsumed();
 }
 private static void wheelChecks()throws Exception{
  var p=new Player();
  var modifier=method(p.type,"gestureModifier",float.class);
  check(!wheel(p,1),"outside viewer leaves native scroll alone");
  p.show(true);
  Object listener=modifier.invoke(p.frame,600f);
  check(!wheel(p,Float.NaN)&&!wheel(p,0),"reject invalid and horizontal-only changes");
  for(int i=0;i<26;i++){
   if(i>0){p.action("clearOrbit");p.show(true);p.ticks(i);}
   check(wheel(p,1)&&p.pose().zoom()<1,"accept the first detent at "+(i*20)+" ms");
   float zoom=p.pose().zoom();
   close(zoom,.9,"single detent");
   float travel=(float)p.get("orbitTravel");
   float latch=(float)p.get("latchZoom");
   if(travel<1)close(latch,zoom,"the lid follows the incoming wheel");
   if(travel>=LATCH_POINT)close(viewAt(travel,p.pose(),latch).zoom(),zoom,"no rebound during yaw");
   p.settle();
   close(p.pose().zoom(),zoom,"keep early wheel after settling");
   check(wheel(p,-1)&&p.pose().zoom()>zoom,"reverse without a dead detent");
  }
  for(int i=0;i<20;i++)wheel(p,1);
  check(p.pose().zoom()==NEAR_ZOOM&&(boolean)p.get("orbitFitted"),"at minimum");
  check(wheel(p,-1)&&p.pose().zoom()>.59f&&!(boolean)p.get("orbitFitted"),"first reverse at minimum");
  for(int i=0;i<20;i++)wheel(p,-1);
  check(p.pose().zoom()==FAR_ZOOM&&wheel(p,1)&&p.pose().zoom()<FAR_ZOOM,"first reverse at maximum");
  p.action("resetOrbitPose");
  p.action("toggleOrbitFit");p.ticks(5);
  float before=p.pose().zoom();
  wheel(p,-1);float manual=p.pose().zoom();p.settle();
  check(manual>before&&p.pose().zoom()==manual,"wheel immediately takes over an animated shrink");
  p.action("toggleOrbitFit");p.settle();
  check(wheel(p,-.125f)&&p.pose().zoom()>NEAR_ZOOM,"high resolution wheel at fit");
  p.action("toggleHinge");p.ticks(9);wheel(p,1);
  float parked=p.pose().zoom();p.settle();
  check(p.pose().zoom()==parked,"opening retains wheel changes");
  p.action("toggleDisc");check(!wheel(p,1),"no wheel on the pickup click");
  p.ticks(15);check(!wheel(p,1),"ignore wheel during transfer");p.settle();
  check(!wheel(p,-1)&&p.pose()==LATCHED,"no manual zoom on an extracted disc");
  p.action("toggleDisc");p.ticks(10);check(!wheel(p,-1),"ignore wheel during reseating");p.settle();
  check(p.pose().zoom()==parked,"original case zoom restored exactly");
  check(wheel(p,-1)&&p.pose().zoom()>parked,"case wheel reenabled after reseating");
  check(modifier.invoke(p.frame,600f)==listener,"retained gesture handlers");
  p.show(false);check(!wheel(p,-1),"closed input cannot swallow native scrolling");
  p.settle();
  System.out.println("PASS Compose wheel dispatch: 26 entry points, immediate reversal at both limits, fit takeover, hinge and disc ownership");
 }
 private static void projection(){
  var projection=new JewelCaseHinge.Projection();
  var open=projection.at(HOME,1);
  check(open==projection.at(HOME.wheel(2),1),"zoom only reuses the open-case mesh");
  check(open!=projection.at(HOME.rotate(.01,0),1),"rotation invalidates cached panels");
  check(open!=projection.at(HOME,.4f),"changing aperture invalidates cached panels");
  // Compare every face, including the change in painter order, with an
  // independent full reconstruction for each aperture and orientation.
  for(int turn=0;turn<32;turn++){
   var base=HOME.rotate(.33*turn,.57*turn);
   var last=projection.at(base,0);
   for(int step=1;step<=64;step++){
    var pose=base.withZoom(.5f+step*.012f);
    var next=projection.at(pose,step/64f);
    check(next.equals(JewelCaseHinge.assemble(pose,step/64f,0)),"exact cached swing geometry");
    for(int i=0;i<next.panels().size();i++)if(!next.lid(i)){
     var panel=next.panels().get(i);
     check(last.panels().stream().anyMatch(p->p==panel),"reuse the fixed tray faces");
    }
    last=next;
   }
  }
  var buffer=new ShadowProjection();
  float[] rim=new float[JewelCaseDisc.RIM_FLOATS];
  var random=new java.util.Random(12205);
  int quads=0,sides=0;
  for(int i=0;i<4096;i++){
   var pose=HOME.rotate(random.nextDouble()*6,random.nextDouble()*6).rotate(.13,.51);
   var panels=JewelCaseHinge.assemble(pose,random.nextFloat(),0).panels();
   float size=80+random.nextFloat()*1900,side=100+random.nextFloat()*1600;
   buffer.project(panels,size,side);
   float bottom=-Float.MAX_VALUE;
   for(int j=0;j<panels.size();j++){
    quads++;
    for(int k=0;k<4;k++){
     var point=panels.get(j).project(k==1||k==2?1:0,k>=2?1:0,size);
     bottom=Math.max(bottom,point.y());
     check(point.x()==buffer.outline[j][2*k]&&point.y()==buffer.outline[j][2*k+1],"unaltered outline");
    }
   }
   for(int j=0;j<panels.size();j++)for(int k=0;k<8;k+=2){
    float x=buffer.outline[j][k],y=buffer.outline[j][k+1];
    check(buffer.drop[j][k]==x+side*.020f+(y-bottom)*.027f
        &&buffer.drop[j][k+1]==bottom+side*.010f+(y-bottom)*.14f,"unchanged ground shadow");
   }
   var mesh=JewelCaseDisc.mesh(pose,.045*random.nextDouble());
   if(mesh.arcLength()<=0)continue;
   mesh.projectRim(rim);sides++;
   for(int k=0;k<rim.length/2;k++){
    var q=mesh.rim((k<=96?k:193-k)/96d,k<=96);
    check(Math.abs(rim[k*2]-q.x()/q.perspective())<1e-7
        &&Math.abs(rim[k*2+1]-q.y()/q.perspective())<1e-7,"194 rim samples and winding");
   }
  }
  System.out.println("PASS projection equivalence: "+quads+" quads, "+sides+" rims, "+(194*sides)+" projected rim points");
 }
 @SuppressWarnings("unchecked")
 private static void delayedDraws()throws Exception{
  var p=new Player();
  var coords=androidx.compose.ui.layout.LayoutCoordinates.class;
  var root=p.type.getDeclaredField("widgetRoot");root.setAccessible(true);
  root.set(p.frame,java.lang.reflect.Proxy.newProxyInstance(coords.getClassLoader(),new Class<?>[]{coords},
      (proxy,m,args)->m.getName().equals("isAttached")));
  var active=p.type.getDeclaredField("suppressionApplied");active.setAccessible(true);active.setBoolean(p.frame,true);
  ((androidx.compose.runtime.MutableState<Boolean>)value(p.frame,"ready")).setValue(true);
  var tick=method(p.type,"advanceOrbit",long.class);
  int frames=0;
  for(String action:new String[]{"enter","toggleHinge","toggleHinge","toggleDisc","toggleDisc","toggleOrbitFit","exit"}){
   if(action.equals("enter")||action.equals("exit"))p.show(action.equals("enter"));else p.action(action);
   var timer=(Timing)value(p.frame,"orbitTiming");
   long start=p.time();
   int paints=0;
   check(start!=0,"action started");
   while(p.time()!=0&&paints<150){
    float travel=(float)p.get("orbitTravel"),lift=(float)p.get("orbitLift"),disc=p.travel();
    int count=paints==6?10:paints==12?8:1;
    for(int k=0;k<count&&p.time()!=0;k++)tick.invoke(p.frame,p.time()+16_666_667L);
    check(Math.abs(travel-(float)p.get("orbitTravel"))<=.06801f,"entry cannot skip unseen poses");
    if(action.equals("exit")&&p.time()==0){
     // The open viewer hands off to the already-open booklet, then clears
     // the unused hinge state. There is no closing swing at that endpoint.
     check(lift==1f&&p.get("spread")==null&&(float)p.get("orbitTravel")==0,"open return lands on the booklet");
    }else check(Math.abs(lift-(float)p.get("orbitLift"))<=.06072f,"hinge cannot skip unseen poses "+action+" "+paints);
    // The first quarter of this parameter rotates the case, never the disc.
    // If it was consumed during the swing, require the identical square
    // docking pose and apply the original step bound to physical travel.
    boolean aligned=disc==0&&p.travel()>=JewelCaseDisc.ALIGN&&lift==1;
    if(aligned)check(JewelCaseDisc.parked((JewelCaseHinge.View)p.get("spread"))&&p.pose()==LATCHED,
        "alignment skipped without docking");
    check(Math.abs((aligned?JewelCaseDisc.ALIGN:disc)-p.travel())<=.04475f,"disc cannot skip unseen poses");
    timer.paint(start+=count*16_666_667L,500_000L,action);
    frames++;paints++;
   }
   check(p.time()==0&&paints>6,"each delayed action reaches its endpoint");
   check(timer.slow()!=null&&timer.slow().contains("limitedTicks="),"one slow-action summary");
  }
  check(p.travel()==0&&(float)p.get("orbitTravel")==0&&p.get("spread")==null,"clean exit after delayed draws");
  p.show(true);p.ticks(10);
  float before=(float)p.get("orbitTravel");
  p.show(false);p.ticks(1);
  check((float)p.get("orbitTravel")<before,"reverse immediately even with an outstanding paint");
  p.ticks(1);
  check(p.time()==0,"reversal settles");
  System.out.println("PASS "+frames+" simulated paints with 8/10 callbacks before one draw, all actions and reversal");
 }
 private static void hostCadence(){
  // Simulate the three reported entry paint gaps in both directions.
  // The original logs do not distinguish a missing host frame from a
  // delayed draw, so cover both schedules independently.
  for(long us:new long[]{35_962L,51_356L,161_837L,335_774L}){
   for(boolean entering:new boolean[]{true,false})for(boolean hostWaiting:new boolean[]{true,false}){
    float from=entering?.25f:.46f,target=entering?1:0;
    long start=1_000_000_000L,delay=us*1000L;
    var t=new Timing(entering?"ENTER":"EXIT",start,from);
    t.step(1,start);t.paint(start,0,"LID",from);
    float pos=from;
    long last=0;
    int frames=0,timers=0;
    for(long ns=8_000_000L;ns<delay;ns+=8_000_000L){
     if(ns%16_000_000L==0){t.timer(start+ns);timers++;}
     if(hostWaiting){
      if(ns<MAX_FRAME_STEP_NS||ns%16_000_000L!=0)continue;
      t.bridge();
     }else frames++;
     pos=advance(t.step(ns-last,hostWaiting?0:start+ns),pos,target);
     last=ns;
    }
    pos=advance(t.step(delay-last,start+delay),pos,target);
    t.paint(start+delay,457_000L,"LID",pos);
    check(Math.abs(pos-from)<=.06801f&&((pos>from)==entering),"single visible step across the gap");
    check(t.slow().contains("maxGapUs="+us+" ")&&t.slow().contains("maxHostGapUs="+(hostWaiting?us:8000)+" ")
        &&t.slow().contains("gapTimerTicks="+timers+" gapHostFrames="+(frames+1)+" "),"identify the delayed interval "+t.slow());
    int i=0;
    while(pos!=target&&i++<80){
     long now=start+delay+i*10_000_000L;
     pos=advance(t.step(10_000_000L,now),pos,target);t.paint(now,0,"LID",pos);
    }
    check(pos==target,"entry or exit completes after the gap");
   }
  }
  int samples=0;
  for(int hz:new int[]{30,60,90,120,144,165}){
   var clock=new Timing("OPEN",0);
   long dt=Math.round(1e9/hz),host=70_000_000_000L,wall=0;
   long priorDelay=0,jitter=Math.min(6_000_000L,Math.min(dt/2,MAX_FRAME_STEP_NS-dt));
   float open=0,close=1;
   for(int i=0;i<100;i++){
    long delay=(i&1)==0?0:jitter;
    long tick=dt+delay-priorDelay;
    priorDelay=delay;
    long step=clock.step(tick,host+=dt);
    check(step==dt,"host interval suppresses callback jitter");
    open=JewelCaseHinge.advance(open,true,step);
    close=JewelCaseHinge.advance(close,false,step);
    check(Math.abs(open+close-1)<.00001,"open and close are symmetric");
    clock.paint(wall+=tick,800_000,"HINGE");samples++;
   }
   check(open==1&&close==0,"both endpoints");
   long firstBridge=12_000_000>=dt+dt/2?dt:12_000_000;
   check(clock.step(12_000_000,0)==firstBridge,"only a late timer is limited to one measured step");
   clock.paint(wall+=12_000_000,1,"HINGE");
   check(clock.step(11_000_000,host+23_000_000)==11_000_000,"no double advance on clock resumption");
   clock.paint(wall+=11_000_000,1,"HINGE");
   check(clock.step(16_000_000,host)==16_000_000,"backward stamp falls back to elapsed time");
   check(clock.step(120_000_000,host+120_000_000)==18_000_000,"retain test.7 limit across clocks");
   check(clock.step(14_000_000,0)==0,"timer must respect pending paint");
  }
  System.out.println("PASS host cadence: "+samples+" jittered callbacks, reversals, clock changes and stalled draws");
 }
 private static void pacing(){
  for(int hz:new int[]{30,60,90,120,144,165}){
   long dt=Math.round(1e9/hz);
   float travel=0,lift=0,disc=0;
   int n=0;
   while(travel<1&&n<1000){travel=advance(dt,travel,1);n++;}
   check(Math.abs(n*dt-TRANSITION_NS)<=dt+5000,"orbit duration");
   n=0;
   while(lift<1&&n<1000){lift=JewelCaseHinge.advance(lift,true,dt);n++;}
   check(Math.abs(n*dt-560_000_000L)<=dt+5000,"hinge duration");
   n=0;
   while(disc<1&&n<1000){disc=JewelCaseDisc.advance(disc,true,dt);n++;}
   check(Math.abs(n*dt-760_000_000L)<=dt+5000,"pickup duration");
   for(int k=0;k<n+1;k++)disc=JewelCaseDisc.advance(disc,false,dt);
   check(disc==0,"disc seats on reverse");
   var spin=new DiscRotation();
   long start=1_000_000_000L;
   spin.sample("a",true,true,true,start);
   float last=0;
   for(long t=dt;t<900_000_000;t+=dt){
    float angle=spin.angleAt(start+t);
    check(angle>last,"monotonic spin independent of the 16ms timer");
    if(t/16_000_000!=(t-dt)/16_000_000)close(angle,spin.sample("a",true,true,true,start+t),"no double integration");
    last=angle;
   }
  }
  var timing=new Timing("ENTER",0);
  timing.paint(10_000_000,1_000_000,"LID");
  check(timing.slow()==null,"no per-frame logging");
  check(timing.summary(true).startsWith("ORBIT_FIRST_ENTER action=ENTER")&&
      timing.summary(true).contains("firstUs=10000 firstCanvasUs=1000 firstEntry=true"),"separate first wait and paint");
  check(new Timing("EXIT",0).summary(true)==null,"an exit is not the first entry");
  timing.paint(52_000_000,18_000_000,"TURN");
  check(timing.summary(true).startsWith("ORBIT_SLOW")&&timing.summary(true).contains("firstEntry=true")
      &&timing.slow().contains("firstCanvasUs=1000")&&!timing.slow().contains("firstEntry=true"),"one summary per slow entry");
  check(timing.slow().contains("gapStage=TURN")&&timing.slow().contains("maxGapUs=42000"),"action summary");
  System.out.println("PASS timing: 30/60/90/120/144/165 Hz synthetic clocks, no duplicated spin or idle output");
 }
 // Keep CPU timings informational. Geometry equivalence and input continuity
 // above are the deterministic gates on different machines.
 static final Pose[] poses=new Pose[512];
 static final int N=80000;
 static final float[] rim=new float[JewelCaseDisc.RIM_FLOATS];
 static final ShadowProjection buf=new ShadowProjection();
 static {for(int i=0;i<512;i++) poses[i]=HOME.rotate(i*.024,Math.sin(i*.2)*.5+1.1);}
 static double execute(int op,int i) {
  Pose p=poses[i&511];
  double sum=0;
  if(op==2) {
   var mesh=JewelCaseDisc.mesh(p,.01);
   if(mesh.arcLength()>0){
    mesh.projectRim(rim);
    for(int k=0;k<rim.length;k++)sum+=rim[k];
   }
   return sum;
  }
  var list=op==0?panels(viewAt(.64f+(i&511)/511f*.36f,HOME)):JewelCaseHinge.assemble(p,.3f+.7f*(i&511)/511,0).panels();
  buf.project(list,520,670);
  for(int q=0;q<list.size();q++)for(int j=0;j<8;j+=2)sum+=buf.outline[q][j]+buf.outline[q][j+1];
  for(int q=0;q<list.size();q++)for(int j=0;j<8;j+=2)sum+=buf.drop[q][j]+buf.drop[q][j+1];
  return sum;
 }
 static void profile(){
  var runtime=ManagementFactory.getThreadMXBean();
  var bean=runtime instanceof com.sun.management.ThreadMXBean b&&b.isThreadAllocatedMemorySupported()
      &&b.isThreadAllocatedMemoryEnabled()?b:null;
  for(int op=0;op<3;op++){
   long[] ns=new long[N];
   double s=0;
   for(int i=0;i<40000;i++)s+=execute(op,i);
   long alloc=bean==null?0:bean.getCurrentThreadAllocatedBytes();
   for(int i=0;i<N;i++){
    long start=System.nanoTime();s+=execute(op,i);ns[i]=System.nanoTime()-start;
   }
   long bytes=bean==null?-N:bean.getCurrentThreadAllocatedBytes()-alloc;

   Arrays.sort(ns);
   System.out.printf("GEOMETRY %s medianNs=%d p95Ns=%d bytesPerOp=%d checksum=%.2f%n",new String[]{"turn","hinge","rim"}[op],ns[N/2],ns[N*95/100],bytes/N,s);
  }
 }
 @SuppressWarnings("unchecked")
 static void finalPoseScheduling()throws Exception{
  var p=new Player();
  p.show(true);p.settle();
  var coords=androidx.compose.ui.layout.LayoutCoordinates.class;
  var root=p.type.getDeclaredField("widgetRoot");root.setAccessible(true);
  root.set(p.frame,java.lang.reflect.Proxy.newProxyInstance(coords.getClassLoader(),new Class<?>[]{coords},
      (proxy,m,args)->m.getName().equals("isAttached")));
  var active=p.type.getDeclaredField("suppressionApplied");active.setAccessible(true);active.setBoolean(p.frame,true);
  ((androidx.compose.runtime.MutableState<Boolean>)value(p.frame,"ready")).setValue(true);
  var advance=method(p.type,"advanceOrbit",long.class);
  var waiting=method(p.type,"awaitingDiscPaint");
  for(int mode=0;mode<4;mode++){
   p.action("toggleDisc");
   var t=(Timing)value(p.frame,"orbitTiming");
   long now=p.time();
   check(now!=0,"start motion");
   for(int i=0;p.time()!=0&&i<160;i++){
    advance.invoke(p.frame,now+=16_000_000L);
    if(p.time()!=0)t.paint(now,240000,"HINGE",1,(float)p.get("orbitLift"),p.travel(),false);
   }
   check(p.time()==0&&(boolean)waiting.invoke(p.frame),"last timer tick needs acknowledgement");
   float stop=p.travel();
   check(stop==(mode%2==0?1:0),"exact endpoint");
   advance.invoke(p.frame,now+50_000_000L);
   check(stop==p.travel(),"retry must never change the pose");
   if(mode==0)t.paint(now+3_000_000L,121000,"FREE");
   if(mode==1)t.finalCallback(now+16_000_000L);
   if(mode==2)t.retryFinal(now+97_000_000L);
   if(mode==3)p.action("clearOrbit");
   check(!(boolean)waiting.invoke(p.frame),"release terminal clock "+mode);
  }
  System.out.println("PASS generated closed pickup, reseat, timer ownership, no second motion, clear and timeout");
 }
 public static void main(String[] args)throws Exception{
  finalPoseScheduling();
  wheelChecks();projection();pacing();hostCadence();delayedDraws();profile();
 }
}
