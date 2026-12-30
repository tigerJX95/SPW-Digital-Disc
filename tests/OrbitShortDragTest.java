package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.input.pointer.*;
import androidx.compose.ui.node.ModifierNodeElement;
import androidx.compose.ui.node.PointerInputModifierNode;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.*;

/** Three-pass Compose events. A desktop scene may synthesize a final Move on
 * its own, so also exercise the same viewer node without that extra event. */
public final class OrbitShortDragTest {
 private final JewelCaseDiscTest.Player player;
 private final PointerInputModifierNode input;
 private final Constructor<PointerInputChange> change;
 private final Constructor<PointerEvent> event;
 private final Method dispatch;
 private static final float SIDE=400f;
 private long time=50;
 private static int kind(String type)throws Exception{
  return (int)BookletInputTest.call(PointerEventType.Companion,"get"+type);
 }
 OrbitShortDragTest()throws Exception{
  player=new JewelCaseDiscTest.Player();
  player.show(true);player.settle();
  var mod=(ModifierNodeElement<?>)method(player.type,"gestureModifier",float.class).invoke(player.frame,SIDE);
  input=(PointerInputModifierNode)mod.create();
  change=PointerInputChange.class.getDeclaredConstructor(long.class,long.class,long.class,boolean.class,
      float.class,long.class,long.class,boolean.class,boolean.class,int.class,long.class,float.class,long.class);
  change.setAccessible(true);
  event=PointerEvent.class.getDeclaredConstructor(List.class,int.class,int.class,int.class,Object.class,PointerButton.class);
  event.setAccessible(true);
  dispatch=Arrays.stream(PointerInputModifierNode.class.getMethods()).filter(m->m.getName().startsWith("onPointerEvent-")).findFirst().orElseThrow();
 }
 boolean send(String type,float x,float last,boolean down,boolean wasDown,boolean used,int buttons)throws Exception{
  return eventPasses(type,x,last,down,wasDown,used,buttons,null,false);
 }
 boolean eventPasses(String type,float x,float last,boolean down,boolean wasDown,boolean used,int buttons,
                     Integer button,boolean compete)throws Exception{
  var p=change.newInstance(1L,++time,RootRenderer.pack(x,188),down,1f,time-1,RootRenderer.pack(last,188),wasDown,used,2,0L,1f,0L);
  var e=event.newInstance(List.of(p),buttons,0,kind(type),null,
      button==null?null:BookletInputTest.call(PointerButton.class,"box",button));
  long bounds=(800L<<32)|400L;
  dispatch.invoke(input,e,PointerEventPass.Initial,bounds);
  if(compete&&!p.isConsumed())p.consume();
  dispatch.invoke(input,e,PointerEventPass.Main,bounds);
  dispatch.invoke(input,e,PointerEventPass.Final,bounds);
  return p.isConsumed();
 }
 void press(float x)throws Exception{send("Press",x,x,true,false,false,1);}
 void move(float x,float last)throws Exception{send("Move",x,last,true,true,false,1);}
 void release(float x,float last)throws Exception{send("Release",x,last,false,true,false,0);}
 void afterIdle()throws Exception{
  int lost=0;
  for(String kind:new String[]{"Move","Enter","Release"}){
   for(int i=0;i<16;i++){
    time+=5000L*(1+i%6);
    float x=250+i,dx=(i%2==0?.25f:-1f),old=i%2==0?-1:803;
    var start=player.pose();
    press(x);
    if(kind.equals("Release"))release(x+dx,old);
    else{
     send(kind,x+dx,old,true,true,false,1);
     if(!player.pose().sameRotation(start.drag(dx,0,SIDE)))lost++;
     move(x+dx+1,x+dx);release(x+dx+1,x+dx+1);
     check(player.pose().sameRotation(start.drag(dx,0,SIDE).drag(1,0,SIDE)),"continuation cannot double count");
     continue;
    }
    if(!player.pose().sameRotation(start.drag(dx,0,SIDE)))lost++;
   }
  }
  System.out.println("First delta with stale pre-press history, missed="+lost+"/48");
  check(lost==0,"first motion lost before a longer drag");
  check((int)value(player.frame,"dragRecovered")==48,"count only successful first deltas");
  var initial=player.pose();
  press(245);send("Enter",245,245,true,true,false,1);send("Move",245.5f,245,true,false,false,1);
  release(245.5f,245.5f);
  check(player.pose().sameRotation(initial.drag(.5f,0,SIDE)),"re-enter with stale button history");
  check(send("Press",201,201,true,false,false,1),"viewer claims valid mouse press");
  release(201,201);
  check(!send("Press",-1,-1,true,false,false,1),"outside");
  check(!send("Press",211,211,true,false,false,2),"secondary");
  var still=player.pose();
  press(211);send("Exit",211,211,true,true,false,1);send("Enter",278,-1,true,true,false,1);release(278,278);
  press(211);send("Move",230,211,true,true,true,1);release(260,230);
  press(211);move(820,211);move(270,820);release(270,270);
  send("Press",211,211,true,false,true,1);move(250,211);release(270,250);
  check(player.pose()==still,"never bridge an actual exit, consumed motion or consumed press");
 }
 void dispatchOrder()throws Exception{
  int lost=0,missed=0;
  for(int i=0;i<32;i++){
   if(i%2==0)time+=5000;
   float x=155+i;
   var before=player.pose();
   eventPasses("Press",x,x,true,false,false,1,0,true);
   eventPasses("Move",x+.5f,x,true,true,false,1,null,true);
   if(!player.pose().sameRotation(before.drag(.5f,0,SIDE)))lost++;
   release(x+.5f,x+.5f);
   before=player.pose();
   eventPasses("Press",x,x,true,true,false,1,0,false);
   move(x-1,x);
   if(!player.pose().sameRotation(before.drag(-1,0,SIDE)))missed++;
   release(x-1,x-1);
  }
  System.out.println("Mouse first displacement lost with later competing handler="+lost+"/32; stale down flag="+missed+"/32");
  check(lost==0&&missed==0,"mouse ownership and explicit fresh down");
  var still=player.pose();
  eventPasses("Press",220,220,true,false,true,1,0,false);
  move(222,220);release(222,222);
  eventPasses("Press",220,220,true,true,false,3,1,false);
  move(222,220);release(222,222);
  eventPasses("Press",220,220,true,true,false,1,null,false);
  move(222,220);release(222,222);
  check(player.pose()==still,"do not take a consumed, secondary or ambiguous held press");
 }
 void run()throws Exception{
  int missing=0;
  for(int i=0;i<64;i++){
   float from=111+i*3,dx=(i%2==0?1:-1)*(1+i%5)*.25f;
   var expected=player.pose().drag(dx,0,SIDE);
   press(from);
   release(from+dx,from);
   if(!player.pose().sameRotation(expected))missing++;
  }
  System.out.println("Short drags ending on Release only, missed="+missing+"/64");
  check(missing==0,"short drag ended without a Move");
  for(int i=0;i<32;i++){
   float x=231+i;
   var start=player.pose();
   press(x);move(x+1,x);release(x+1.5f,x+1);
   check(player.pose().sameRotation(start.drag(1,0,SIDE).drag(.5f,0,SIDE)),"lost tail");
   start=player.pose();
   press(x);move(x+2,x);release(x+2,x+2);
   check(player.pose().sameRotation(start.drag(2,0,SIDE)),"duplicate final delta");
  }
  check((int)value(player.frame,"releaseSteps")==96,"release tails counted only when applied");
  check(!(boolean)player.get("dragLight"),"no release glow");
  afterIdle();dispatchOrder();
  press(100);move(105,100);check((boolean)player.get("dragLight"),"rotating the closed case");
  input.onCancelPointerInput();check(!(boolean)player.get("dragLight"),"cancel during rotation");
  press(100);move(110,100);player.action("toggleHinge");
  check(!(boolean)player.get("dragLight"),"a hinge takes over immediately");
  move(114,110);check(!(boolean)player.get("dragLight"),"never run the full pass during a hinge");
  release(114,114);player.settle();
  press(172);move(173,172);check((boolean)player.get("dragLight"),"open-case drag");
  player.action("toggleOrbitFit");check(!(boolean)player.get("dragLight"),"no light during automatic zoom");
  input.onCancelPointerInput();player.settle();
  var still=player.pose();
  press(211);release(211,211);
  send("Move",280,211,false,false,false,0);
  press(211);input.onCancelPointerInput();release(221,211);
  press(211);release(-1,211);
  press(211);move(802,211);release(245,802);
  press(211);send("Release",230,211,false,true,true,0);
  send("Press",211,211,true,false,false,2);release(229,211);
  check(player.pose()==still,"click, hover, cancellation, outside, consumed or secondary release");
  System.out.println("PASS 128 short drags + 48 stale origins, button history, press ownership including fractional moves and release tails, cancellation and other buttons");
 }
 public static void main(String[] args)throws Exception{new OrbitShortDragTest().run();}
}
