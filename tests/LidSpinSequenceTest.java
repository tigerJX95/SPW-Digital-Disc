package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Exercise actual viewer commands and the successful-Canvas handoff with a synthetic clock. */
public final class LidSpinSequenceTest {
 private static final long MS=1_000_000L;
 final Class<?> type;
 final Object frame;
 final DiscRotation rotation;
 final long period;
 long now=System.nanoTime()+5_000*MS;
 boolean playing=true;
 LidSpinSequenceTest(CdPageProbePlugin plugin,DiscSettings.Packaging packaging,DiscSpeed speed)throws Exception{
  type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);frame=ctor.newInstance(plugin);
  var box=type.getDeclaredField("casePackaging");box.setAccessible(true);box.set(frame,packaging);
  ((DiscTransition)value(frame,"motion")).setStyle(DiscMotionStyle.JEWEL_CASE);
  rotation=(DiscRotation)value(frame,"rotation");period=speed.rotationPeriod;
  rotation.sample("album",true,true,true,now-2_000*MS,period);
  timer();
 }
 @SuppressWarnings("unchecked") float read(String key)throws Exception{
  return ((MutableState<Float>)value(frame,key)).getValue();
 }
 float angle()throws Exception{return read("rotationAngle");}
 void timer()throws Exception{
  float a=rotation.sample("album",true,playing,true,now,period);
  method(type,"publishRotation",float.class,long.class,boolean.class).invoke(frame,a,now,playing);
 }
 void draw(boolean face)throws Exception{
  float a=angle();
  boolean visible=(boolean)method(type,"recordDiscPose",boolean.class,float.class).invoke(frame,face,a);
  method(type,"caseDrawn",float.class,boolean.class,float.class,long.class,long.class)
      .invoke(frame,read("orbitTravel"),visible,a,now,now+100_000L);
 }
 void command(String name,boolean show)throws Exception{
  if(name.equals("showOrbit"))method(type,name,boolean.class,long.class).invoke(frame,show,now);
  else if(name.equals("toggleHinge"))method(type,name,long.class).invoke(frame,now);
  else method(type,name).invoke(frame);
  var clock=type.getDeclaredField("orbitFrameTime");clock.setAccessible(true);
  check(clock.getLong(frame)!=0,"action armed");
  clock.setLong(frame,now);
 }
 void tick()throws Exception{
  now+=20*MS;
  method(type,"advanceOrbit",long.class).invoke(frame,now);
  timer();
 }
 boolean moving()throws Exception{return (long)value(frame,"orbitFrameTime")!=0;}
 void advanceHeld(float anchor,boolean allowRelease)throws Exception{
  for(int i=0;i<180&&moving();i++){
   tick();
   check(angle()==anchor,"clock changed while lid moving");
   draw(true);
   check(rotation.parked(),"early restart");
  }
  check(!moving(),"animation terminates");
  if(allowRelease){
   now+=80*MS+100_000;timer();
   check(!rotation.parked()&&angle()==anchor,"booklet settles before playback");
  }
 }
 void run(boolean take)throws Exception{
  draw(true);
  float anchor=angle();
  now+=49*MS;timer();check(angle()!=anchor,"newer timer sample pending");
  command("showOrbit",true);
  check(rotation.parked()&&angle()==anchor,"automatic entry closes at last Canvas pose");
  tick();draw(true);check(read("orbitTravel")==0,"entry 20 ms still");
  tick();draw(true);
  check(Math.abs(read("orbitTravel")-JewelCaseOrbit.advance(7*MS,0,1))<.00001,"33 ms excluded from entry");
  advanceHeld(anchor,false);
  check(read("orbitTravel")==1&&read("orbitLift")==0,"viewer is closed");
  command(take?"toggleDisc":"toggleHinge",true);
  int steps=0;
  while(read("orbitLift")<1&&steps++<40){
   tick();check(angle()==anchor,"mounted disc still");
   if(read("orbitLift")<1){draw(true);check(rotation.parked(),"no start at edge");}
  }
  check(steps<=30&&rotation.parked(),"geometric endpoint alone cannot release");
  now+=431*MS;timer();check(angle()==anchor,"delayed paint cannot accumulate debt");
  draw(true);check(rotation.parked()&&(long)value(frame,"spinOpenDraw")==now,"await first motion");
  for(int i=0;i<4;i++){
   tick();draw(true);
   check(rotation.parked()&&angle()==anchor,"measure 80 ms from draw END, not start");
  }
  now+=100_000;timer();
  check(rotation.spinning()&&angle()==anchor,"only release after 80 ms, never replay the wait");
  tick();draw(true);
  check(angle()>anchor&&angle()-anchor<.01f,"soft restart");
  check((long)value(frame,"spinOpenDraw")==0,"one-shot diagnostic");
  if(take)check(read("discTravel")>JewelCaseDisc.ALIGN,"no extra lift delay");
  for(int i=0;i<90&&moving();i++){tick();draw(true);}
  check(!moving(),"rest after pickup");
  float end=angle();now+=58*MS;timer();
  check(angle()!=end,"unpainted closing sample");
  command("toggleHinge",false);
  check(rotation.parked()&&angle()==end,"freeze before any return or closing step");
  advanceHeld(end,false);
  check(read("orbitLift")==0&&read("discTravel")==0,"reseated before close");

  // Reverse twice, pause during the swing, and release on a back-facing view.
  command("toggleHinge",true);for(int i=0;i<9;i++){tick();draw(true);}
  command("toggleHinge",false);tick();draw(true);
  command("toggleHinge",true);playing=false;
  while(moving()){tick();draw(false);check(angle()==end,"reversal and pause");}
  now+=80*MS+100_000;timer();
  check(!rotation.parked()&&!rotation.spinning(),"rear-facing opening while paused");
  now+=900*MS;playing=true;timer();check(angle()==end,"no catch-up on resume");
  now+=55*MS;timer();draw(true);check(angle()>end,"playback recovered");
  command("toggleHinge",false);tick();draw(true);tick();draw(true);
  float paused=angle();
  command("showOrbit",false);advanceHeld(paused,true);
  check(read("orbitTravel")==0&&rotation.spinning(),"partial close returns to booklet");
  now+=140*MS;timer();check(angle()!=paused,"booklet rotation recovered");
 }
 void continuousPickup()throws Exception{
  draw(true);command("showOrbit",true);advanceHeld(angle(),false);
  command("toggleHinge",true);advanceHeld(angle(),false);
  long opened=(long)value(frame,"openEnd");
  check(opened==now+100_000L,"full draw recorded");
  float start=angle();
  now+=40*MS;timer();command("toggleDisc",true);
  check((long)value(frame,"openEnd")==opened,"pickup keeps the original settle deadline");
  tick();draw(true);tick();draw(true);
  check(rotation.parked()&&angle()==start,"no start before 80 ms");
  now+=100_000;timer();
  check(rotation.spinning()&&angle()==start,"no second settle on pickup");
  for(int leg=0;leg<4;leg++){
   if(leg!=0)command("toggleDisc",true);
   float prev=angle();
   for(int i=0;i<60&&moving();i++){
    tick();draw(true);
    float delta=angle()-prev;
    check(rotation.spinning()&&delta>0&&delta<.61f,"one running clock over every transfer frame");
    prev=angle();
    if(leg<2&&i==7)break; // reverse mid-lift, then take again
   }
   if(leg==2){
    check(!moving()&&read("discTravel")==1,"disc alone");
    playing=false;now+=5*MS;timer();draw(true);float paused=angle();
    now+=700*MS;timer();check(angle()==paused&&!rotation.spinning(),"loose disc follows pause");
    playing=true;timer();check(angle()==paused,"resume from paused angle");
    now+=55*MS;timer();draw(true);check(angle()>paused,"loose spin resumes");
   }
  }
  check(!moving()&&read("discTravel")==0&&read("orbitLift")==1&&rotation.spinning(),"seated without restart");
 }
 public static void main(String[] args)throws Exception{
  var dir=Files.createTempDirectory("lid-spin-");
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.22.0",dir.resolve("plugin.spmod").toString(),"1.20.0",Channel.Steam));
  var executor=(ExecutorService)value(plugin,"logWriter");
  try{
   for(var packaging:DiscSettings.Packaging.values())for(var speed:DiscSpeed.values())for(boolean take:new boolean[]{false,true})
    new LidSpinSequenceTest(plugin,packaging,speed).run(take);
   executor.submit(()->{}).get(5,TimeUnit.SECONDS);
   var logs=Files.readAllLines(dir.resolve("cd-sample.log"));
   for(String a:new String[]{"OPEN","TAKE"})for(var packaging:DiscSettings.Packaging.values()){
    String expected=" CASE_SPIN_START action="+a+" packaging="+packaging+" gapUs=100100 ";
    check(logs.stream().filter(s->s.contains(expected)).count()==3,"one first-motion measurement per speed");
   }
   check(logs.stream().filter(s->s.contains(" CASE_SPIN_START ")).count()==12,"no false starts");
   check(logs.stream().filter(s->s.contains("phase=SPIN_RELEASE ageUs=80000 targetUs=80000")).count()==24,"12 opening and 12 booklet releases");
   check(logs.stream().filter(s->s.contains("phase=STILL_OPEN ")).count()==12,"paused openings");
   check(logs.stream().filter(s->s.contains("phase=CLOSE_START ageUs=40000 targetUs=33000")).count()>=30,"stop intervals logged");
   check(logs.stream().filter(s->s.contains("phase=CLOSE_END ")).count()==24,"one complete enter and close per sequence");
   for(var packaging:DiscSettings.Packaging.values())for(var speed:DiscSpeed.values())
    new LidSpinSequenceTest(plugin,packaging,speed).continuousPickup();
   System.out.println("PASS 6 continuous pickup, reverse, pause and reseat sequences at the original deadline");
   System.out.println("PASS both cases, 3 rates, 12 opening and closing sequences, 431 ms wait, pickup, return, paused reversal and restart logs");
  }finally{
   executor.shutdown();executor.awaitTermination(3,TimeUnit.SECONDS);
   Files.deleteIfExists(dir.resolve("cd-sample.log"));Files.deleteIfExists(dir);
  }
 }
}
