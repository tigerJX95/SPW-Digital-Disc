package io.github.tigerjx95.spwcdprobe;

import androidx.compose.ui.graphics.SkikoGraphics;
import androidx.compose.ui.graphics.platform.PlatformGraphicsRegistry;
import static io.github.tigerjx95.spwcdprobe.DiscSettings.*;
import static io.github.tigerjx95.spwcdprobe.VinylPatternRasterTest.Scene;

/**
 * Run one process per case and finish. Include the first actual drawing calls
 * without letting a previous finish pre-warm them. The texture and tray are
 * ready. No wall-clock pass/fail gate: these are CPU draws, not player FPS.
 */
public final class VinylActionProbe {
 public static void main(String[] args)throws Exception{
  var packaging=Packaging.valueOf(args[0]);
  var shape="SOLID".equals(args[1])?null:VinylPattern.Shape.valueOf(args[1]);
  float side=Float.parseFloat(args[2]);
  int steps=Integer.parseInt(args[3]);
  if(!Float.isFinite(side)||side<240||side>1400||steps<8||steps>120)throw new IllegalArgumentException();
  PlatformGraphicsRegistry.INSTANCE.register(SkikoGraphics.INSTANCE);
  try(var test=new VinylPatternRasterTest(side);var material=new JewelCaseMaterial(packaging);
      var renderer=new JewelCaseRenderer(material)){
   test.prepare(renderer);
   test.loadSolid();
   if(shape!=null)test.load(shape,VinylColor.AMBER.shade(85)&0xffffff);
   var scenes=new Scene[]{Scene.OPEN,Scene.ORBIT,Scene.PICKUP};
   long[][][] samples=new long[2][scenes.length][steps];
   for(int run=0;run<samples.length;run++){
    for(int s=0;s<scenes.length;s++){
     int before=test.surfaceDraws(shape!=null);
     for(int i=0;i<steps;i++){
      float t=(i+1f)/steps;
      samples[run][s][i]=test.timed(renderer,scenes[s],t,(s*steps+i)*3.13f,shape!=null);
     }
     if(test.surfaceDraws(shape!=null)==before)throw new AssertionError("no visible face: "+scenes[s]);
    }
   }
   for(int run=0;run<samples.length;run++)for(int s=0;s<scenes.length;s++)for(int i=0;i<steps;i++)
    System.out.println(packaging+","+side+","+args[1]+","+run+","+scenes[s]+","+i+","+samples[run][s][i]);
  }
 }
}
