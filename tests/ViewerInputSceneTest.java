package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.CanvasKt;
import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.SpacerKt;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import kotlin.Unit;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.method;

/** Real desktop pointer capture with production viewer state and physical input bounds. */
@SuppressWarnings("deprecation")
public final class ViewerInputSceneTest extends BookletInputTest {
 private final JewelCaseDiscTest.Player player;
 private final float scale;
 private final boolean clearCase;
 private final int width,height;
 private final SelfDrawLayout.OrbitArea area;
 private final SelfDrawLayout plan;
 private boolean mount=true,overlay;
 private JewelCaseOrbit.Pose drawn;
 private Object projection;
 private float side;
 private ViewerInputSceneTest(float scale,DiscSettings.Packaging packaging,CaseTrial trial)throws Exception{
  this.scale=scale;
  clearCase=packaging==DiscSettings.Packaging.JEWEL;
  width=Math.round(800*scale);height=Math.round(600*scale);
  area=SelfDrawLayout.orbitArea(height,scale);
  plan=SelfDrawLayout.fitJewelCase(width,height,scale);
  side=plan.side();
  player=new JewelCaseDiscTest.Player();
  SecondaryWarmupTest.set(JewelCaseHingeTest.value(player.frame,"this$0"),"caseTrial",trial);
  var kind=player.type.getDeclaredField("casePackaging");kind.setAccessible(true);kind.set(player.frame,packaging);
  var input=method(player.type,"gestureModifier",float.class);
  var fixed=method(player.type,"fixedDisc");
  var observer=method(player.type,"observeViewer",Modifier.class,SelfDrawLayout.OrbitArea.class,float.class);
  scene=new ImageComposeScene(width,height,DensityKt.Density(scale,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   identity.getValue();
   Modifier root=CanvasWidget.position(0,0,width,height,scale);
   try{
    if((boolean)player.get("orbitShown")&&!(boolean)fixed.invoke(player.frame))
     root=(Modifier)observer.invoke(player.frame,root,area,side);
   }catch(Exception failure){throw new AssertionError(failure);}
   BoxKt.Box(root,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    try{
     identity.getValue();
     if(mount&&(boolean)player.get("orbitShown")&&!(boolean)fixed.invoke(player.frame)){
      var bounds=CanvasWidget.position(0,area.top(),width,area.height(),scale);
      CanvasKt.Canvas(bounds.then((Modifier)input.invoke(player.frame,side)),scope->{
       try{
        projection=player.get("spread");
        drawn=player.pose();
        method(player.type,"dragPainted").invoke(player.frame);
       }catch(Exception failure){throw new AssertionError(failure);}
       return Unit.INSTANCE;
      },cc,0);
      if(overlay){
       // A real, later clickable over the middle of the drag surface.
       var button=new SelfDrawLayout(width*.5f-40,area.centerY()-40,80,80,80,true);
       SpacerKt.Spacer(CanvasWidget.modifier(button,scale,()->{under++;return Unit.INSTANCE;}),cc,0);
      }
     }
    }catch(Exception error){throw new AssertionError(error);}
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
 }
 private void recompose(){identity.setValue(new Object());time+=10;paint();paint();}
 private void light(boolean expected)throws Exception{
  check((boolean)player.get("dragLight")==(clearCase&&expected),"case light during drag="+expected+" scale="+scale);
 }
 private int count(String name)throws Exception{
  return (int)JewelCaseHingeTest.value(player.frame,name);
 }
 private void coverage()throws Exception{
  float x=width*.5f,y=area.centerY();
  int root=count("viewportPresses"),seen=count("viewerDowns"),excluded=count("excludedPresses");
  var start=player.pose();
  overlay=true;recompose();
  send("Press",x,y,true,0);send("Release",x,y,false,0);
  check(under==1&&player.pose()==start,"viewport cannot steal another button");
  check(count("viewportPresses")==root+1&&count("viewerDowns")==seen,"expose a sibling taking the hit");
  overlay=false;recompose();
  for(float outside:new float[]{4*scale,area.controlsTop()+8*scale,height-10*scale}){
   send("Press",x,outside,true,0);send("Move",x+5,outside,true,0);send("Release",x+5,outside,false,0);
  }
  check(count("excludedPresses")==excluded+3&&count("viewerDowns")==seen,"header and toolbar excluded");
  check(player.pose()==start,"off-surface movement");
  int draws=count("motionDraws");
  send("Press",x,y,true,0);send("Move",x+1,y,true,0);send("Move",x+2,y,true,0);
  send("Release",x+2,y,false,0);
  check(count("viewportPresses")==root+2&&count("viewerDowns")==seen+1,"one pass per valid press");
  check(count("motionDraws")==draws+2&&drawn.sameRotation(start.drag(1,0,side).drag(1,0,side)),
      "observe first and later motion paints");
 }
 private void shortDrags()throws Exception{
  float y=area.centerY();
  for(int i=0;i<12;i++){
   float x=width*.4f+i*6;
   var start=player.pose();
   send("Move",x,y,false,0);
   send("Press",x,y,true,0);light(false);
   if(i%2==0){send("Move",x+1,y-1,true,0);light(true);}
   send("Release",x+1,y-1,false,0);light(false);
   check(player.pose().sameRotation(start.drag(1,-1,side)),"single-pixel repeated drag "+i);
  }
 }
 private void idleStarts()throws Exception{
  float y=Math.round(area.centerY()),x=width*.45f;
  for(int i=0;i<4;i++){
   send("Move",x,y,false,0);
   if(i%2==0)recompose();
   time+=i<2?5000:30000;
   var start=player.pose();
   var old=projection;
   send("Press",x,y,true,0);light(false);
   if(i%2==1)time+=5000;
   float dx=i%2==0?1:-1;
   var next=start.drag(dx,0,side);
   send("Move",x+dx,y,true,0);
   check(player.pose().sameRotation(next)&&drawn.sameRotation(next),"first pixel must reach Canvas before release");
   if(old!=null)check(old!=projection,"fresh open projection");
   light(true);
   send("Release",x+dx,y,false,0);light(false);
   send("Move",x+4,y,false,0);
   check(drawn.sameRotation(next)&&player.pose().sameRotation(next),"no hover movement");
  }
 }
 private void acrossEdge(float outside)throws Exception{
  float x=width*.45f,y=Math.round(area.centerY());
  var start=player.pose();
  send("Move",x,y,false,0);send("Press",x,y,true,0);
  recompose();
  send("Move",x+10,y+8,true,0);
  light(true);
  var atEdge=player.pose();
  check(atEdge.sameRotation(start.drag(10,8,side)),"in-bounds drag preserved at "+scale);
  send("Move",x+16,outside,true,0);light(false);
  send("Move",x+31,outside+3,true,0);
  check(player.pose()==atEdge,"captured drag escaped at "+outside+" scale="+scale);
  send("Scroll",x+31,outside+3,true,1);
  check(player.pose()==atEdge,"captured wheel escaped at "+outside+" scale="+scale);
  send("Move",x+37,y,true,0);
  check(player.pose()==atEdge,"never integrate the off-view distance");
  send("Move",x+42,y-6,true,0);
  check(player.pose().sameRotation(atEdge.drag(5,-6,side)),"resume from reentry");
  light(true);send("Release",x+42,y-6,false,0);light(false);
  var after=player.pose();
  send("Move",x+50,y,false,0);send("Scroll",x+20,outside,false,1);
  check(player.pose()==after,"release and unrelated scroll");
 }
 private void interrupted(boolean resize)throws Exception{
  float x=width*.5f,y=Math.round(area.centerY());
  send("Move",x,y,false,0);send("Press",x,y,true,0);
  send("Move",x+3,y,true,0);light(true);
  var start=player.pose();
  if(resize)side*=.9f;else mount=false;
  recompose();light(false);mount=true;recompose();
  send("Move",x+60,y+40,true,0);send("Release",x+60,y+40,false,0);
  check(player.pose()==start,"no old pointer after "+(resize?"resize":"detach"));
  send("Press",x+60,y+40,true,0);send("Move",x+64,y+40,true,0);send("Release",x+64,y+40,false,0);
  check(player.pose().sameRotation(start.drag(4,0,side)),"new press uses current geometry resize="+resize+" scale="+scale+" old="+start+" next="+player.pose()+" expect="+start.drag(4,0,side));
 }
 private void viewer()throws Exception{
  float x=width*.5f,y=area.centerY();
  try{
   player.show(true);paint();paint();
   send("Scroll",x,y,false,1);
   check(Math.abs(player.pose().zoom()-.9f)<.0001f,"first detent while entering");
   player.settle();paint();
   coverage();idleStarts();shortDrags();
   acrossEdge(area.controlsTop()+8*scale);
   acrossEdge(height-28*scale);
   player.action("toggleHinge");player.settle();paint();
   idleStarts();shortDrags();
   acrossEdge(4*scale);
   send("Scroll",x,y,false,-1);
   check(player.pose().zoom()==1,"immediate reverse");
   interrupted(true);interrupted(false);
   var parked=player.pose();
   player.action("toggleDisc");player.settle();paint();paint();
   var solo=player.pose();
   send("Scroll",x,y,false,1);
   send("Press",x,y,true,0);send("Move",x+60,y+10,true,0);send("Release",x+60,y+10,false,0);
   check(player.pose()==solo,"fixed disc does not move");
   player.action("toggleDisc");player.settle();paint();paint();
   check(player.pose().equals(parked),"reseat restores camera");
   send("Scroll",x,y,false,1);
   check(player.pose().zoom()<parked.zoom(),"input restored after reseating");
   player.show(false);player.settle();paint();
   check(count("viewportPresses")==0&&count("viewerDowns")==0&&count("motionDraws")==0,"clear per-view counters");
   var end=player.pose();send("Scroll",x,y,false,1);
   check(player.pose()==end,"no input after leaving viewer");
  }finally{scene.close();}
 }
 private void cover(){
  var rectangle=new SelfDrawLayout(21.5f,30.25f,100,100,90,true);
  scene=new ImageComposeScene(width,height,DensityKt.Density(scale,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    var translated=CanvasWidget.modifier(rectangle,scale,()->{taps++;return Unit.INSTANCE;},
        layer->{layer.setTranslationX(180);layer.setTranslationY(70);return Unit.INSTANCE;});
    SpacerKt.Spacer(translated,cc,0);return Unit.INSTANCE;
   },c,0,0);return Unit.INSTANCE;
  });
  try{
   paint();paint();click(80,70);check(taps==0,"old untransformed rectangle is inactive");
   click(210,111);click(292,181);check(taps==2,"translated physical pixels at "+scale);
   click(310,145);check(taps==2,"right edge is exclusive");
  }catch(Exception error){throw new AssertionError(error);}
  finally{scene.close();}
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(var trial:CaseTrial.values()){
   for(float scale:new float[]{1f,1.25f,1.5f,2f}){
    for(var kind:DiscSettings.Packaging.values()){
     var test=new ViewerInputSceneTest(scale,kind,trial);
     test.viewer();
     if(kind==DiscSettings.Packaging.JEWEL)test.cover();
    }
   }
   System.out.println("PASS trial "+trial+" viewer input across both case settings, four densities, 8 sibling hits, 24 excluded presses, 64 idle restarts through Canvas, 192 short drags, 24 captured edge crossings, cancellation, pickup, reseat and translated cover clicks");
  }
 }
}
