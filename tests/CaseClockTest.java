package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.BroadcastFrameClock;
import androidx.compose.runtime.MutableState;
import androidx.compose.ui.layout.LayoutCoordinates;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;

/** Drive the real effect and timer on the EDT. No sleep, display, GPU or player session required. */
public final class CaseClockTest {
 private static final long MS=1_000_000L;
 private record Completion(CoroutineContext context) implements Continuation<Unit>{
  public CoroutineContext getContext(){return context;}
  public void resumeWith(Object result){kotlin.ResultKt.throwOnFailure(result);}
 }
 private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 private static Field field(Object owner,String name)throws Exception{
  var f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f;
 }
 private static final class View {
  final CdPageProbePlugin plugin;
  final Object frame;
  final DiscTransition motion;
  final MutableState<?> request;
  View(boolean open)throws Exception{
   this(open,Boolean.getBoolean("spw.digitaldisc.rc25Timing")?"HOST_FIRST":"LID_HOST");
  }
  @SuppressWarnings("unchecked")
  View(boolean open,String mode)throws Exception{
   plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
   field(plugin,"running").setBoolean(plugin,true);
   check(mode.equals(field(plugin,"caseClockPolicy").get(plugin)),"expected "+mode);
   var constructor=Class.forName(CdPageProbePlugin.class.getName()+"$Frame").getDeclaredConstructors()[0];
   constructor.setAccessible(true);frame=constructor.newInstance(plugin);
   var coords=LayoutCoordinates.class;
   field(frame,"widgetRoot").set(frame,Proxy.newProxyInstance(coords.getClassLoader(),new Class<?>[]{coords},(o,m,a)->true));
   field(frame,"suppressionApplied").setBoolean(frame,true);
   field(frame,"secondary").setBoolean(frame,true);
   ((MutableState<Boolean>)field(frame,"ready").get(frame)).setValue(true);
   request=(MutableState<?>)field(frame,"entryFrameRequest").get(frame);
   motion=(DiscTransition)field(frame,"motion").get(frame);
   motion.setStyle(DiscMotionStyle.JEWEL_CASE);motion.enter();
   long now=System.nanoTime();
   motion.ready(now-(open?900:240)*MS);
   if(open)motion.tick(now);
   ((MutableState<DiscTransition.Pose>)field(frame,"pose").get(frame)).setValue(motion.pose());
   field(frame,"drawnEntryPose").set(frame,motion.pose());
  }
  void call(String method,Class<?>[] sig,Object... args)throws Exception{
   var f=frame.getClass().getDeclaredMethod(method,sig);f.setAccessible(true);f.invoke(frame,args);
  }
  void timer(long now)throws Exception{call("advanceFromTimer",new Class<?>[]{long.class},now);}
  void bind(Object token,CoroutineContext clock)throws Exception{
   call("driveEntryFrames",new Class<?>[]{Object.class,Continuation.class},token,new Completion(clock));
  }
  boolean lost()throws Exception{return field(frame,"entryClockTimedOut").getBoolean(frame);}
  long last()throws Exception{return field(frame,"lastEntryFrame").getLong(frame);}
  float travel()throws Exception{return (float)((MutableState<?>)field(frame,"orbitTravel").get(frame)).getValue();}
  @SuppressWarnings("unchecked")
  void set(String name,Object value)throws Exception{
   ((MutableState<Object>)field(frame,name).get(frame)).setValue(value);
  }
  void viewer(DiscSettings.Packaging pack,boolean open)throws Exception{
   field(frame,"casePackaging").set(frame,pack);
   set("orbitShown",true);set("orbitTravel",1f);
   set("orbitOpen",open);set("orbitLift",open?1f:0f);
  }
  float lift()throws Exception{return (float)((MutableState<?>)field(frame,"orbitLift").get(frame)).getValue();}
  void hinge()throws Exception{call("toggleHinge",new Class<?>[]{long.class},System.nanoTime());}
  FrameTrace trace()throws Exception{return (FrameTrace)field(frame,"pacing").get(frame);}
  JewelCaseOrbit.Timing timing()throws Exception{return (JewelCaseOrbit.Timing)field(frame,"orbitTiming").get(frame);}
  void show(boolean state)throws Exception{call("showOrbit",new Class<?>[]{boolean.class},state);}
 }
 private static void startup()throws Exception{
  View a=new View(false);long now=System.nanoTime();
  var first=a.motion.pose();a.timer(now);Object ticket=a.request.getValue();
  check(ticket!=null,"subscription");
  var clock=new BroadcastFrameClock();a.bind(ticket,clock);
  for(int i:new int[]{16,34,48,128,499})a.timer(now+i*MS);
  check(!a.lost()&&a.request.getValue()==ticket&&a.motion.pose().equals(first),"no speculative first step");
  a.timer(now+500*MS);
  check(a.lost()&&a.request.getValue()==null&&!a.motion.pose().equals(first),"missing initial callback recovery");
  var recovered=a.motion.pose();clock.sendFrame(now+520*MS);
  check(a.motion.pose().equals(recovered)&&!clock.getHasAwaiters(),"reject late first frame");
  View b=new View(false);b.timer(now);
  b.bind(b.request.getValue(),EmptyCoroutineContext.INSTANCE);
  check(b.lost()&&b.request.getValue()==null,"no frame clock should immediately relinquish ownership");
  View c=new View(false);var before=c.motion.pose();
  field(c.frame,"widgetRoot").set(c.frame,null);c.timer(System.nanoTime());
  check(c.request.getValue()==null&&!c.motion.pose().equals(before),"detached window keeps RC24 fallback");
 }
 private static void ownership()throws Exception{
  View v=new View(false);v.timer(System.nanoTime());
  Object token=v.request.getValue();var clock=new BroadcastFrameClock();v.bind(token,clock);
  clock.sendFrame(System.nanoTime());long last=v.last();
  var pose=v.motion.pose();field(v.frame,"drawnEntryPose").set(v.frame,pose);
  for(int t : new int[]{16,34,48,133,190,240,499})v.timer(last+t*MS);
  check(v.request.getValue()==token&&v.motion.pose().equals(pose)&&!v.lost(),"no timer bridge during a host stall");
  v.timer(last+500*MS);
  var after=v.motion.pose();
  check(v.lost()&&v.request.getValue()==null&&!after.equals(pose),"running clock timeout");
  clock.sendFrame(last+550*MS);
  check(v.motion.pose().equals(after)&&!clock.getHasAwaiters(),"reject expired callback");
  View r=new View(true);r.show(true);long now=System.nanoTime();
  Object current=r.request.getValue();
  r.timer(now+50*MS);check(current!=null&&r.travel()==0,"viewer waits for Compose");
  var viewer=new BroadcastFrameClock();r.bind(current,viewer);
  field(r.frame,"orbitFrameTime").setLong(r.frame,System.nanoTime()-16*MS);
  viewer.sendFrame(System.nanoTime());float p=r.travel();
  check(p>0&&p<=.06801f,"first viewer step cap");
  var timing=(JewelCaseOrbit.Timing)field(r.frame,"orbitTiming").get(r.frame);
  timing.paint(r.last(),MS,"LID",p);
  for(int t : new int[]{35,50,115,174,245,499})r.timer(r.last()+t*MS);
  check(r.request.getValue()==current&&r.travel()==p,"retain a live viewer subscription");
  r.show(false);check(r.request.getValue()==current,"reversal does not create another owner");
  field(r.frame,"orbitFrameTime").setLong(r.frame,System.nanoTime()-16*MS);
  viewer.sendFrame(System.nanoTime()+16*MS);
  check(r.travel()<p,"reversal advances from displayed pose");
  View hidden=new View(true);hidden.show(true);
  var old=new BroadcastFrameClock();Object prior=hidden.request.getValue();hidden.bind(prior,old);
  hidden.call("holdWindowPresentation",new Class<?>[]{boolean.class,long.class},true,System.nanoTime());
  old.sendFrame(System.nanoTime());
  check(hidden.request.getValue()==null&&!old.getHasAwaiters()&&hidden.travel()==0,"minimized view rejects old ticket");
  hidden.call("holdWindowPresentation",new Class<?>[]{boolean.class,long.class},false,System.nanoTime());
  hidden.timer(System.nanoTime());
  check(hidden.request.getValue()!=null&&hidden.request.getValue()!=prior&&!hidden.lost(),"restore re-enrols");
 }
 @SuppressWarnings("unchecked")
 private static void returning()throws Exception{
  View v=new View(true);AtomicInteger handoffs=new AtomicInteger();
  ((MutableState<Object>)field(v.frame,"passPainter").get(v.frame)).setValue(new Object());
  long now=System.nanoTime();
  v.call("closeMotion",new Class<?>[]{long.class,Runnable.class,boolean.class},now,(Runnable)handoffs::incrementAndGet,true);
  var pose=v.motion.pose();Object token=v.request.getValue();
  v.timer(now);v.timer(now+120*MS);
  check(handoffs.get()==1&&v.motion.pose().equals(pose)&&token!=null,"primary preparation without a timer pose");
  var host=new BroadcastFrameClock();v.bind(token,host);host.sendFrame(System.nanoTime());
  var shown=v.motion.pose();long last=v.last();v.timer(last+150*MS);
  check(v.motion.pose().equals(shown)&&handoffs.get()==1,"no timer competition on return");
  for(int dt=500;dt<2200&&!v.motion.finished();dt+=16){
   field(v.frame,"drawnEntryPose").set(v.frame,v.motion.pose());
   v.timer(last+dt*MS);
  }
  host.sendFrame(last+2300*MS);
  check(v.motion.finished()&&handoffs.get()==1&&!host.getHasAwaiters(),"complete a return once even on permanent silence");
 }
 // Exercise the real Kotlin suspend loop with a Compose clock and the timings
 // observed on RC34. No sleep, Direct3D calls or play-state assumptions.
 private static void lidClock()throws Exception{
  for(var pack:DiscSettings.Packaging.values())for(boolean closing:new boolean[]{false,true}){
   View v=new View(true);v.viewer(pack,closing);v.hinge();
   Object token=v.request.getValue();
   var clock=new BroadcastFrameClock();v.bind(token,clock);
   long start=field(v.frame,"pendingCaseSince").getLong(v.frame);
   float initial=v.lift();
   v.timer(start+180*MS);
   check(clock.getHasAwaiters()&&v.lift()==initial,"wait for first host frame "+pack);
   field(v.frame,"orbitFrameTime").setLong(v.frame,System.nanoTime()-10*MS);
   clock.sendFrame(10*MS);
   float first=v.lift();
   check(closing?first<initial:first>initial,"host supplies first step "+pack);
   v.timing().paint(v.last(),MS,"HINGE",1f,first);
   for(long us:new long[]{16000,34000,116926,162126,188413,412888,499999}){
    v.timer(v.last()+us*1000);
    check(v.lift()==first&&v.request.getValue()==token&&!v.lost(),"timer moved a hinge at "+us);
   }
   String info=v.trace().summary("TEST");
   check(info.contains("bridges=0 ")&&info.contains("clockPolicy=LID_HOST timerHeld=8 timerCalls=0 clockLoss=none"),info);
   check(v.timing().context().contains("drawRequests=0 "),"no timer retry");
   // Reverse while the first request is still live, then resume after a long gap.
   v.hinge();check(v.request.getValue()==token,"one live subscription on reversal");
   field(v.frame,"orbitFrameTime").setLong(v.frame,System.nanoTime()-413*MS);
   clock.sendFrame(423*MS);
   check(closing?v.lift()>first:v.lift()<first,"resumed in requested direction");
   check(Math.abs(first-v.lift())<.062f,"bounded host recovery");
   // A newly requested operation must reject the previous subscription
   // even if a clock turns up after the timeout.
   View late=new View(true);late.viewer(pack,closing);late.hinge();
   var stale=new BroadcastFrameClock();Object ticket=late.request.getValue();
   late.bind(ticket,stale);
   long at=field(late.frame,"pendingCaseSince").getLong(late.frame);
   late.timer(at+500*MS);
   check(late.lost()&&late.request.getValue()==null&&late.lift()!=initial,"startup recovery");
   var loss=late.trace().summary("TEST");
   check(loss.contains("timerCalls=1 clockLoss=startup"),loss);
   float stopped=late.lift();late.hinge();
   var next=late.request.getValue();check(next!=null&&next!=ticket&&!late.lost(),"rearm on new command");
   stale.sendFrame(600*MS);
   check(!stale.getHasAwaiters()&&late.request.getValue()==next&&late.lift()==stopped,"late frame ignored");
   var current=new BroadcastFrameClock();late.bind(next,current);
   field(late.frame,"orbitFrameTime").setLong(late.frame,System.nanoTime()-80*MS);
   current.sendFrame(710*MS);
   check(late.lift()==initial&&!current.getHasAwaiters()&&late.request.getValue()==null,"terminal frame releases clock");
  }
  View closed=new View(true);closed.viewer(DiscSettings.Packaging.JEWEL,false);
  closed.call("toggleDisc",new Class<?>[0]);
  check(closed.trace().summary("TEST").contains("clockPolicy=LID_HOST "),"closed pickup owns the hinge");
  View open=new View(true);open.viewer(DiscSettings.Packaging.JEWEL,true);
  open.call("toggleDisc",new Class<?>[0]);
  check(open.trace().summary("TEST").contains("clockPolicy=RC24 "),"open pickup stays unchanged");
  View reset=new View(true);reset.viewer(DiscSettings.Packaging.GATEFOLD,false);
  reset.call("requestOrbitFrames",new Class<?>[]{String.class},"RESET");
  check(reset.trace().summary("TEST").contains("clockPolicy=RC24 "),"pure reset");
 }
 private static void kotlinLifecycle(){
  var clock=new BroadcastFrameClock();
  var done=new AtomicInteger();var errors=new AtomicInteger();
  var calls=new java.util.ArrayList<Long>();
  LidFrameClock.runLidFrames(stamp->{calls.add(stamp);return calls.size()<3;},
       done::incrementAndGet,e->errors.incrementAndGet(),new Completion(clock));
  for(long stamp:new long[]{10*MS,20*MS,188_413_000L})clock.sendFrame(stamp);
  check(calls.equals(java.util.List.of(10*MS,20*MS,188_413_000L))
        &&done.get()==1&&errors.get()==0&&!clock.getHasAwaiters(),"one callback per stamp, no pending loop");
  LidFrameClock.runLidFrames(stamp->{throw new IllegalStateException();},
       done::incrementAndGet,e->errors.incrementAndGet(),new Completion(clock));
  clock.sendFrame(201*MS);
  check(done.get()==2&&errors.get()==1&&!clock.getHasAwaiters(),"failed frame releases effect");
  LidFrameClock.runLidFrames(stamp->{throw new java.util.concurrent.CancellationException();},
       done::incrementAndGet,e->errors.incrementAndGet(),new Completion(clock));
  try{clock.sendFrame(211*MS);throw new AssertionError("lost cancellation");}
  catch(java.util.concurrent.CancellationException expected){
   check(done.get()==3&&errors.get()==1&&!clock.getHasAwaiters(),"cancellation only releases the effect");
  }
 }
 private static void sampling(){
  var p=new CaseWaitProbe(MS,false);p.painted(19*MS);
  p.observe(MS,77*MS,78*MS,"WAITING","SWAP");
  p.observe(19*MS,67*MS,68*MS,"RUNNABLE","FLUSH");
  p.observe(19*MS,145*MS,146*MS,"WAITING","DRAW");
  p.painted(151*MS);p.painted(161*MS);
  String note=p.finish(51,"ENTER");
  check(note.contains("gapUs=132000")&&note.contains("earlyRender=FLUSH")&&note.contains("lateRender=DRAW")&&!note.contains("SWAP"),note);
  var quick=new CaseWaitProbe(MS,false);quick.painted(21*MS);
  check(quick.finish(2,"OPEN")==null,"fast sample must not log");
  var q=new CaseWaitProbe(MS,false);q.observe(MS,41*MS,43*MS,"WAITING","SWAP");q.painted(42*MS);
  check(q.finish(4,"RETURN").contains("earlyRender=NONE"),"sample ending after paint must be rejected");
 }
 // Run unchanged against extracted RC34 and RC35 classes. This simulates
 // missing callbacks, not GPU rendering time. Counts are per simulated gap.
 private static void replay(String expected)throws Exception{
  check(expected.equals("LID_HOST")||expected.equals("RC24"),"policy");
  long[] gaps={116926,188413,412888};
  for(int i=0;i<gaps.length;i++){
   var v=new View(true,expected);
   v.viewer(i==2?DiscSettings.Packaging.GATEFOLD:DiscSettings.Packaging.JEWEL,i==2);
   v.hinge();
   var clock=new BroadcastFrameClock();
   v.bind(v.request.getValue(),clock);
   field(v.frame,"orbitFrameTime").setLong(v.frame,System.nanoTime()-10*MS);
   clock.sendFrame(10*MS);
   float first=v.lift();long last=v.last();
   var timing=v.timing();
   timing.paint(last,MS,"HINGE",1f,first);
   for(int ms=16;ms*1000<gaps[i];ms+=16)v.timer(last+ms*MS);
   var trace=v.trace().summary("TEST");
   boolean held=expected.equals("LID_HOST");
   check(!v.lost()&&clock.getHasAwaiters(),"lost host before watchdog");
   check(held==(v.lift()==first),"timer advancement in "+expected);
   check(held==trace.contains(" bridges=0 "),"bridge in "+expected);
   check(held==timing.context().contains("drawRequests=0 "),"retry in "+expected);
   System.out.println("replay "+expected+" gapUs="+gaps[i]+" "+trace+" "+timing.context());
   field(v.frame,"orbitFrameTime").setLong(v.frame,System.nanoTime()-10*MS);
   clock.sendFrame(10*MS+gaps[i]*1000L);
   check(!held||v.lift()!=first,"host resumes after wait");
   v.call("holdWindowPresentation",new Class<?>[]{boolean.class,long.class},true,System.nanoTime());
   clock.sendFrame(600*MS);
   check(!clock.getHasAwaiters(),"release after replay");
  }
 }
 public static void main(String[] args)throws Exception{
  if(args.length==2&&"--replay".equals(args[0])){
   javax.swing.SwingUtilities.invokeAndWait(()->{
    try{replay(args[1]);}catch(Exception ex){throw new AssertionError(ex);}
   });
   return;
  }
  check("NO_WINDOW".equals(CaseFrameRequest.backend(null))&&!CaseFrameRequest.direct3D(null),"missing window");
  sampling();
  String previous=System.clearProperty("spw.digitaldisc.rc24Timing");
  String trial=System.clearProperty("spw.digitaldisc.rc25Timing");
  try{
   var normal=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
   check("LID_HOST".equals(field(normal,"caseClockPolicy").get(normal)),"RC35 uses the host for case lids");
   javax.swing.SwingUtilities.invokeAndWait(()->{
    try{startup();ownership();returning();lidClock();kotlinLifecycle();}
    catch(Exception ex){throw new AssertionError(ex);}
   });
   System.setProperty("spw.digitaldisc.rc25Timing","true");
   System.setProperty("spw.digitaldisc.rc24Timing","true");
   var forced=new CdPageProbePlugin(new PluginContext("test","1.22.0",".","1.20.0",Channel.Steam));
   check("RC24".equals(field(forced,"caseClockPolicy").get(forced)),"rollback takes priority");
   System.clearProperty("spw.digitaldisc.rc24Timing");
   javax.swing.SwingUtilities.invokeAndWait(()->{
    try{startup();ownership();returning();}
    catch(Exception ex){throw new AssertionError(ex);}
   });
  }finally{
   if(previous==null)System.clearProperty("spw.digitaldisc.rc24Timing");else System.setProperty("spw.digitaldisc.rc24Timing",previous);
   if(trial==null)System.clearProperty("spw.digitaldisc.rc25Timing");else System.setProperty("spw.digitaldisc.rc25Timing",trial);
  }
  System.out.println("PASS RC35 Kotlin lid clock, both cases, single ownership, timeout, reversal, cancellation, handoff, RC25 and rollback");
 }
}
