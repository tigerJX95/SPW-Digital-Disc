package io.github.tigerjx95.spwcdprobe;

import androidx.compose.runtime.State;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PluginContext;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;
import java.lang.reflect.*;
import java.util.*;
import kotlin.jvm.functions.Function0;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.*;

/** Exercise the real per-window button inputs without requiring a compositing window. */
public class SaltToolbarTest {
 private final CdPageProbePlugin plugin;
 private final Object frame;
 private final Method control;
 private SaltToolbarTest()throws Exception{
  plugin=new CdPageProbePlugin(new PluginContext("test","test",".","1.20.0",Channel.Steam));
  var type=Class.forName(CdPageProbePlugin.class.getName()+"$Frame");
  var ctor=type.getDeclaredConstructor(CdPageProbePlugin.class);ctor.setAccessible(true);
  frame=ctor.newInstance(plugin);
  control=plugin.getClass().getDeclaredMethod("orbitButton",type,OrbitControl.class,float.class,float.class,
      float.class,boolean.class,boolean.class,boolean.class);
  control.setAccessible(true);
 }
 private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 private static Object field(Object object,String name)throws Exception{
  var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);
 }
 private Object button(OrbitControl id,float x,float top,float density,int flags)throws Exception{
  return control.invoke(plugin,frame,id,x,top,density,(flags&1)!=0,(flags&2)!=0,(flags&4)!=0);
 }
 private boolean state(String name)throws Exception{return Boolean.TRUE.equals(((State<?>)field(frame,name)).getValue());}
 private static void click(Object button)throws Exception{((Function0<?>)field(button,"action")).invoke();}
 private void run()throws Exception{
  var other=new SaltToolbarTest();
  for(OrbitControl id:OrbitControl.values()){
   for(float density:new float[]{1,1.25f,1.5f,2}){
    var start=button(id,124,30,density,0);
    check(start!=other.button(id,124,30,density,0),"cross-window reuse");
    for(int i=0;i<100;i++)check(button(id,124,30,density,0)==start,"replaced unchanged "+id);
    var moved=button(id,124.5f,30,density,0);
    var lower=button(id,124.5f,70,density,0);
    var resized=button(id,124.5f,70,density+.1f,0);
    check(start!=moved&&moved!=lower&&lower!=resized,"stale hit bounds "+id);
    var before=button(id,124,30,density,0);
    for(int flags=1;flags<8;flags++){
     var next=button(id,124,30,density,flags);
     String label=id.caption((flags&1)!=0,(flags&2)!=0,(flags&4)!=0);
     check(label.equals(field(next,"caption")),"incorrect semantics "+id);
     check((before==next)==field(before,"caption").equals(label),"incorrect invalidation "+id);
     before=next;
    }
   }
  }
  var enter=button(ENTER,120,4,1,0);
  click(enter);check(state("orbitShown")&&!other.state("orbitShown"),"entry ownership");
  var hinge=button(HINGE,140,500,1,0);
  click(hinge);check(state("orbitOpen"),"open");
  click(button(HINGE,140,500,1,1));check(!state("orbitOpen"),"close");
  click(button(FIT,300,500,1,0));check(state("orbitFitted"),"fit");
  click(button(FIT,300,500,1,4));check(!state("orbitFitted"),"restore");
  click(button(RETURN,400,500,1,0));check(!state("orbitShown"),"return");
  var clear=frame.getClass().getDeclaredMethod("clearOrbit");clear.setAccessible(true);clear.invoke(frame);
  check(Arrays.stream((Object[])field(frame,"orbitButtons")).allMatch(Objects::isNull),"retained callbacks");
  check(enter!=button(ENTER,120,4,1,0),"reuse across teardown");
 }
 public static void main(String[] args)throws Exception{
  new SaltToolbarTest().run();
  System.out.println("PASS SaltUI entry and five viewer controls, 2400 stable calls, state, DPI, bounds, two windows and release");
 }
}
