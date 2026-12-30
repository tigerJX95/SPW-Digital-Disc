package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import org.jetbrains.skia.*;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.Packaging.*;
import static io.github.tigerjx95.spwcdprobe.TransitionWarmup.Key;
import static io.github.tigerjx95.spwcdprobe.TransitionWarmup.Page.*;

/** Replay on both an immediate surface and a host-like second recorder.
 * Neither destination can gain pixels, lose alpha or inherit a transform. */
public final class TransitionWarmupTest {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static long ms(long n){return n*1_000_000L;}
 private static final Key jewel=new Key(JEWEL,true),paper=new Key(GATEFOLD,true),roll=new Key(null,true);
 private static long checked;
 private static int[] pixels(Surface s){
  try(var snap=s.makeImageSnapshot();var b=Bitmap.Companion.makeFromImage(snap)){
   int[] p=new int[b.getWidth()*b.getHeight()];
   for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)p[y*b.getWidth()+x]=b.getColor(x,y);
   return p;
  }
 }
 private static void paint(Surface s,Picture picture,boolean record){
  var dst=s.getCanvas();int d=dst.getSaveCount();
  if(record){
   try(var rec=new PictureRecorder()){
    var child=rec.beginRecording(0,0,s.getWidth(),s.getHeight(),null);
    picture.playback(child,null);
    try(var recorded=rec.finishRecordingAsPicture()){
     check(recorded.getApproximateOpCount()>20,"empty nested sample");
     recorded.playback(dst,null);
    }
   }
  }else picture.playback(dst,null);
  check(d==dst.getSaveCount(),"unbalanced layer after replay");
 }
 private static void sample(Key key)throws Exception{
  try(var surface=Surface.Companion.makeRasterN32Premul(214,130);
      var samples=TransitionSamples.record(key,()->false)){
   int steps=key.packaging()==null?1:key.packaging()!=JEWEL?8:key.generatedJewelCd()?11:14;
   check(samples.count()==steps,"actual recordings "+key);
   int plan=TransitionSamples.plan(key);
   for(var step:TransitionSamples.Step.values()){
    int i=step.ordinal();
    if((plan&step.bit())==0){
     try{samples.get(i);throw new AssertionError("unexpected recording "+step);}
     catch(IndexOutOfBoundsException expected){continue;}
    }
    var part=samples.get(i);var pic=part.picture();
    check(pic.getApproximateOpCount()>20,"empty picture");
    if(part.name().equals("EDGE")&&key.vinyl()&&!key.custom())check("EDGE".equals(part.tray()),"missing exposed rim");
    if(part.name().equals("MOVE"))check("LOOSE".equals(part.tray()),"transferring disc");
    if(part.name().equals("CLOSED")||part.name().startsWith("EARLY_"))check("HIDDEN".equals(part.tray()),"first lid");
    if(List.of("FACE","REVEAL","INSIDE").contains(part.name()))check("FACE".equals(part.tray()),"mounted disc");
    for(int bg:new int[]{0,0x7a742f8b,0xff2698c0}){
     var c=surface.getCanvas();c.clear(bg);
     try(var ink=new Paint()){
      ink.setColor(0xb0e43d71);c.drawRect(Rect.Companion.makeXYWH(44,7,61,61),ink);
     }
     c.save();
     try{
      c.translate(8.75f,3.125f);c.scale(1.08f,1.12f);
      c.clipRect(5,8,159,92,true);
      int[] before=pixels(surface);
      for(boolean recorded:new boolean[]{false,true}){
       paint(surface,pic,recorded);
       check(java.util.Arrays.equals(before,pixels(surface)),"pixel leak: "+key+" "+part.name());
       checked+=before.length;
      }
     }finally{c.restore();}
    }
   }
   System.out.println("PASS "+key+" "+steps+" invisible full recordings");
  }
 }
 static void priority(Key key)throws Exception{
  var log=new ArrayList<String>();
  try(var session=new TransitionWarmup(log::add);var surface=Surface.Companion.makeRasterN32Premul(210,122)){
   long t=ms(1);int[] jobs={0};Executor direct=r->{jobs[0]++;r.run();};
   session.idle(key,t,()->true,direct,PRIMARY);
   // Entry interrupts before the primary page has submitted even one sample.
   session.idle(null,t+ms(100),()->true,direct);
   session.idle(null,t+ms(3200),()->true,direct);
   t+=ms(5700);
   for(int i=0;i<TransitionSamples.countFor(key);i++){
    boolean viewer=i<3;
    long ticket=session.idle(key,t,()->true,direct,viewer?VIEWER:PRIMARY);
    check(ticket>0&&session.submit(ticket,key,t+ms(1),surface.getCanvas()),"ticket "+i);
    t+=ms(300);
   }
   var sequence=log.stream().filter(l->l.contains("state=SUBMIT ")).map(l->l.split("step=")[1].split(" ")[0]).toList();
   check(sequence.equals(key.generatedJewelCd()?
        List.of("CLOSED","REVEAL","INSIDE","ENTRY","LATCH","MOVE","FACE","TURN","RETURN","FRONT","BAND"):
        key.packaging()==JEWEL?
        List.of("EARLY_050","EARLY_075","EDGE","ENTRY","CLOSED","LATCH","MOVE","FACE","TURN","RETURN","FRONT","BAND","REVEAL","INSIDE"):
        List.of("CLOSED","EDGE","MOVE","ENTRY","LATCH","FACE","TURN","RETURN")),"viewer order "+sequence);
   check(jobs[0]==1&&session.complete(key),"reuse idle job across first entry");
   check(!session.complete(new Key(key.packaging(),key.vinyl(),!key.custom())),"separate local and generated");
  }
  System.out.println("PASS viewer priorities, no repeated work, retained batch "+key);
 }
 // Model 100 ms observation polls. These are virtual clocks, not GPU timings.
 static void secondary(int prior,int polls,int gapMs)throws Exception{
  var events=new ArrayList<String>();
  try(var session=new TransitionWarmup(events::add,true);var surface=Surface.Companion.makeRasterN32Premul(210,122)){
   var c=surface.getCanvas();c.clear(0x7e304859);var old=pixels(surface);
   long t=ms(1);int[] jobs={0};Executor direct=r->{jobs[0]++;r.run();};
   if(prior>0){
    session.idle(jewel,t,()->true,direct,PRIMARY);
    for(int i=0;i<prior;i++){
     t+=ms(300);long ticket=session.idle(jewel,t,()->true,direct,PRIMARY);
     check(ticket>0&&session.submit(ticket,jewel,t+ms(1),c),"primary "+i);
    }
   }
   for(int i=0;i<9;i++){
    t+=ms(100);
    check(session.idle(jewel,t,()->true,direct,ENTERING)==0,"drawing during entry");
   }
   check(jobs[0]==1&&session.progress(jewel).contains("warm="+prior+"/14 "),"entry starts/reuses worker");
   int done=0;
   for(int i=0;i<polls;i++){
    t+=ms(100);long ticket=session.idle(jewel,t,()->true,direct,SECONDARY);
    if(ticket==0)continue;
    check(session.submit(ticket,jewel,t+ms(1),c),"booklet submit "+i);
    check(session.idle(jewel,t+ms(2),()->true,direct,SECONDARY)==0,"burst");
    if(++done==1&&gapMs>0)session.coolDown(t+ms(gapMs),ms(gapMs));
   }
   var seq=events.stream().filter(l->l.contains("page=SECONDARY step=")).map(l->l.split("step=")[1].split(" ")[0]).toList();
   check(seq.size()>=3&&seq.subList(0,3).equals(List.of("FRONT","BAND","TURN")),"priority "+seq);
   check(done+prior==14&&session.complete(jewel)&&jobs[0]==1,"completion "+done);
   check(session.progress(jewel).equals(" warm=14/14 warmFront=true warmBand=true warmTurn=true warm050=true warm075=true warmEdge=true warmReveal=true warmInside=true"),"diagnostics");
   check(java.util.Arrays.equals(old,pixels(surface)),"booklet draw leaked");
   System.out.println("PASS secondary prior="+prior+" polls="+polls+" gapMs="+gapMs+" "+seq);
  }
 }
 // Native RC38 simulation. No ticket, no canvas update, no cooldown or
 // fake completion regardless of the duration of the open booklet.
 static void recordOnly(Key route,int prior)throws Exception{
  var events=new ArrayList<String>();
  var jobs=new ArrayList<Runnable>();
  try(var w=new TransitionWarmup(events::add);var surface=Surface.Companion.makeRasterN32Premul(210,122)){
   var c=surface.getCanvas();c.clear(0x84263d99);
   long t=ms(1);
   check(w.recording(route).equals("IDLE"),"initial recording");
   w.idle(route,t,()->true,jobs::add,prior>0?PRIMARY:ENTERING);
   check(jobs.size()==1&&w.recording(route).equals("PENDING"),"deferred worker");
   jobs.getFirst().run();
   check(w.recording(route).equals("READY"),"recording available");
   for(int i=0;i<prior;i++){
    long id=w.idle(route,t+=ms(300),()->true,jobs::add,PRIMARY);
    check(id>0&&w.submit(id,route,t+ms(1),c),"primary replay");
   }
   long stale=w.idle(route,t+=ms(300),()->true,jobs::add,PRIMARY);
   check(stale>0,"outstanding primary");
   check(w.idle(route,t+=ms(1),()->true,jobs::add,ENTERING)==0&&!w.requested(stale),"withdraw on visibility edge");
   check(!w.submit(stale,route,t+ms(1),c),"late primary draw");
   int total=route.generatedJewelCd()?11:14;
   String before=w.progress(route);int[] old=pixels(surface);
   for(int i=0;i<600;i++){
    t+=ms(100);
    check(w.idle(route,t,()->true,jobs::add,i<8?ENTERING:SECONDARY)==0,"unwanted secondary replay");
   }
   check(jobs.size()==1&&w.recording(route).equals("READY"),"one recording while visible");
   check(!w.complete(route)&&w.progress(route).equals(before)&&before.contains("warm="+prior+"/"+total+" "),"history not overwritten");
   check(events.stream().filter(l->l.contains("state=RECORDED ")).count()==1,"one diagnostic");
   check(events.stream().noneMatch(l->l.contains("page=SECONDARY step=")),"no secondary samples");
   long next=w.idle(route,t+=ms(300),()->true,jobs::add,VIEWER);
   check(next>0&&w.submit(next,route,t+1,c),"resume in viewer");
   String first=route.generatedJewelCd()?(prior==0?"CLOSED":"REVEAL"):(prior==0?"EARLY_050":"EARLY_075");
   int after=prior+1;
   check(events.getLast().contains("step="+first+" "),"viewer picks the next missing early pose");
   check(w.recent(route,t+ms(50)+1).contains("lastWarmStep="+first+" lastWarmPage=VIEWER sinceWarmUs=50000"),"last submission time");
   check(w.recent(new Key(GATEFOLD,false),t+ms(50)).contains("lastWarmStep=NONE"),"wrong route");
   check(java.util.Arrays.equals(old,pixels(surface)),"visible pixels changed");
   w.idle(null,t+=ms(1),()->true,jobs::add);w.idle(null,t+=ms(9001),()->true,jobs::add);
   check(w.recording(route).equals("IDLE")&&w.progress(route).contains("warm="+after+"/"+total+" "),"hidden batch retired without losing history");
   w.close();
   check(w.progress(route).contains("warm=0/"+total+" ")&&w.recording(route).equals("IDLE")&&w.recent(route,t+ms(100)).contains("lastWarmStep=NONE"),"reload clears history");
  }
  System.out.println("PASS RC38 no secondary submissions across 600 polls, stale ticket and viewer reuse "+route+" prior="+prior);
 }
 static void immediate()throws Exception{
  var events=new ArrayList<String>();
  try(var session=new TransitionWarmup(events::add,true);var surface=Surface.Companion.makeRasterN32Premul(210,122)){
   Executor direct=Runnable::run;
   session.idle(jewel,ms(1),()->true,direct,ENTERING);
   long pending=session.idle(jewel,ms(301),()->true,direct,SECONDARY);
   check(pending>0,"first ticket");session.withdraw(pending);
   check(!session.submit(pending,jewel,ms(302),surface.getCanvas()),"stale ticket after click");
   check(session.progress(jewel).contains("warm=0/14 "),"phantom completion");
   long next=session.idle(jewel,ms(601),()->true,direct,VIEWER);
   check(next>0&&session.submit(next,jewel,ms(602),surface.getCanvas())&&events.getLast().contains("step=EARLY_050 "),"viewer resumed");
   long after=session.idle(jewel,ms(901),()->true,direct,SECONDARY);
   check(after>0&&session.submit(after,jewel,ms(902),surface.getCanvas())&&events.getLast().contains("step=FRONT "),"resume on return");
   System.out.println("PASS early click cancels unsubmitted booklet ticket and resumes on return");
  }
 }
 static void replayWindowsLog()throws Exception{
  var events=new ArrayList<String>();
  try(var w=new TransitionWarmup(events::add);var s=Surface.Companion.makeRasterN32Premul(210,122)){
   var route=new Key(JEWEL,false);
   long t=ms(1);
   w.idle(route,t,()->true,Runnable::run,PRIMARY);
   for(int i=0;i<7;i++){
    t+=ms(400);
    var page=i<4?PRIMARY:VIEWER;
    long ticket=w.idle(route,t,()->true,Runnable::run,page);
    check(ticket!=0&&w.submit(ticket,route,t+1,s.getCanvas()),"observed 4+3 pattern");
    if(i==1)check(w.progress(route).contains("warm=2/11 "),"two primary submissions");
    if(i==4)check(w.progress(route).endsWith("warmReveal=true warmInside=false"),"first face sample");
   }
   var steps=events.stream().filter(l->l.contains("state=SUBMIT ")).map(l->l.split("step=")[1].split(" ")[0]).toList();
   check(steps.equals(List.of("ENTRY","CLOSED","LATCH","MOVE","REVEAL","INSIDE","FACE")),"recorded 4+3 order "+steps);
   check(w.progress(route).endsWith("warmReveal=true warmInside=true"),"second face sample");
   System.out.println("PASS clear case 4+3 idle draws, no waiting, both hinge samples before pickup "+steps);
  }
 }
 static void tickets()throws Exception{
  var log=new ArrayList<String>();
  try(var session=new TransitionWarmup(log::add);var surface=Surface.Companion.makeRasterN32Premul(200,128)){
   var c=surface.getCanvas();c.clear(0x6045220f);var old=pixels(surface);
   Executor inline=Runnable::run;
   var jobs=new ArrayList<Runnable>();
   check(Key.forStyle(DiscMotionStyle.CLASSIC,JEWEL,true,100)==null,"plain animation");
   check(Key.forStyle(DiscMotionStyle.ROLLING,JEWEL,true,0)==null,"disabled");
   check(roll.equals(Key.forStyle(DiscMotionStyle.ROLLING,GATEFOLD,true,100)),"inactive packaging");
   session.idle(roll,ms(1),()->false,jobs::add);check(jobs.isEmpty(),"non-D3D");
   session.close();
   session.idle(jewel,ms(10),()->true,jobs::add);
   check(session.idle(jewel,ms(300),()->true,jobs::add)==0&&jobs.size()==1,"waiting is forbidden");
   session.idle(roll,ms(320),()->true,jobs::add);
   check(jobs.size()==2,"changed style");
   jobs.getFirst().run();jobs.getLast().run();
   long idle=session.idle(roll,ms(600),()->true,inline);
   check(idle>0,"new request");
   session.idle(null,ms(601),()->false,inline);
   check(!session.submit(idle,roll,ms(602),c),"click before draw");
   long wrong=session.idle(roll,ms(900),()->true,inline);
   check(!session.submit(wrong,jewel,ms(910),c),"wrong style");
   long stale=session.idle(roll,ms(1200),()->true,inline);
   check(!session.submit(stale,roll,ms(1501),c),"ticket expired");
   long valid=session.idle(roll,ms(1900),()->true,inline);
   check(valid>0&&session.submit(valid,roll,ms(1901),c)&&session.complete(roll),"accepted sample");
   check(!session.submit(valid,roll,ms(1902),c),"duplicate sample");
   check(session.idle(roll,ms(2300),()->true,inline)==0,"finished repeated");
   session.idle(jewel,ms(2400),()->true,inline);
   check(session.idle(jewel,ms(2600),()->true,inline)==0,"entry dwell");
   long t=ms(2800);
   for(int i=0;i<14;i++){
    long ticket=session.idle(jewel,t,()->true,inline);
    check(ticket>0&&session.submit(ticket,jewel,t+ms(1),c),"missing sample "+i);
    check(session.idle(jewel,t+ms(90),()->true,inline)==0,"no burst");
    if(i==0){
     session.coolDown(t+ms(100),ms(150));
     check(session.idle(jewel,t+ms(280),()->true,inline)==0,"cool down on a slow follow-up");
     t+=ms(500);
    }
    if(i==2){
     session.idle(null,t+ms(150),()->false,inline);
     session.idle(null,t+ms(2400),()->false,inline);
     session.idle(jewel,t+ms(2500),()->true,inline);
     t+=ms(2700);
    }
    t+=ms(320);
   }
   check(session.complete(jewel)&&!session.complete(paper),"per-route result");
   check(log.stream().filter(s->s.contains("state=SUBMIT ")).count()==15,"replayed work after interruption");
   check(java.util.Arrays.equals(old,pixels(surface)),"player target mutated");
   session.idle(paper,t,()->true,jobs::add);
   session.close();jobs.getLast().run();
   check(!session.requested(valid)&&!session.complete(jewel),"stop/reload");
   session.idle(paper,t+ms(500),()->true,task->{throw new java.util.concurrent.RejectedExecutionException();});
   check(log.getLast().contains("state=SKIP"),"missing safe fallback");
  }
  System.out.println("PASS cold tickets, click through, queue cancellation, renderer loss, spacing, resume and no repeats");
 }

 static void generatedCd()throws Exception{
  var route=new Key(JEWEL,false);
  var events=new ArrayList<String>();
  try(var w=new TransitionWarmup(events::add);var s=Surface.Companion.makeRasterN32Premul(210,122)){
   var c=s.getCanvas();c.clear(0x80112345);int[] old=pixels(s);
   long t=ms(1);
   w.idle(route,t,()->true,Runnable::run,PRIMARY);
   long id=w.idle(route,t+=ms(300),()->true,Runnable::run,PRIMARY);
   check(w.submit(id,route,t,c)&&w.lastStep().equals("ENTRY")&&w.progress(route).contains("warm=1/11 "),"entry");
   check(w.idle(route,t+ms(174),()->true,Runnable::run,PRIMARY)==0,"no early request");
   id=w.idle(route,t+=ms(175),()->true,Runnable::run,PRIMARY);
   check(id>0,"next ordinary request after 175 ms");
   w.withdraw(id);
   check(!w.submit(id,route,t+1,c)&&w.progress(route).contains("warm=1/11 "),"cancelled ticket");
   w.idle(route,t+=ms(1),()->true,Runnable::run,ENTERING);
   check(w.idle(route,t+=ms(1000),()->true,Runnable::run,SECONDARY)==0,"booklet stays record-only");
   check(events.stream().filter(e->e.contains("state=BUILD page=PRIMARY queueUs=")&&e.contains("buildUs=")
       &&e.contains("earlyRender=")&&e.contains("lateRender=")).count()==1,"one recording summary");
   check(events.getLast().contains("mode=RECORD_ONLY count=11"),"background count");
   id=w.idle(route,t+=ms(1000),()->true,Runnable::run,VIEWER);
   check(w.submit(id,route,t,c)&&w.lastStep().equals("CLOSED")&&!w.submit(id,route,t+1,c),"first viewer ticket");
   w.idle(null,t+=ms(1),()->false,Runnable::run);
   w.idle(null,t+=ms(9400),()->false,Runnable::run);
   w.idle(route,t+=ms(500),()->true,Runnable::run,VIEWER);
   t+=ms(250);
   for(String name:List.of("REVEAL","INSIDE","FACE","MOVE","TURN","RETURN","FRONT","BAND","LATCH")){
    id=w.idle(route,t,()->true,Runnable::run,VIEWER);
    check(id>0&&w.submit(id,route,t,c)&&w.lastStep().equals(name),"resumed "+name);
    t+=ms(175);
   }
   check(w.complete(route)&&w.progress(route).contains("warm=11/11 ")&&w.progress(route).endsWith("warmReveal=true warmInside=true"),"real coverage");
   check(events.stream().filter(e->e.contains("state=SUBMIT ")).count()==11,"no extra playback");
   check(events.stream().noneMatch(e->e.contains("HINGE_SET")||e.contains("BYPASS")||e.contains("hingeSet=")
       ||e.matches(".*step=(EARLY_050|EARLY_075|EDGE) .*")),"retired samples must never return");
   check(w.progress(jewel).contains("0/14")&&w.progress(route.withLocalDisc()).contains("0/14")
     &&w.progress(route.forReel()).contains("0/14"),"only generated CD");
   check(java.util.Arrays.equals(old,pixels(s)),"no destination changes");
   w.close();
   w.idle(route,t+=ms(1000),()->true,Runnable::run,VIEWER);
   id=w.idle(route,t+=ms(250),()->true,Runnable::run,VIEWER);
   check(w.submit(id,route,t,c)&&w.lastStep().equals("CLOSED")&&w.progress(route).contains("warm=1/11 "),"viewer first after reset");
   System.out.println("PASS RC60 11 generated CD recordings, standard spacing, cancellation, resume and reload");
  }
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var key:List.of(roll,jewel,paper,new Key(null,false),new Key(JEWEL,false),new Key(GATEFOLD,false)))sample(key);
  for(var k:List.of(jewel,jewel.withLocalDisc(),new Key(JEWEL,false),new Key(JEWEL,false,true)))
   for(int prior:new int[]{0,2})recordOnly(k,prior);
  generatedCd();replayWindowsLog();tickets();immediate();secondary(0,52,0);secondary(2,52,0);secondary(5,22,125);
  for(var k:List.of(jewel,paper,jewel.withLocalDisc(),paper.withLocalDisc(),new Key(JEWEL,false)))priority(k);
  for(var k:List.of(jewel.withLocalDisc(),paper.withLocalDisc(),new Key(JEWEL,false,true),new Key(JEWEL,false).forReel()))sample(k);
  System.out.println("PASS "+checked+" destination pixels unchanged");
 }
}
