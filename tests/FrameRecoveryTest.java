package io.github.tigerjx95.spwcdprobe;

import static io.github.tigerjx95.spwcdprobe.JewelCaseOrbit.*;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;
import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.Channel;

/** Uses production clocks with independent, synthetic time origins.
 * Only the two injected gaps came from the RC33 user sessions. */
public class FrameRecoveryTest {
 private static final long M=1_000_000L,S=1000*M;
 private static void replay(int screen,int hz,String action,long gap,boolean bridge){
  var t=new Timing(action,S);
  t.displayHz(screen);
  long dt=FramePacing.period(hz),stamp=91*S,now=S;
  long expect=Math.max(FramePacing.period(screen),dt);
  for(int i=1;i<=12;i++){
   check(t.step(dt,stamp+=dt)==dt,"steady frame");
   t.paint(now+=dt,400_000,"HINGE",.46f,.45f);
  }
  check(t.bridgeDelay()==expect+expect/2,"display and host "+screen+" "+hz);
  long step;
  if(bridge){
   step=t.step(32*M,0);
   step+=t.step(gap-32*M,stamp+=gap);
  }else step=t.step(gap,stamp+=gap);
  check(step==expect,"recovery "+step+" expected "+expect);
  t.paint(now+=gap,400_000,"HINGE",.46f,.49f);
  check(t.completed(false).contains("maxGapUs="+gap/1000),"raw gap retained");
  check(t.step(dt,stamp+dt)==dt,"wall time not repaid");
 }
 private static void pending(int hz,boolean timer){
  var t=new Timing("OPEN",S);
  t.displayHz(hz);
  long dt=FramePacing.period(hz),stamp=5*S,now=S;
  for(int i=0;i<10;i++){
   t.step(dt,stamp+=dt);t.paint(now+=dt,300_000,"HINGE");
  }
  long first=t.step(dt,stamp+dt);
  if(timer)t.bridge();
  check(first==dt&&t.step(44*M,timer?0:stamp+dt+44*M)==0&&t.step(3*M,stamp+dt+47*M)==0,"unpainted host pose has priority");
  t.paint(now+dt+47*M,300_000,"HINGE");
  check(t.step(dt,stamp+2*dt+47*M)==dt,"recovery on next visible frame");
 }
 private static void geometry(int hz,long duration){
  var axis=new FramePacing.Axis(duration);
  var projection=new JewelCaseHinge.Projection();
  var pose=HOME.rotate(.57,.34);
  for(boolean forward:new boolean[]{true,false}){
   long elapsed=0;
   float value=forward?0:1;
   for(int i=1;elapsed<duration;i++){
    long time=Math.min(duration,Math.round(i*1e9/hz));
    float before=value;
    value=axis.advance(value,forward,time-elapsed);
    elapsed=time;
    float expected=(float)((double)(forward?time:duration-time)/duration);
    check(value==expected&&(forward?value>before:value<before),"nanosecond progression");
    if(duration==JewelCaseHinge.SWING_NS){
     var a=projection.at(pose,value);
     check(a.equals(JewelCaseHinge.assemble(pose,expected,0)),"projection and painter order");
     for(var panel:a.panels())check(Double.isFinite(panel.center().perspective()),"invalid panel");
    }else check(viewAt(value,pose).equals(viewAt(expected,pose)),"continuous viewpoint");
   }
   check(value==(forward?1:0),"endpoint");
  }
  float up=axis.advance(0,true,10*M);
  for(int i=0;i<1000;i++)up=axis.advance(axis.advance(up,true,6*M),false,6*M);
  check(up==(float)(10.0*M/duration),"no drift in 1000 reversals");
  check(axis.advance(.5f,false,0)==.5f,"external pose change");
 }
 private static void spin()throws Exception{
  var dir=java.nio.file.Files.createTempDirectory("pacing-test");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",
      dir.resolve("plugin.spmod").toString(),"1.20.0",Channel.Steam));
  var executor=(java.util.concurrent.ExecutorService)value(plugin,"logWriter");
  try{
   for(var pack:DiscSettings.Packaging.values()){
    var fixture=new CaseLidBoundaryTest(plugin,pack,DiscSpeed.STANDARD);
    var h=fixture.h;
    fixture.motion.enter();fixture.motion.ready(h.now-S);fixture.motion.tick(h.now);
    var read=method(h.type,"playbackAtDraw",long.class);
    float published=h.angle();
    float angle=(float)read.invoke(h.frame,h.now+9*M);
    check(angle==h.rotation.angleAt(h.now+9*M)&&angle>published&&h.angle()==published,"independent draw");
    method(h.type,"recordDiscPose",boolean.class,float.class).invoke(h.frame,true,angle);
    method(h.type,"stopForLid",long.class).invoke(h.frame,h.now+14*M);
    check((float)read.invoke(h.frame,h.now+S)==angle,"stop on projected angle");
    var begin=method(h.type,"beginPacing",String.class,long.class,long.class);
    var painted=method(h.type,"paintedPacing",long.class,DiscTransition.Phase.class,boolean.class);
    for(int i=1;i<=2;i++){
     begin.invoke(h.frame,"SPIN",1L,h.now);
     for(int x=0;x<=64;x++)painted.invoke(h.frame,h.now+32*M*x,DiscTransition.Phase.OPEN,false);
     check(value(h.frame,"pacing")==null,"sample shuts off");
    }
   }
   executor.submit(()->{}).get(10,java.util.concurrent.TimeUnit.SECONDS);
   var lines=java.nio.file.Files.readAllLines(dir.resolve("cd-sample.log"));
   for(var pack:DiscSettings.Packaging.values())for(int i=1;i<=2;i++){
    String match="packaging="+pack+" lidId=1 occurrence="+i+" end=WINDOW";
    check(lines.stream().filter(s->s.contains(" FRAME_PACING action=SPIN ")&&s.contains(match)
        &&s.contains("hostHz=NA stampHz=NA drawHz=31.3")&&s.endsWith("drawBins=0/0/0/63/0/0/0")).count()==1,
        "one complete log per bounded rotation sample "+match);
   }
   System.out.println("PASS projected angle, held handoff and bounded rotation logs for both packages");
  }finally{
   executor.shutdownNow();
   java.nio.file.Files.deleteIfExists(dir.resolve("cd-sample.log"));
   java.nio.file.Files.deleteIfExists(dir);
  }
 }
 public static void main(String[] args)throws Exception{
  spin();
  int n=0;
  for(int hz:new int[]{60,100,120,144,165}){
   geometry(hz,JewelCaseHinge.SWING_NS);
   geometry(hz,TRANSITION_NS);
   pending(hz,true);pending(hz,false);
   for(int screen:new int[]{0,60,hz,165})for(boolean bridge:new boolean[]{false,true}){
    replay(screen,hz,"OPEN",166_083_000L,bridge);
    replay(screen,hz,"ENTER",233_198_000L,bridge);
    n+=2;
   }
  }
  System.out.println("PASS "+n+" long gap replays incl. mixed display/host rates, coalesced pose, 500/560 ms paths and 10000 reversals");
 }
}
