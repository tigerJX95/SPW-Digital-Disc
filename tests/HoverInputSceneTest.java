package io.github.tigerjx95.spwcdprobe;

import androidx.compose.foundation.layout.BoxKt;
import androidx.compose.foundation.layout.SpacerKt;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.ImageComposeScene;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import androidx.compose.ui.unit.DensityKt;
import kotlin.Unit;

/** Exercise the physical hit bounds, callbacks and lifetime of a translated sleeve. */
@SuppressWarnings("deprecation")
public final class HoverInputSceneTest extends BookletInputTest {
 private final CoverHover sleeve=new CoverHover();
 private boolean mounted=true;
 private int leaves,moves;
 private float lastX,lastY;
 private Object delivered;
 private void recompose(){
  identity.setValue(new Object());time+=10;paint();paint();
 }
 private void test(float scale)throws Exception{
  var layout=new SelfDrawLayout(40,30,180,180,180,true);
  sleeve.bounds(0,0,180,180);
  scene=new ImageComposeScene(600,400,DensityKt.Density(scale,1),kotlinx.coroutines.Dispatchers.getUnconfined(),(c,flags)->{
   BoxKt.Box(Modifier.Companion,Alignment.Companion.getTopStart(),false,(box,cc,fl)->{
    Object generation=identity.getValue();
    if(mounted){
     var base=CanvasWidget.modifier(layout,scale,()->{taps++;return Unit.INSTANCE;},
         layer->{layer.setTranslationX(60);layer.setTranslationY(50);return Unit.INSTANCE;});
     var widget=CanvasWidget.hover(base,point->{
      lastX=RootRenderer.x(point);lastY=RootRenderer.y(point);moves++;delivered=generation;
      sleeve.move(lastX,lastY);sleeve.sample(time*1_000_000L);
     },()->{leaves++;sleeve.leave();sleeve.sample(time*1_000_000L);});
     SpacerKt.Spacer(widget,cc,0);
    }
    return Unit.INSTANCE;
   },c,0,0);
   return Unit.INSTANCE;
  });
  try{
   paint();paint();
   send("Move",60,60,false,0);check(moves==0,"untranslated coordinates should be outside");
   send("Move",235,125,false,0);
   check(moves==1&&lastX==135&&lastY==45,"first enter must deliver local position at "+scale);
   time+=650;
   check(sleeve.sample(time*1_000_000L).equals(new CoverHover.Tilt(.5f,-.5f)),"stationary pointer tilt");
   recompose();check(leaves==0,"recomposition must not release a live target");
   send("Move",232,130,false,0);
   check(delivered==identity.getValue(),"updated handler must observe next move");
   send("Press",232,130,true,0);
   int atPress=moves;
   send("Move",320,150,true,0);send("Move",345,160,true,0);
   send("Release",345,160,false,0);
   check(moves==atPress&&leaves==1&&taps==0,"out-of-bounds capture must not restore hover");
   time+=650;
   check(sleeve.sample(time*1_000_000L)==CoverHover.Tilt.FLAT,"sleeve should relax after leave");
   send("Move",175,153,false,0);
   check(lastX==75&&lastY==73,"return after capture");
   click(175,153);check(taps==1,"hover must not consume clicks");
   mounted=false;recompose();check(leaves==2,"detaching while hovered must release once");
   send("Move",20,10,false,0);
   mounted=true;recompose();
   send("Move",110,90,false,0);
   check(lastX==10&&lastY==10&&leaves==2,"remounted surface accepts fresh coordinates");
  }finally{scene.close();}
  check(leaves==3,"disposing the scene must release exactly once");
 }
 public static void main(String...args)throws Exception{
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  for(float scale:new float[]{1,1.25f,1.5f,2})new HoverInputSceneTest().test(scale);
  System.out.println("PASS sleeve hover at four densities: first position, translated bounds, capture, click, replacement and disposal");
 }
}
