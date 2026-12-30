package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.MutableState;
import com.xuncorp.spw.workshop.api.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs the production Frame boundary methods, without native audio/Skia. */
public class ProductionRotationHandoffTest {
 static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 static Object field(Object value,String name)throws Exception{var f=value.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(value);}
 @SuppressWarnings("unchecked") public static void main(String[] args)throws Exception{
  var plugin=new CdPageProbePlugin(new PluginContext("test","1.2.0-test2",".","1.19.0",Channel.MS));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var constructor=type.getDeclaredConstructors()[0];constructor.setAccessible(true);
  var observe=type.getDeclaredMethod("observe",String.class,DiscSettings.AlbumKey.class);observe.setAccessible(true);
  var close=type.getDeclaredMethod("closeMotion",long.class,Runnable.class,boolean.class);close.setAccessible(true);
  var sync=type.getDeclaredMethod("syncVisibility",boolean.class);sync.setAccessible(true);
  var restore=type.getDeclaredMethod("restoreNative");restore.setAccessible(true);
  for(boolean exposed:new boolean[]{false,true})for(int cycle=0;cycle<50;cycle++){
   Object frame=constructor.newInstance(plugin);
   var rotation=(DiscRotation)field(frame,"rotation");
   var angle=(MutableState<Float>)field(frame,"rotationAngle");
   var motion=(DiscTransition)field(frame,"motion");
   var pose=(MutableState<DiscTransition.Pose>)field(frame,"pose");
   observe.invoke(frame,"a",null);
   long t=1_000_000_000L;motion.trackChanged();motion.trackReady(t);motion.tick(t+700_000_000L);
   rotation.sample("a",true,true,true,t+700_000_000L);
   angle.setValue(rotation.sample("a",true,true,true,t+1_700_000_000L));
   check(angle.getValue()>0,"rotating before return");
   var completed=new AtomicInteger();
   close.invoke(frame,t+2_000_000_000L,(Runnable)()->{
    check(pose.getValue().equals(motion.pose()),"host callback sees the completed return pose");
    completed.incrementAndGet();
   },exposed);
   check(pose.getValue().exposed()==(exposed?1:0),"return boundary publishes pose immediately");
   float frozen=angle.getValue();
   check(frozen>18,"return boundary samples elapsed angle once");
   for(int ms=1;ms<=700;ms++){
    motion.tick(t+2_000_000_000L+ms*1_000_000L);
    check(rotation.sample("a",true,true,false,t+2_000_000_000L+ms*1_000_000L)==frozen,"no extra timer rotation during retraction");
   }
   check(completed.get()==1&&motion.finished(),"single return after motion completion");
   // Source observation may run before the next animation timer or draw.
   observe.invoke(frame,"b",null);check(angle.getValue()==0,"new source clears cached angle synchronously");
   check(rotation.sample("b",true,true,false,t+4_000_000_000L)==0,"new disc waits upright");
   sync.invoke(frame,true);
   rotation.sample("b",true,true,true,t+4_000_000_000L);
   angle.setValue(rotation.sample("b",true,true,true,t+5_000_000_000L));
   sync.invoke(frame,false);float hidden=angle.getValue();
   check(rotation.sample("b",true,true,false,Long.MAX_VALUE/2)==hidden,"hide freezes before timer can include hidden time");
   restore.invoke(frame);check(angle.getValue()==0,"primary page resets cached angle");
  }
  Object orbit=constructor.newInstance(plugin);
  var travel=(MutableState<Float>)field(orbit,"orbitTravel");
  var shown=(MutableState<Boolean>)field(orbit,"orbitShown");
  var turn=(DiscRotation)field(orbit,"rotation");
  var published=(MutableState<Float>)field(orbit,"rotationAngle");
  var clock=type.getDeclaredField("orbitFrameTime");clock.setAccessible(true);
  var advanceOrbit=type.getDeclaredMethod("advanceOrbit",long.class);advanceOrbit.setAccessible(true);
  var publish=type.getDeclaredMethod("publishRotation",float.class,long.class,boolean.class);publish.setAccessible(true);
  long start=5_000_000_000L;
  turn.sample("a",true,true,true,start-1_000_000_000L);
  shown.setValue(true);clock.setLong(orbit,start);
  float a=turn.sample("a",true,true,true,start);
  publish.invoke(orbit,a,start,true);
  check(a>0&&published.getValue()==0,"timer alone cannot invalidate a turning lid");
  advanceOrbit.invoke(orbit,start+16_000_000L);
  float midway=a+360f*.016f/20;
  check(travel.getValue()>0&&Math.abs(published.getValue()-midway)<.0001,"visible disc samples the lid frame between timer ticks");
  check(turn.angleAt(start)==a,"the display sample cannot advance the playback clock");
  float visibleAngle=published.getValue();
  travel.setValue(.7f);
  float b=turn.sample("a",true,true,true,start+32_000_000L);
  advanceOrbit.invoke(orbit,start+32_000_000L);
  check(b>a&&published.getValue()==visibleAngle,"closed lid suppresses hidden rotation updates");
  shown.setValue(false);travel.setValue(.01f);
  advanceOrbit.invoke(orbit,start+48_000_000L);
  check(travel.getValue()==0&&Math.abs(published.getValue()-(b+360f*.016f/20))<.0001,"reverse handoff restores the current angle");
  var record=type.getDeclaredMethod("recordDiscPose",boolean.class,float.class);record.setAccessible(true);
  var covered=type.getDeclaredField("mountCovered");covered.setAccessible(true);
  var draw=type.getDeclaredMethod("caseDrawn",float.class,boolean.class,float.class,long.class,long.class);draw.setAccessible(true);
  var hinge=type.getDeclaredMethod("toggleHinge");hinge.setAccessible(true);
  var toggle=type.getDeclaredMethod("toggleDisc");toggle.setAccessible(true);
  for(var speed:DiscSpeed.values())for(boolean take:new boolean[]{false,true}){
   Object item=constructor.newInstance(plugin);
   var spin=(DiscRotation)field(item,"rotation");
   var angle=(MutableState<Float>)field(item,"rotationAngle");
   var lift=(MutableState<Float>)field(item,"orbitLift");
   var open=(MutableState<Boolean>)field(item,"orbitOpen");
   ((MutableState<Float>)field(item,"orbitTravel")).setValue(.999f);
   ((MutableState<Boolean>)field(item,"orbitShown")).setValue(true);
   ((DiscTransition)field(item,"motion")).setStyle(DiscMotionStyle.JEWEL_CASE);
   long now=System.nanoTime()+10_000_000_000L,period=speed.rotationPeriod;
   spin.sample("one",true,true,true,now-2_000_000_000L,period);
   float anchor=spin.sample("one",true,true,true,now,period);
   angle.setValue(anchor);
   clock.setLong(item,now-16_000_000L);advanceOrbit.invoke(item,now);
   now+=7_000_000_000L;
   spin.sample("one",true,true,true,now,period);
   if(take)toggle.invoke(item);else hinge.invoke(item);
   clock.setLong(item,now);
   // The first physical tray faces the viewer but is still covered.
   advanceOrbit.invoke(item,now+=4_000_000L);
   covered.setBoolean(item,true);
   check(!(boolean)record.invoke(item,true,angle.getValue()),"covered mount cannot acknowledge reveal");
   for(int i=1;i<=7;i++)spin.sample("one",true,true,true,now+i*16_000_000L,period);
   now+=113_824_000L;
   clock.setLong(item,now-34_000_000L);
   advanceOrbit.invoke(item,now);
   check(Math.abs(lift.getValue()-.068f)<.001f&&angle.getValue()==anchor,"first OPEN gap and hidden time excluded");
   covered.setBoolean(item,false);check((boolean)record.invoke(item,true,angle.getValue()),"first visible pose");
   advanceOrbit.invoke(item,now+=16_000_000L);
   draw.invoke(item,1f,true,angle.getValue(),now,now+100_000L);
   check(angle.getValue()==anchor&&spin.parked(),"revealing the edge must not start playback rotation");
   for(int i=1;i<15;i++)advanceOrbit.invoke(item,now+=16_000_000L);
   float before=angle.getValue();
   for(int i=1;i<=7;i++)spin.sample("one",true,true,true,now+i*16_000_000L,period);
   now+=113_824_000L;
   clock.setLong(item,now-34_000_000L);advanceOrbit.invoke(item,now);
   check(angle.getValue()==before&&before==anchor,"seven timer ticks must not rotate a swinging lid");
   if(!take){
    hinge.invoke(item);clock.setLong(item,now);
    advanceOrbit.invoke(item,now+=16_000_000L);
    hinge.invoke(item);clock.setLong(item,now);
    advanceOrbit.invoke(item,now+=16_000_000L);
    check(angle.getValue()==anchor&&spin.parked(),"no spin after a reversal");
   }
   for(int i=0;i<60&&lift.getValue()<1;i++){
    advanceOrbit.invoke(item,now+=16_000_000L);
    check(angle.getValue()==anchor&&spin.parked(),"entire swing holds angle");
    if(lift.getValue()<1)draw.invoke(item,1f,true,angle.getValue(),now,now+100_000L);
   }
   check(lift.getValue()==1,"open completed");
   // Reaching the numerical endpoint does not imply it has been drawn.
   check(spin.sample("one",true,true,true,now+=430_965_000L,period)==anchor,"full-open frame outstanding");
   draw.invoke(item,1f,true,angle.getValue(),now,now+100_000L);
   now+=100_000L;
   check(spin.parked()&&spin.angleAt(now)==anchor,"opened at rest");
   long end=now;
   if(take){
    advanceOrbit.invoke(item,now+=20_000_000L);
    check((float)((MutableState<?>)field(item,"discTravel")).getValue()>JewelCaseDisc.ALIGN,"pickup keeps its first lift tick");
    check(angle.getValue()==anchor,"pickup can lift before playback restarts");
   }
   for(long delay:new long[]{30_000_000L,79_999_999L,80_000_000L}){
    now=end+delay;
    publish.invoke(item,spin.sample("one",true,true,true,now,period),now,true);
    check(spin.parked()==(delay<80_000_000L)&&angle.getValue()==anchor,"exact 80 ms delay");
   }
   float step=spin.sample("one",true,true,true,now+16_000_000L,period)-anchor;
   check(step>0&&step<.01f,"soft start after successful full-open draw and settle");
   check(Math.abs(spin.angleAt(now+240_000_000L)-anchor-360f*120_000_000L/period)<.0001f,"full 240ms ramp");
   if(take){
    advanceOrbit.invoke(item,now+=20_000_000L);
    check(angle.getValue()>anchor,"rotation starts after opening during lift");
   }
   if(!take){
    publish.invoke(item,63f,now+16_000_000L,true);
    publish.invoke(item,64f,now+32_000_000L,true);
    check(angle.getValue()==63f,"still paced");
    publish.invoke(item,65f,now+47_600_000L,true);
    check(angle.getValue()==65f,"slightly early second tick does not wait for a third");
    record.invoke(item,true,65f);
    publish.invoke(item,66f,now+82_000_000L,true);
    check(angle.getValue()==66f,"simulate unpainted timer pose");
    JewelCaseHingeTest.method(type,"toggleHinge",long.class).invoke(item,now+=90_000_000L);
    check(angle.getValue()==65f&&spin.parked()&&lift.getValue()==1,"stop on last drawn pose before movement");
    advanceOrbit.invoke(item,now+32_999_999L);
    check(lift.getValue()==1,"no lid movement during 33 ms hold");
    advanceOrbit.invoke(item,now+=40_000_000L);
    check(Math.abs(lift.getValue()-(1-7f/560))<.00001,"first tick spends only the remaining 7 ms");
    for(int j=0;j<45&&lift.getValue()>0;j++){
     spin.sample("one",true,true,true,now+=16_000_000L,period);
     advanceOrbit.invoke(item,now);
     draw.invoke(item,1f,lift.getValue()>.29f,angle.getValue(),now,now+200_000L);
     check(angle.getValue()==65f&&spin.parked(),"no closing spin");
    }
    check(lift.getValue()==0&&spin.angleAt(now+90_000_000_000L)==65f,"closed remains parked");
   }
  }
  var diag=new JewelCaseOrbit.Timing("OPEN",start);
  for(int i=0;i<4;i++){
   long at=start+new long[]{4,118,134,150}[i]*1_000_000L;
   diag.spin(at,new float[]{222,359.9f,.1f,.4f}[i],i!=0);
   diag.paint(at,200_000,"HINGE",1,.2f);
  }
  String stats=diag.completed(false);
  check(stats.contains("spinPairs=2 spinFirstUs=134000 spinMaxMilliDeg=300 spinGapMilliDeg=-1"),stats);
  check(stats.contains("spinVisibleUs=118000 spinMaxIntervalUs=16000"),stats);
  System.out.println("PASS OPEN/TAKE 3 rates, 7 hidden seconds, 113824us stall, 7 ticks, covered tray, 430965us open draw stall, reversal, hold, 240ms ramp and handoff");
  Object hoverFrame=constructor.newInstance(plugin);
  var hoverMotion=(DiscTransition)field(hoverFrame,"motion");
  var hover=(CoverHover)field(hoverFrame,"coverHover");
  var hoverTilt=(MutableState<CoverHover.Tilt>)field(hoverFrame,"coverTilt");
  ((MutableState<Boolean>)field(hoverFrame,"ready")).setValue(true);
  ((MutableState<Object>)field(hoverFrame,"passPainter")).setValue(new Object());
  var pointer=type.getDeclaredMethod("moveCoverPointer",long.class);pointer.setAccessible(true);
  var sampleHover=type.getDeclaredMethod("sampleCoverHover",long.class);sampleHover.setAccessible(true);
  long t=2_000_000_000L;
  hoverMotion.trackChanged();hoverMotion.trackReady(t);
  hover.bounds(0,0,400,400);
  pointer.invoke(hoverFrame,RootRenderer.pack(360,55));sampleHover.invoke(hoverFrame,t);
  check(hoverTilt.getValue()==CoverHover.Tilt.FLAT,"ignore input during disc ejection");
  hoverMotion.tick(t+700_000_000L);hover.bounds(0,0,400,400);
  pointer.invoke(hoverFrame,RootRenderer.pack(360,55));
  long sampled=System.nanoTime()+16_000_000L;
  sampleHover.invoke(hoverFrame,sampled);
  check(hoverTilt.getValue().x()>0&&hoverTilt.getValue().y()<0,"open cover publishes hover tilt");
  var drawn=hoverTilt.getValue();
  ((RootRenderer.CoverLayer)field(hoverFrame,"coverLayer")).tilt=drawn;
  pointer.invoke(hoverFrame,RootRenderer.pack(30,340));sampleHover.invoke(hoverFrame,sampled+16_000_000L);
  check(!hoverTilt.getValue().equals(drawn),"a clock sample can be newer than the last painted frame");
  long closeAt=sampled+20_000_000L;
  close.invoke(hoverFrame,closeAt,(Runnable)()->{},true);
  check(hoverTilt.getValue()==drawn,"retraction starts from the painted angle");
  var control=new DiscTransition();
  control.trackChanged();control.trackReady(t);control.tick(t+700_000_000L);
  control.close(closeAt,()->{},true);
  var advance=type.getDeclaredMethod("advanceMotion",long.class);advance.setAccessible(true);
  var hoverPose=(MutableState<DiscTransition.Pose>)field(hoverFrame,"pose");
  pointer.invoke(hoverFrame,RootRenderer.pack(30,340));
  for(int ms=0;ms<=660;ms++){
   long now=closeAt+ms*1_000_000L;
   control.tick(now);advance.invoke(hoverFrame,now);
   check(hoverPose.getValue().equals(control.pose()),"hover shares the original retraction timing at "+ms+" ms");
   if(ms==60)check(Math.abs(hoverTilt.getValue().x()-drawn.x()*.5f)<.0001f
       &&hoverPose.getValue().exposed()<1,"sleeve returns halfway while the disc is already moving");
   if(ms>=120)check(hoverTilt.getValue()==CoverHover.Tilt.FLAT,"hover is flat before host handoff");
  }
  System.out.println("PASS production rotation boundaries: 100 Frame returns including zero exposure, immediate source reset, hidden freeze, primary reset and one-shot navigation");
 }
}
