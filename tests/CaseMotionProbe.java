package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import java.util.ArrayList;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest.Scene;
import static io.github.tigerjx95.spwcdprobe.JewelCaseHingeTest.check;

/** Simulated 20 ms inputs, real Frame poses and native Skia CPU drawing.
 * Keep CSV, state inspection, texture preparation and readback outside the timed calls. */
public final class CaseMotionProbe {
 public static void main(String[] args)throws Exception{
  var pack=Packaging.valueOf(args[0]);
  var shape="SOLID".equals(args[1])?null:VinylPattern.Shape.valueOf(args[1]);
  boolean dyed=shape!=null;
  float side=Float.parseFloat(args[2]);
  if(!Float.isFinite(side)||side<240||side>1400)throw new IllegalArgumentException();
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  var timings=new ArrayList<String>();
  try(var test=new VinylPatternRasterTest(side);var mat=new JewelCaseMaterial(pack);var r=new JewelCaseRenderer(mat)){
   test.prepare(r);
   test.slider(20);
   if(dyed)test.load(shape,VinylColor.PURPLE.rgb());else test.loadSolid();
   var player=new JewelCaseDiscTest.Player();
   int index=0;
   for(int round=0;round<2;round++){
    player.show(true);player.settle();
    int step=0;
    for(var scene:new Scene[]{Scene.OPEN,Scene.ORBIT,Scene.HINGE,Scene.HINGE,Scene.ORBIT,Scene.OPEN}){
     boolean back=++step>3;
     for(int i=1;i<=25;i++){
      long ns=test.timed(r,scene,(back?25-i:i)/25f,index++*1.8f,dyed);
      timings.add(round+","+(back?"BACK_":"")+scene+",PAGE,"+i+","+ns);
     }
    }
    for(String route:new String[]{"CLOSED","RESEAT","OPENED","REPLACE"}){
     int before=test.surfaceDraws(dyed);
     player.action("toggleDisc");
     int n=0;
     while(player.time()!=0){
      player.ticks(1);
      check(++n<=90,"runaway animation");
      var view=(JewelCaseHinge.View)player.get("spread");
      var flight=(JewelCaseDisc.Flight)player.get("discFlight");
      check(view!=null,"must keep tray mounted");
      long ns=test.timedSpread(r,view,flight,index++*1.8f,dyed);
      String stage=player.travel()==0?"HINGE":flight==null?"ALIGN":flight.move()==0?"LIFT":flight.caseAlpha()==0?"FREE":"MOVE";
      timings.add(round+","+route+","+stage+","+n+","+ns);
     }
     check(test.surfaceDraws(dyed)>before,"missing face");
    }
    player.show(false);player.settle();
   }
  }
  for(var line:timings)System.out.println(pack+","+args[1]+","+line);
 }
}
