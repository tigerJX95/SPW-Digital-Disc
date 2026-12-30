package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.SpacerKt;
import androidx.compose.runtime.Composer;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl;
import kotlin.Unit;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.value;
import static io.github.tigerjx95.spwcdprobe.JewelCaseRenderer.OrbitControl.*;

/** Real SaltUI buttons over a clickable surface, including a recompose during a press. */
@SuppressWarnings("deprecation")
public class SaltToolbarSceneTest extends BookletInputTest {
 private JewelCaseDiscTest.Player player;
 private int width,height;
 private SelfDrawLayout layout;
 private SelfDrawLayout.OrbitArea area;
 private float density;
 private void leaveHeldButton()throws Exception{
  float room=Math.min(layout.left(),OrbitControl.SIDE_ROOM*density);
  float x=layout.left()-room+HINGE.centerX(layout.width()+2*room,density);
  float y=area.controlsTop()+OrbitControl.HEIGHT*density/2;
  send("Move",x,y,false,0);
  check(player.get("orbitHovered")==HINGE,"hinge hint before drag");
  send("Press",x,y,true,0);
  send("Move",x,y-100*density,true,0);
  send("Move",x+20*density,y-108*density,true,0);
  check(player.get("orbitHovered")==null,"drag outside restored a stale hinge hint at "+density);
  send("Release",x+20*density,y-108*density,false,0);
  check(player.get("orbitHovered")==null&&!(boolean)player.get("orbitOpen")&&under==0,
      "out-of-bounds release activated an action");
 }
 private void press(OrbitControl control)throws Exception{
  float room=Math.min(layout.left(),OrbitControl.SIDE_ROOM*density);
  boolean fixed=player.travel()==1;
  float x=layout.left()-room+control.centerX(layout.width()+2*room,density,fixed);
  float y=(control==ENTER?OrbitControl.rowTop(layout.top(),density):area.controlsTop())+OrbitControl.HEIGHT*density/2;
  send("Move",x,y,false,0);
  check(player.get("orbitHovered")==control,"hover "+control);
  send("Press",x,y,true,0);
  // A new parent composition must leave the held button in control.
  int before=layouts;
  identity.setValue(new Object());time+=12;paint();paint();
  check(layouts>before,"no recompose during press");
  send("Release",x,y,false,0);
  player.settle();paint();paint();
  check(under==0,"action leaked to cover "+control);
 }
 private void checkCompact()throws Exception{
  check(player.travel()==1,"disc alone");
  float room=Math.min(layout.left(),OrbitControl.SIDE_ROOM*density);
  float y=area.controlsTop()+OrbitControl.HEIGHT*density/2;
  for(var outer:new OrbitControl[]{RESET,RETURN}){
   float x=layout.left()-room+outer.centerX(layout.width()+2*room,density);
   send("Move",x,y,false,0);
   check(player.get("orbitHovered")==null,"stale outer button "+outer);
  }
 }
 void create(float scale)throws Exception{
  density=scale;width=Math.round(800*scale);height=Math.round(600*scale);
  layout=SelfDrawLayout.fitJewelCase(width,height,density);
  area=SelfDrawLayout.orbitArea(height,density);
  player=new JewelCaseDiscTest.Player();
  var renderer=player.type.getDeclaredField("jewelCase");renderer.setAccessible(true);
  renderer.set(player.frame,new JewelCaseRenderer(null));
  var controls=method(CdPageProbePlugin.class,"orbitControls",Composer.class,player.type,SelfDrawLayout.class,
      SelfDrawLayout.OrbitArea.class,float.class,boolean.class);
  var plugin=value(player.frame,"this$0");
  var surface=new SelfDrawLayout(0,0,width*.5f,width,height,true);
  scene=new ImageComposeScene(width,height,DensityKt.Density(density,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    try{
     SpacerKt.Spacer(CanvasWidget.modifier(surface,density,()->{under++;return Unit.INSTANCE;}),cc,0);
     identity.getValue();layouts++;
     controls.invoke(plugin,cc,player.frame,layout,area,density,player.get("orbitShown"));
    }catch(Exception e){throw new IllegalStateException(e);}
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
  paint();paint();
 }
 void closeScene()throws Exception{scene.close();player.action("clearCase");}
 private void workflow(float scale)throws Exception{
  create(scale);
  try{
   press(ENTER);check((boolean)player.get("orbitShown"),"360 entry");
   leaveHeldButton();
   press(HINGE);check((float)player.get("orbitLift")==1,"open");
   press(DISC);checkCompact();
   press(DISC);check(player.travel()==0,"reseat");
   press(FIT);check((boolean)player.get("orbitFitted"),"fit");
   var before=player.pose();
   press(DISC);checkCompact();press(HINGE);
   check(player.travel()==0&&player.pose()==before&&(float)player.get("orbitLift")==0,"compact close seats first");
   press(HINGE);check((float)player.get("orbitLift")==1,"reopen");
   press(FIT);check(!(boolean)player.get("orbitFitted"),"restore");
   player.input(player.pose().rotate(.24,-.4));
   press(RESET);check(player.pose().equals(JewelCaseOrbit.HOME),"reset");
   press(HINGE);check((float)player.get("orbitLift")==0,"close");
   press(RETURN);check(!(boolean)player.get("orbitShown"),"back");
   press(ENTER);press(DISC);checkCompact();press(RETURN);
   check(!(boolean)player.get("orbitShown")&&player.travel()==0,"compact return seats first");
   click(width/2,height/2);check(under==1,"cover no longer clickable");
  }finally{closeScene();}
 }
 public static void main(String[] args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(float scale:new float[]{1,1.25f,1.5f,2})new SaltToolbarSceneTest().workflow(scale);
  System.out.println("PASS SaltUI full and compact toolbars, 60 pointer actions across four densities, hover, recompose while pressed and cover return");
 }
}
